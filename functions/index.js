const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue, FieldPath } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");
const { createHash } = require("node:crypto");
const {
  makePasswordHash,
  verifyPassword,
  finalizeSuccessfulLogin,
  recordFailedLoginAttempt,
  resetPasswordCredentials,
  isAccountLocked
} = require("./password-hash");
const { isStrongPassword, isValidLoginPassword } = require("./password-policy");
const { buildFeedPostIndex } = require("./feed-post-index");
const { canViewerReadPost, getNextFeedScanEnd } = require("./feed-page");

initializeApp();
const db = getFirestore();
const REGION = "asia-south1";
const MIN_PASSWORD_LENGTH = 8;
const MAX_FAILED_ATTEMPTS = 5;
const LOCK_MINUTES = 15;

// Per-recipient push delivery lease. Stable document IDs make event retries
// idempotent; a lease permits recovery after a crashed invocation.
async function claimPushDelivery(ref, leaseMs = 2 * 60 * 1000) {
  const claimId = createHash("sha256")
    .update(ref.path + ":" + Date.now() + ":" + Math.random())
    .digest("hex");
  const claimed = await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const data = snapshot.exists ? snapshot.data() : {};
    if (data.sent === true || Number(data.leaseUntil || 0) > Date.now()) return false;
    tx.set(ref, {
      sent: false,
      claimId,
      leaseUntil: Date.now() + leaseMs,
      claimedAt: FieldValue.serverTimestamp()
    }, { merge: true });
    return true;
  });
  return claimed ? claimId : null;
}

async function finishPushDelivery(ref, claimId, extra = {}) {
  await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    if (!snapshot.exists || snapshot.get("claimId") !== claimId) return;
    tx.set(ref, {
      ...extra,
      sent: true,
      claimId: FieldValue.delete(),
      leaseUntil: 0,
      sentAt: FieldValue.serverTimestamp()
    }, { merge: true });
  });
}

async function releasePushDelivery(ref, claimId) {
  await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    if (!snapshot.exists || snapshot.get("claimId") !== claimId || snapshot.get("sent") === true) return;
    tx.set(ref, { claimId: FieldValue.delete(), leaseUntil: 0 }, { merge: true });
  });
}

// Server-side abuse throttling. Documents are private to Admin SDK because no
// client rule grants access to serverRateLimits.
async function consumeRateLimit(scope, identity, limit, windowMs) {
  const bucket = Math.floor(Date.now() / windowMs);
  const id = createHash("sha256").update(scope + ":" + identity).digest("hex");
  const ref = db.collection("serverRateLimits").doc(id);
  const now = Date.now();
  await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const previous = snapshot.exists ? snapshot.data() : {};
    const previousStart = Number(previous.windowStart || 0);
    const count = previousStart === bucket ? Number(previous.count || 0) + 1 : 1;
    if (count > limit) {
      throw new HttpsError("resource-exhausted", "Too many requests. Please wait and try again.");
    }
    tx.set(ref, {
      scope,
      windowStart: bucket,
      count,
      updatedAt: FieldValue.serverTimestamp(),
      expiresAt: new Date(now + Math.max(windowMs * 2, 60 * 60 * 1000))
    });
  });
}

function requestNetworkKey(request) {
  const ip = request.rawRequest?.ip || "unknown";
  return createHash("sha256").update(String(ip)).digest("hex");
}

function normalizePhone(value) {
  if (typeof value !== "string") throw new HttpsError("invalid-argument", "Enter a valid mobile number.");
  const phone = value.replace(/[^\d+]/g, "");
  if (!/^\+[1-9]\d{7,14}$/.test(phone)) {
    throw new HttpsError("invalid-argument", "Use a valid international mobile number.");
  }
  return phone;
}

function validatePassword(value) {
  if (!isStrongPassword(value)) {
    throw new HttpsError(
      "invalid-argument",
      "Password must be 8 to 128 characters and include uppercase, lowercase, number and special character."
    );
  }
  return value;
}

function validateLoginPassword(value) {
  if (!isValidLoginPassword(value)) {
    throw new HttpsError("invalid-argument", "Password must be 8 to 128 characters long.");
  }
  return value;
}

function credentialId(phone) {
  return createHash("sha256").update(phone).digest("hex");
}



exports.registerWithPhonePassword = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  // Registration is allowed only after Firebase Phone Auth has verified the SMS code.
  if (!request.auth?.uid) {
    throw new HttpsError("unauthenticated", "Verify your mobile number with SMS OTP before creating an account.");
  }
  const phone = normalizePhone(request.data?.phoneNumber);
  const password = validatePassword(request.data?.password);
  const displayName = typeof request.data?.displayName === "string" ? request.data.displayName.trim().slice(0, 80) : "";
  if (!displayName) throw new HttpsError("invalid-argument", "Enter your full name.");

  const verifiedUser = await getAuth().getUser(request.auth.uid);
  if (!verifiedUser.phoneNumber || verifiedUser.phoneNumber !== phone) {
    throw new HttpsError("permission-denied", "The verified mobile number does not match this signup.");
  }

  const docRef = db.collection("phoneAuthCredentials").doc(credentialId(phone));
  const hash = await makePasswordHash(password);
  await db.runTransaction(async (tx) => {
    const current = await tx.get(docRef);
    if (current.exists) throw new HttpsError("already-exists", "This mobile number is already registered.");
    tx.create(docRef, {
      uid: request.auth.uid,
      phoneNumber: phone,
      hashVersion: hash.hashVersion,
      salt: hash.salt,
      passwordHash: hash.passwordHash,
      failedAttempts: 0,
      createdAt: FieldValue.serverTimestamp()
    });
    tx.set(db.collection("users").doc(request.auth.uid), {
      uid: request.auth.uid,
      phoneNumber: phone,
      createdAt: FieldValue.serverTimestamp()
    }, { merge: true });
    tx.set(db.collection("publicProfiles").doc(request.auth.uid), {
      uid: request.auth.uid,
      displayName,
      createdAt: FieldValue.serverTimestamp()
    }, { merge: true });
  });

  // Keep Firebase Auth identity in sync with the verified signup name.
  await getAuth().updateUser(request.auth.uid, { displayName });
  const token = await getAuth().createCustomToken(request.auth.uid);
  return { token };
});

// Reset a phone password only after Firebase Phone Auth has verified the same number.
exports.changePhonePassword = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in before changing your password.");
  const phone = normalizePhone(request.data?.phoneNumber);
  const currentPassword = validateLoginPassword(request.data?.currentPassword);
  const newPassword = validatePassword(request.data?.newPassword);
  if (currentPassword === newPassword) {
    throw new HttpsError("invalid-argument", "Choose a password different from your current password.");
  }
  await consumeRateLimit("phone-password-change", uid + ":" + credentialId(phone), 5, 15 * 60 * 1000);

  const verifiedUser = await getAuth().getUser(uid);
  if (!verifiedUser.phoneNumber || verifiedUser.phoneNumber !== phone) {
    throw new HttpsError("permission-denied", "The signed-in mobile number does not match this account.");
  }

  const docRef = db.collection("phoneAuthCredentials").doc(credentialId(phone));
  const snapshot = await docRef.get();
  if (!snapshot.exists || snapshot.get("uid") !== uid || snapshot.get("phoneNumber") !== phone) {
    throw new HttpsError("not-found", "Phone account was not found.");
  }
  const record = snapshot.data();
  if (isAccountLocked(record)) {
    throw new HttpsError("resource-exhausted", "Too many attempts. Try again after 15 minutes.");
  }
  const verification = await verifyPassword(currentPassword, record);
  if (!verification.matches) {
    await recordFailedLoginAttempt(
      db, docRef, record, MAX_FAILED_ATTEMPTS, LOCK_MINUTES * 60 * 1000
    );
    throw new HttpsError("unauthenticated", "Current password is incorrect.");
  }

  const replacement = await makePasswordHash(newPassword);
  const updated = await resetPasswordCredentials(
    db, docRef, uid, phone, replacement, FieldValue, record
  );
  if (!updated) {
    throw new HttpsError("aborted", "Password changed during this request. Please try again.");
  }
  return { success: true };
});

exports.resetPhonePassword = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Verify your mobile number with SMS OTP first.");
  const phone = normalizePhone(request.data?.phoneNumber);
  const newPassword = validatePassword(request.data?.newPassword);
  await consumeRateLimit("phone-password-reset", uid + ":" + credentialId(phone), 5, 60 * 60 * 1000);

  const verifiedUser = await getAuth().getUser(uid);
  if (!verifiedUser.phoneNumber || verifiedUser.phoneNumber !== phone) {
    throw new HttpsError("permission-denied", "The verified mobile number does not match this account.");
  }

  const docRef = db.collection("phoneAuthCredentials").doc(credentialId(phone));
  const hash = await makePasswordHash(newPassword);
  const updated = await resetPasswordCredentials(
    db, docRef, uid, phone, hash, FieldValue
  );
  if (!updated) {
    throw new HttpsError("not-found", "Phone account was not found.");
  }

  return { success: true };
});

exports.loginWithPhonePassword = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  let diagnosticStage = "validate-input";
  console.info("Phone login diagnostic started");
  try {
  const phone = normalizePhone(request.data?.phoneNumber);
  const password = validateLoginPassword(request.data?.password);
  diagnosticStage = "rate-limit";
  await consumeRateLimit("phone-login", credentialId(phone) + ":" + requestNetworkKey(request), 20, 15 * 60 * 1000);
  const docRef = db.collection("phoneAuthCredentials").doc(credentialId(phone));
  diagnosticStage = "credential-lookup";
  const snapshot = await docRef.get();
  if (!snapshot.exists) throw new HttpsError("unauthenticated", "Mobile number or password is incorrect.");

  const record = snapshot.data();
  if (isAccountLocked(record)) {
    throw new HttpsError("resource-exhausted", "Too many attempts. Try again after 15 minutes.");
  }

  diagnosticStage = "password-verification";
  const verification = await verifyPassword(password, record);
  if (!verification.matches) {
    await recordFailedLoginAttempt(
      db, docRef, record, MAX_FAILED_ATTEMPTS, LOCK_MINUTES * 60 * 1000
    );
    throw new HttpsError("unauthenticated", "Mobile number or password is incorrect.");
  }

  diagnosticStage = "credential-finalization";
  const upgradedHash = verification.needsUpgrade ? await makePasswordHash(password) : null;
  const loginFinalization = await finalizeSuccessfulLogin(
    db, docRef, record, verification, upgradedHash, FieldValue
  );
  if (!loginFinalization.credentialUnchanged) {
    throw new HttpsError("unauthenticated", "Mobile number or password is incorrect.");
  }
  if (loginFinalization.upgradedLegacyHash) {
    console.info("Legacy phone password hash upgraded to version 2");
  }
  if (typeof record.uid !== "string" || !record.uid.trim()) {
    throw new HttpsError("failed-precondition", "This mobile account is missing its authentication identifier. Please contact support.");
  }

  // Repair legacy phone credentials whose Firebase Auth user was removed,
  // while preserving the UID already stored in the server-only credential.
  diagnosticStage = "firebase-auth-user-lookup-or-repair";
  let authUser;
  try {
    authUser = await getAuth().getUser(record.uid);
  } catch (error) {
    if (error?.code !== "auth/user-not-found") throw error;
    try {
      authUser = await getAuth().createUser({
        uid: record.uid,
        phoneNumber: phone
      });
      console.warn("Recreated missing Firebase Auth user for an existing phone credential", {
        uid: record.uid
      });
    } catch (createError) {
      if (createError?.code === "auth/phone-number-already-exists") {
        throw new HttpsError(
          "failed-precondition",
          "This mobile number is linked to a different authentication account. Support is required to safely recover it."
        );
      }
      throw createError;
    }
  }

  diagnosticStage = "profile-sync";
  const profileRef = db.collection("publicProfiles").doc(record.uid);
  const profileSnapshot = await profileRef.get();
  const savedName = profileSnapshot.get("displayName");
  const authName = authUser.displayName;
  const displayName =
    (typeof savedName === "string" && savedName.trim()
      ? savedName.trim()
      : (typeof authName === "string" && authName.trim()
        ? authName.trim()
        : "PPA Talk user")).slice(0, 80);

  // Preserve the existing profile name and synchronize legacy Auth accounts.
  if (authName !== displayName) {
    await getAuth().updateUser(record.uid, { displayName });
  }
  await profileRef.set({
    uid: record.uid,
    displayName,
    updatedAt: FieldValue.serverTimestamp()
  }, { merge: true });
  diagnosticStage = "custom-token-creation";
  const token = await getAuth().createCustomToken(record.uid);
  console.info("Phone login diagnostic completed", { stage: diagnosticStage });
  return { token };
  } catch (error) {
    console.error("Phone login diagnostic failed", {
      stage: diagnosticStage,
      code: error?.code || "unknown",
      name: error?.name || "Error"
    });
    // Surface only the non-sensitive processing stage for support diagnostics.
    // Never include the phone number, password, credential document, or UID.
    if (error instanceof HttpsError && error.code === "unauthenticated") {
      throw new HttpsError(
        error.code,
        `${error.message} [LOGIN_DIAG: ${diagnosticStage}]`
      );
    }
    throw error;
  }
});


// Delete chat messages whose per-message expiry time has passed.
// The client only writes expireAt; Admin SDK performs the actual cleanup.
const { onSchedule } = require("firebase-functions/v2/scheduler");

exports.deleteExpiredChatMessages = onSchedule({
  schedule: "every 15 minutes",
  region: REGION,
  maxInstances: 1,
  timeZone: "UTC"
}, async () => {
  let deleted = 0;
  // Bound each invocation so a large backlog cannot run indefinitely.
  for (let page = 0; page < 10; page++) {
    const expired = await db.collectionGroup("messages")
      .where("expireAt", "<=", new Date())
      .orderBy("expireAt", "asc")
      .limit(400)
      .get();
    if (expired.empty) break;
    const batch = db.batch();
    expired.docs.forEach((doc) => batch.delete(doc.ref));
    await batch.commit();
    deleted += expired.size;
    if (expired.size < 400) break;
  }
  console.info("Expired chat message cleanup completed", { deleted });
});

// Send an FCM push whenever a new outgoing call session is created.
// The server reads recipient device tokens; clients never get access to other users' tokens.
const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");

/**
 * Maintains a server-only, minimal index for paginated Feed/Reels reads.
 * The index deliberately contains no media URLs or profile details; callers
 * must still authorize against the source post before returning its content.
 * Admin SDK writes bypass client rules, while clients have no direct read rule.
 */
exports.syncFeedPostIndex = onDocumentWritten({
  document: "posts/{postId}",
  region: REGION,
  retry: true,
  maxInstances: 20
}, async (event) => {
  const postId = event.params.postId;
  const after = event.data?.after;
  const indexRef = db.collection("feedPostIndex").doc(postId);

  if (!after || !after.exists) {
    await indexRef.delete().catch((error) => {
      if (error.code !== 5 && error.code !== "not-found") throw error;
    });
    return;
  }

  const post = after.data() || {};
  const indexData = buildFeedPostIndex(postId, post, after.createTime, after.updateTime);
  if (!indexData) {
    await indexRef.delete();
    return;
  }

  await indexRef.set({
    ...indexData,
    indexedAt: FieldValue.serverTimestamp()
  }, { merge: false });
});


/**
 * Returns a privacy-checked, cursor-paginated Feed or Reels page.
 * Reads the server-maintained index, then re-checks the live source post,
 * profile visibility, accepted friendship, and both users' block lists.
 */
exports.getFeedPage = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 20,
  timeoutSeconds: 60
}, async (request) => {
  const viewerUid = request.auth?.uid;
  if (!viewerUid) throw new HttpsError("unauthenticated", "Sign in to view the feed.");
  const kind = request.data?.kind || "feed";
  if (!["feed", "reels"].includes(kind)) throw new HttpsError("invalid-argument", "Feed kind must be feed or reels.");
  const pageSize = Number(request.data?.pageSize || 20);
  if (!Number.isInteger(pageSize) || pageSize < 1 || pageSize > 30) {
    throw new HttpsError("invalid-argument", "Page size must be between 1 and 30.");
  }
  await consumeRateLimit("feed-page", viewerUid, 90, 15 * 60 * 1000);
  const { rankFeedCandidates } = require("./feed-ranking");
  let sessionId = request.data?.sessionId;
  const cursor = request.data?.cursor || null;
  let sessionRef;
  let session;
  if (cursor !== null || sessionId) {
    if (typeof sessionId !== "string" || !/^[A-Za-z0-9_-]{20,80}$/.test(sessionId) ||
        !cursor || !Number.isInteger(Number(cursor.offset)) || Number(cursor.offset) < 0) {
      throw new HttpsError("invalid-argument", "A valid feed session cursor is required.");
    }
    sessionRef = db.collection("users").doc(viewerUid).collection("feedSessions").doc(sessionId);
    const snap = await sessionRef.get();
    if (!snap.exists || snap.get("ownerUid") !== viewerUid || snap.get("kind") !== kind ||
        snap.get("expiresAt")?.toMillis?.() <= Date.now()) {
      throw new HttpsError("failed-precondition", "Feed session expired. Refresh to load a new feed.");
    }
    session = snap.data();
    if (!Array.isArray(session.orderedIds) || session.orderedIds.length > 1000 ||
        session.orderedIds.some((id) => typeof id !== "string")) {
      throw new HttpsError("failed-precondition", "Feed session data is invalid. Refresh to load a new feed.");
    }
  } else {
    const now = Date.now();
    const [viewer, friendSnap, interactionSnap, seenSnap] = await Promise.all([
      db.collection("users").doc(viewerUid).get(),
      db.collection("friends").doc(viewerUid).collection("list").get(),
      db.collection("users").doc(viewerUid).collection("reelInteractions").get(),
      db.collection("users").doc(viewerUid).collection("recentFeedSeen")
        .where("seenAt", ">", new Date(now - 30 * 24 * 60 * 60 * 1000)).limit(1000).get()
    ]);
    const watchedTagWeights = {};
    const creatorWeights = {};
    interactionSnap.docs.forEach((doc) => {
      const weight = Math.max(1, Math.min(5, Number(doc.get("weight") || 1)));
      (Array.isArray(doc.get("tags")) ? doc.get("tags") : []).forEach((tag) => {
        const key = String(tag).toLowerCase();
        watchedTagWeights[key] = Math.min(25, (watchedTagWeights[key] || 0) + weight);
      });
      const creator = doc.get("creatorUid");
      if (typeof creator === "string") creatorWeights[creator] = Math.min(25, (creatorWeights[creator] || 0) + weight);
    });
    const friendUids = new Set(friendSnap.docs.map((doc) => doc.id));
    const recentlySeenIds = new Set(seenSnap.docs.map((doc) => doc.id));
    const ownerAccessCache = new Map();
    async function canReadOwner(ownerUid, audience) {
      if (ownerUid === viewerUid) return true;
      if (!ownerAccessCache.has(ownerUid)) {
        ownerAccessCache.set(ownerUid, (async () => {
          const refs = [
            db.collection("publicProfiles").doc(ownerUid),
            db.collection("friends").doc(ownerUid).collection("list").doc(viewerUid),
            db.collection("friendRequests").doc(ownerUid + "_" + viewerUid),
            db.collection("friendRequests").doc(viewerUid + "_" + ownerUid),
            db.collection("users").doc(viewerUid).collection("blockedUsers").doc(ownerUid),
            db.collection("users").doc(ownerUid).collection("blockedUsers").doc(viewerUid)
          ];
          const [profile, friendLink, forward, reverse, viewerBlocked, ownerBlocked] = await db.getAll(...refs);
          const accepted = friendLink.exists &&
            ((forward.exists && forward.get("status") === "accepted") ||
             (reverse.exists && reverse.get("status") === "accepted"));
          return { profileIsPublic: profile.exists && profile.get("profileVisibility") === "public",
            isAcceptedFriend: accepted, isBlocked: viewerBlocked.exists || ownerBlocked.exists };
        })());
      }
      const access = await ownerAccessCache.get(ownerUid);
      return canViewerReadPost({ viewerUid, ownerUid, audience, ...access });
    }
    const candidates = [];
    let last = null;
    let scanned = 0;
    while (scanned < 1000 && candidates.length < 1000) {
      let query = db.collection("feedPostIndex").orderBy("createdAt", "desc")
        .orderBy(FieldPath.documentId(), "desc").limit(100);
      if (last) query = query.startAfter(last.get("createdAt"), last.id);
      const page = await query.get();
      if (page.empty) break;
      const rows = await Promise.all(page.docs.map(async (doc) => {
        const idx = doc.data() || {};
        if (typeof idx.ownerUid !== "string" || !idx.ownerUid) return null;
        const postSnap = await db.collection("posts").doc(doc.id).get();
        if (!postSnap.exists) return null;
        const post = postSnap.data() || {};
        if (post.uid !== idx.ownerUid) return null;
        const audience = ["public", "friends", "private"].includes(post.audience) ? post.audience : "public";
        if (!await canReadOwner(idx.ownerUid, audience)) return null;
        const video = post.mediaType === "video" || post.postType === "reel" || post.postType === "reels";
        if (kind === "reels" && !video) return null;
        const createdAt = idx.createdAt || post.createdAt || postSnap.createTime;
        return { id: doc.id, ownerUid: idx.ownerUid, tags: post.tags || post.hashtags || [],
          caption: post.caption || "", createdAtMillis: createdAt?.toMillis?.() || now,
          postType: post.postType || "", mediaType: post.mediaType || "" };
      }));
      rows.forEach((row) => { if (row) candidates.push(row); });
      scanned += page.size;
      last = page.docs[page.docs.length - 1];
      if (page.size < 100) break;
    }
    const ranked = rankFeedCandidates(candidates, {
      interests: viewer.get("interests") || "",
      watchedTagWeights, creatorWeights, friendUids, recentlySeenIds
    }, { nowMs: now, seed: createHash("sha256").update(viewerUid + ":" + now + ":" + Math.random()).digest("hex") });
    const id = createHash("sha256").update(viewerUid + ":" + now + ":" + Math.random()).digest("hex").slice(0, 32);
    sessionRef = db.collection("users").doc(viewerUid).collection("feedSessions").doc(id);
    session = { ownerUid: viewerUid, kind, orderedIds: ranked.map((item) => item.id),
      createdAt: FieldValue.serverTimestamp(), expiresAt: new Date(now + 2 * 60 * 60 * 1000) };
    await sessionRef.create(session);
    sessionId = id;
  }
  const rawOffset = cursor?.offset;
  const offset = rawOffset == null ? 0 : Number(rawOffset);
  if (!Number.isSafeInteger(offset) || offset < 0 || offset > session.orderedIds.length) {
    throw new HttpsError("invalid-argument", "Feed cursor is out of range.");
  }
  const ownerAccessCache = new Map();
  async function canReadOwner(ownerUid, audience) {
    if (ownerUid === viewerUid) return true;
    if (!ownerAccessCache.has(ownerUid)) {
      ownerAccessCache.set(ownerUid, (async () => {
        const refs = [
          db.collection("publicProfiles").doc(ownerUid),
          db.collection("friends").doc(ownerUid).collection("list").doc(viewerUid),
          db.collection("friendRequests").doc(ownerUid + "_" + viewerUid),
          db.collection("friendRequests").doc(viewerUid + "_" + ownerUid),
          db.collection("users").doc(viewerUid).collection("blockedUsers").doc(ownerUid),
          db.collection("users").doc(ownerUid).collection("blockedUsers").doc(viewerUid)
        ];
        const [profile, friendLink, forward, reverse, viewerBlocked, ownerBlocked] = await db.getAll(...refs);
        return { profileIsPublic: profile.exists && profile.get("profileVisibility") === "public",
          isAcceptedFriend: friendLink.exists &&
            ((forward.exists && forward.get("status") === "accepted") ||
             (reverse.exists && reverse.get("status") === "accepted")),
          isBlocked: viewerBlocked.exists || ownerBlocked.exists };
      })());
    }
    return canViewerReadPost({ viewerUid, ownerUid, audience, ...(await ownerAccessCache.get(ownerUid)) });
  }

  // Skip deleted or newly private entries without returning a short/empty page
  // whenever more ranked IDs are available. Bound work to five page sizes so
  // a single callable cannot scan the entire session on every request.
  const posts = [];
  const returnedIds = new Set();
  const maxScan = Math.min(session.orderedIds.length - offset, pageSize * 5);
  let nextOffset = offset;
  while (nextOffset < session.orderedIds.length &&
      nextOffset - offset < maxScan && posts.length < pageSize) {
    const chunkEnd = Math.min(
      offset + maxScan,
      getNextFeedScanEnd({
        offset,
        nextOffset,
        total: session.orderedIds.length,
        pageSize
      })
    );
    const ids = session.orderedIds.slice(nextOffset, chunkEnd);
    const rows = await Promise.all(ids.map(async (id) => {
      const snap = await db.collection("posts").doc(id).get();
      if (!snap.exists) return null;
      const post = snap.data() || {};
      const ownerUid = post.uid;
      if (typeof ownerUid !== "string" || !ownerUid) return null;
      const audience = ["public", "friends", "private"].includes(post.audience) ? post.audience : "public";
      if (!await canReadOwner(ownerUid, audience)) return null;
      const createdAt = post.createdAt || snap.createTime;
      // Return only fields consumed by Android; never expose the full Firestore document.
      const postData = {
        uid: post.uid,
        authorName: post.authorName || "",
        text: post.text || "",
        createdAtMillis: createdAt?.toMillis?.() || null,
        mediaUrl: post.mediaUrl || "",
        mediaType: post.mediaType || "",
        postType: post.postType || "post",
        storagePath: post.storagePath || "",
        textBackgroundStyle: post.textBackgroundStyle || "",
        textFontFamily: post.textFontFamily || "Sans",
        textFontColor: post.textFontColor || "AUTO",
        textShadowColor: post.textShadowColor || "00000000",
        textBold: post.textBold === true,
        textItalic: post.textItalic === true,
        textSizeStyle: post.textSizeStyle || "Normal",
        statusType: post.statusType || "",
        statusEmoji: post.statusEmoji || "",
        statusLabel: post.statusLabel || "",
        statusDetail: post.statusDetail || "",
        location: post.location || "",
        thumbnailUrl: post.thumbnailUrl || "",
        mediaPaths: Array.isArray(post.mediaPaths) ? post.mediaPaths.filter((path) => typeof path === "string") : [],
        aiLabel: post.aiLabel === true,
        viewCount: Number.isFinite(Number(post.viewCount)) ? Number(post.viewCount) : 0
      };
      return { id, post: postData };
    }));
    rows.forEach((row) => {
      if (row && posts.length < pageSize && !returnedIds.has(row.id)) {
        posts.push(row);
        returnedIds.add(row.id);
      }
    });
    nextOffset = chunkEnd;
  }

  if (returnedIds.size) {
    const seenBatch = db.batch();
    const seenAt = FieldValue.serverTimestamp();
    returnedIds.forEach((id) => {
      seenBatch.set(
        db.collection("users").doc(viewerUid).collection("recentFeedSeen").doc(id),
        { seenAt },
        { merge: true }
      );
    });
    await seenBatch.commit();
  }
  return { posts, sessionId, nextCursor: nextOffset < session.orderedIds.length
    ? { offset: nextOffset } : null, scanned: session.orderedIds.length };
});

exports.notifyIncomingCall = onDocumentCreated({
  document: "callSessions/{callId}",
  region: REGION,
  maxInstances: 20,
  retry: true
}, async (event) => {
  const call = event.data?.data();
  if (!call || call.status !== "ringing" ||
      typeof call.callerUid !== "string" || typeof call.calleeUid !== "string" ||
      !["audio", "video"].includes(call.callType)) return;

  const callRef = db.collection("callSessions").doc(event.params.callId);
  const latestCall = await callRef.get();
  const latest = latestCall.data();
  if (!latestCall.exists || latest?.status !== "ringing" ||
      latest.callerUid !== call.callerUid || latest.calleeUid !== call.calleeUid ||
      latest.callType !== call.callType) return;

  const deliveryRef = db.collection("notificationDelivery").doc("incoming_call_" + event.params.callId);
  const now = Date.now();
  const claimed = await db.runTransaction(async (tx) => {
    const snap = await tx.get(deliveryRef);
    const data = snap.exists ? snap.data() : {};
    if (data.sent === true || (Number(data.leaseUntil || 0) > now)) return false;
    tx.set(deliveryRef, {
      callId: event.params.callId,
      claimedAt: FieldValue.serverTimestamp(),
      leaseUntil: now + 2 * 60 * 1000,
      sent: false
    }, { merge: true });
    return true;
  });
  if (!claimed) return;

  const tokensSnapshot = await db.collection("users").doc(call.calleeUid)
    .collection("fcmTokens").get();
  const tokens = tokensSnapshot.docs.map((doc) => doc.id).filter(Boolean);
  if (!tokens.length) throw new Error("No registered FCM tokens for incoming call; retrying after lease expiry.");

  const currentCall = await callRef.get();
  if (!currentCall.exists || currentCall.get("status") !== "ringing") return;

  const callerProfile = await db.collection("publicProfiles").doc(call.callerUid).get();
  const callerName = callerProfile.get("displayName") || "PPA Talk user";
  const kind = call.callType === "video" ? "video" : "voice";
  const result = await getMessaging().sendEachForMulticast({
    tokens,
    data: {
      title: callerName,
      body: "Incoming " + kind + " call",
      type: "incoming_call",
      callId: event.params.callId,
      callerUid: call.callerUid,
      callType: call.callType
    },
    android: { priority: "high", ttl: 60 * 1000 }
  });

  const stale = [];
  result.responses.forEach((response, index) => {
    if (!response.success &&
        ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(response.error?.code)) {
      const tokenDoc = tokensSnapshot.docs.find((doc) => doc.id === tokens[index]);
      if (tokenDoc) stale.push(tokenDoc.ref.delete());
    }
  });
  await Promise.all(stale);
  if (result.successCount > 0) {
    await deliveryRef.set({ sent: true, leaseUntil: 0, sentAt: FieldValue.serverTimestamp() }, { merge: true });
  }
  if (result.successCount === 0) throw new Error("Incoming call push delivery failed for all tokens; retrying.");
  console.info("Incoming call push result", { successCount: result.successCount, failureCount: result.failureCount });
});

// Cancel an incoming-call alert on the callee's devices as soon as the call
// is accepted, rejected, ended, or missed. This is data-only so Android does
// not create an uncancellable system notification on its own.
exports.cancelIncomingCallAlert = onDocumentWritten({
  document: "callSessions/{callId}",
  region: REGION,
  maxInstances: 20,
  retry: true
}, async (event) => {
  const before = event.data?.before?.data();
  const after = event.data?.after?.data();
  if (!after || !["accepted", "accepting", "rejected", "ended", "missed"].includes(after.status)) return;
  if (before?.status === after.status) return;

  const callId = event.params.callId;
  const cancelDeliveryRef = db.collection("notificationDelivery").doc("call_cancel_" + callId + "_" + after.status);
  const now = Date.now();
  const claimed = await db.runTransaction(async (tx) => {
    const snap = await tx.get(cancelDeliveryRef);
    const data = snap.exists ? snap.data() : {};
    if (data.sent === true || Number(data.leaseUntil || 0) > now) return false;
    tx.set(cancelDeliveryRef, {
      callId, status: after.status, sent: false,
      claimedAt: FieldValue.serverTimestamp(), leaseUntil: now + 2 * 60 * 1000
    }, { merge: true });
    return true;
  });
  if (!claimed) return;

  const participantUids = [...new Set([after.calleeUid, after.callerUid]
    .filter((uid) => typeof uid === "string" && uid.length > 0))];
  if (!participantUids.length) return;

  const tokenSnapshots = await Promise.all(participantUids.map((uid) =>
    db.collection("users").doc(uid).collection("fcmTokens").get()
  ));
  const tokenOwners = new Map();
  tokenSnapshots.forEach((snapshot) => snapshot.docs.forEach((doc) => tokenOwners.set(doc.id, doc.ref)));
  const tokens = [...tokenOwners.keys()];
  if (!tokens.length) throw new Error("No registered FCM tokens for call cancellation; retrying after lease expiry.");

  const result = await getMessaging().sendEachForMulticast({
    tokens,
    data: { type: "call_cancel", callId },
    android: { priority: "high", ttl: 60 * 1000 }
  });
  const stale = [];
  result.responses.forEach((response, index) => {
    if (!response.success &&
        ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(response.error?.code)) {
      const tokenRef = tokenOwners.get(tokens[index]);
      if (tokenRef) stale.push(tokenRef.delete());
    }
  });
  await Promise.all(stale);
  if (result.successCount > 0) {
    await cancelDeliveryRef.set({
      sent: true, leaseUntil: 0, callId, status: after.status, sentAt: FieldValue.serverTimestamp()
    }, { merge: true });
  }
  if (result.successCount === 0) throw new Error("Call cancellation push failed for all tokens; retrying.");
  console.info("Incoming call cancellation push result", {
    callId, status: after.status, successCount: result.successCount, failureCount: result.failureCount
  });
});

// Notify the recipient when a new friend request is created.
exports.notifyFriendRequest = onDocumentWritten({
  document: "friendRequests/{requestId}",
  region: REGION,
  maxInstances: 20,
  retry: true
}, async (event) => {
  const before = event.data?.before?.data();
  const request = event.data?.after?.data();
  if (!request || request.status !== "pending" || (before?.status === "pending") ||
      typeof request.fromUid !== "string" || typeof request.toUid !== "string" ||
      request.fromUid === request.toUid) return;

  // Transactional delivery lease prevents concurrent duplicate dispatches.
  const deliveryRef = db.collection("notificationDelivery").doc("friend_" + event.params.requestId + "_" + event.id);
  const claimId = createHash("sha256").update(event.id + ":" + Date.now()).digest("hex");
  const leaseMs = 5 * 60 * 1000;
  const claimed = await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(deliveryRef);
    const record = snapshot.exists ? snapshot.data() : {};
    if (record.sent === true) return false;
    const leaseUntil = record.leaseUntil?.toMillis ? record.leaseUntil.toMillis() : 0;
    if (record.claimId && leaseUntil > Date.now()) return false;
    tx.set(deliveryRef, { claimId, leaseUntil: Date.now() + leaseMs, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    return true;
  });
  if (!claimed) return;

  try {
  const tokensSnapshot = await db.collection("users").doc(request.toUid)
    .collection("fcmTokens").get();
  const tokens = tokensSnapshot.docs.map((doc) => doc.id).filter(Boolean);
  if (tokens.length === 0) {
    throw new Error("No registered FCM tokens; retry friend-request push delivery.");
  }

  const senderProfile = await db.collection("publicProfiles").doc(request.fromUid).get();
  const senderName = senderProfile.get("displayName") || request.fromName || "PPA Talk user";
  const result = await getMessaging().sendEachForMulticast({
    tokens,
    notification: {
      title: "New friend request",
      body: senderName + " sent you a friend request"
    },
    data: {
      type: "friend_request",
      requestId: event.params.requestId,
      fromUid: request.fromUid,
      title: "New friend request",
      body: senderName + " sent you a friend request"
    },
    android: {
      priority: "high",
      notification: {
        channelId: "ppa_general_notifications",
        sound: "default"
      }
    }
  });

  const staleTokens = [];
  result.responses.forEach((response, index) => {
    if (!response.success &&
        ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]
          .includes(response.error?.code)) {
      staleTokens.push(tokens[index]);
    }
  });
  if (staleTokens.length) {
    const batch = db.batch();
    staleTokens.forEach((token) => batch.delete(
      db.collection("users").doc(request.toUid).collection("fcmTokens").doc(token)
    ));
    await batch.commit();
  }
  if (result.successCount > 0) {
    await deliveryRef.set({ sent: true, claimId: FieldValue.delete(), leaseUntil: FieldValue.delete(), requestId: event.params.requestId, sentAt: FieldValue.serverTimestamp() }, { merge: true });
  } else {
    await db.runTransaction(async (tx) => {
      const snapshot = await tx.get(deliveryRef);
      if (snapshot.exists && snapshot.get("claimId") === claimId) tx.update(deliveryRef, { claimId: FieldValue.delete(), leaseUntil: FieldValue.delete() });
    });
    throw new Error("Friend-request push delivery failed for all tokens; retrying.");
  }
  } catch (error) {
    // Release the lease on any pre-delivery or processing error so retry can proceed immediately.
    await db.runTransaction(async (tx) => {
      const snapshot = await tx.get(deliveryRef);
      if (snapshot.exists && snapshot.get("claimId") === claimId && snapshot.get("sent") !== true) {
        tx.update(deliveryRef, { claimId: FieldValue.delete(), leaseUntil: FieldValue.delete() });
      }
    });
    throw error;
  }
});


// Notify the other participant whenever a new chat message is created.
exports.notifyNewChatMessage = onDocumentCreated({
  document: "chats/{chatId}/messages/{messageId}",
  region: REGION,
  maxInstances: 30,
  retry: true
}, async (event) => {
  const message = event.data?.data();
  if (!message || typeof message.uid !== "string" ||
      typeof message.text !== "string" || !message.text.trim()) return;

  const chatRef = db.collection("chats").doc(event.params.chatId);
  const chatSnapshot = await chatRef.get();
  if (!chatSnapshot.exists) return;
  const participants = chatSnapshot.get("participantIds");
  if (!Array.isArray(participants) || participants.length !== 2 ||
      !participants.includes(message.uid)) return;

  const recipientUid = participants.find((uid) => uid !== message.uid);
  if (typeof recipientUid !== "string") return;

  // Keep unread-count processing and push delivery status in the same marker,
  // so a retry can resume push delivery without incrementing unread twice.
  const messageCreatedAt = message.createdAt?.toDate ? message.createdAt.toDate() : null;
  let shouldNotify = true;
  const processedRef = chatRef.collection("notificationProcessed").doc(event.params.messageId);
  await db.runTransaction(async (transaction) => {
    const [latestChat, processed] = await Promise.all([
      transaction.get(chatRef), transaction.get(processedRef)
    ]);
    if (!latestChat.exists) {
      shouldNotify = false;
      return;
    }
    const lastReadAt = latestChat.get("lastReadAt_" + recipientUid);
    if (messageCreatedAt && lastReadAt?.toDate &&
        lastReadAt.toDate().getTime() >= messageCreatedAt.getTime()) {
      shouldNotify = false;
    }
    if (processed.exists) {
      shouldNotify = processed.get('pushSent') !== true;
      return;
    }
    if (shouldNotify) {
      transaction.set(chatRef, {
        ["unreadCount_" + recipientUid]: FieldValue.increment(1)
      }, { merge: true });
      transaction.set(
        db.collection("users").doc(recipientUid).collection("notifications").doc(event.params.messageId),
        {
          type: "chat_message",
          title: "New message",
          body: message.text.trim().replace(/\s+/g, " ").slice(0, 140),
          chatId: event.params.chatId,
          senderUid: message.uid,
          read: false,
          createdAt: FieldValue.serverTimestamp()
        },
        { merge: true }
      );
    }
    transaction.create(processedRef, {
      messageId: event.params.messageId,
      recipientUid,
      countedUnread: shouldNotify,
      pushSent: false,
      processedAt: FieldValue.serverTimestamp()
    });
  });
  if (!shouldNotify) return;

  const tokensSnapshot = await db.collection("users").doc(recipientUid)
    .collection("fcmTokens").get();
  const tokens = tokensSnapshot.docs.map((doc) => doc.id).filter(Boolean);
  if (!tokens.length) {
    throw new Error("No registered FCM tokens; retry chat push delivery.");
  }

  const senderProfile = await db.collection("publicProfiles").doc(message.uid).get();
  const senderName = senderProfile.get("displayName") || "PPA Talk user";
  const preview = message.text.trim().replace(/\s+/g, " ").slice(0, 140);
  const result = await getMessaging().sendEachForMulticast({
    tokens,
    // Data-only: PpaMessagingService renders a consistent Android notification
    // in foreground and background, using the app's chat notification channel.
    data: {
      type: "chat_message",
      title: senderName,
      body: preview,
      chatId: event.params.chatId,
      senderUid: message.uid
    },
    android: {
      priority: "high",
      ttl: 24 * 60 * 60 * 1000
    }
  });

  const stale = [];
  result.responses.forEach((response, index) => {
    if (!response.success &&
        ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]
          .includes(response.error?.code)) {
      stale.push(tokensSnapshot.docs.find((doc) => doc.id === tokens[index]).ref.delete());
    }
  });
  await Promise.all(stale);
  if (result.successCount > 0) {
    await processedRef.set({ pushSent: true, pushSentAt: FieldValue.serverTimestamp() }, { merge: true });
  } else {
    throw new Error("Chat push delivery failed for all tokens; retrying.");
  }
  console.info("Chat message push result", {
    chatId: event.params.chatId,
    successCount: result.successCount,
    failureCount: result.failureCount
  });
});



// Notify group members about new messages and write a private inbox item.
exports.notifyNewGroupMessage = onDocumentCreated({
  document: "groups/{groupId}/messages/{messageId}",
  region: REGION,
  maxInstances: 30,
  retry: true
}, async (event) => {
  const message = event.data?.data();
  if (!message || typeof message.uid !== "string" ||
      typeof message.text !== "string" || !message.text.trim()) return;

  const groupRef = db.collection("groups").doc(event.params.groupId);
  const groupSnapshot = await groupRef.get();
  if (!groupSnapshot.exists) return;
  const memberIds = groupSnapshot.get("memberIds");
  if (!Array.isArray(memberIds) || !memberIds.includes(message.uid)) return;
  const recipientUids = [...new Set(memberIds.filter((uid) =>
    typeof uid === "string" && uid !== message.uid
  ))];
  if (!recipientUids.length) return;

  const senderProfile = await db.collection("publicProfiles").doc(message.uid).get();
  const senderName = senderProfile.get("displayName") || "PPA CONNECT member";
  const groupName = groupSnapshot.get("name") || "Group";
  const preview = message.text.trim().replace(/\\s+/g, " ").slice(0, 140);
  const delivery = await Promise.all(recipientUids.map(async (recipientUid) => {
    const markerId = createHash("sha256")
      .update(event.params.groupId + ":" + event.params.messageId + ":" + recipientUid)
      .digest("hex");
    const markerRef = db.collection("notificationDelivery").doc("group_message_" + markerId);
    const claimId = await claimPushDelivery(markerRef);
    if (!claimId) return { recipientUid, skipped: true };

    try {
      const notificationRef = db.collection("users").doc(recipientUid)
        .collection("notifications").doc("group_" + event.params.groupId + "_" + event.params.messageId);
      await notificationRef.set({
        type: "group_message",
        title: groupName + " · " + senderName,
        body: preview,
        groupId: event.params.groupId,
        messageId: event.params.messageId,
        senderUid: message.uid,
        read: false,
        createdAt: FieldValue.serverTimestamp()
      }, { merge: true });

      const tokensSnapshot = await db.collection("users").doc(recipientUid)
        .collection("fcmTokens").get();
      const tokens = tokensSnapshot.docs.map((doc) => doc.id).filter(Boolean);
      if (!tokens.length) {
        await finishPushDelivery(markerRef, claimId, { reason: "no_registered_tokens" });
        return { recipientUid, successCount: 0, failureCount: 0 };
      }

      const result = await getMessaging().sendEachForMulticast({
        tokens,
        data: {
          type: "group_message",
          title: groupName + " · " + senderName,
          body: preview,
          groupId: event.params.groupId,
          messageId: event.params.messageId
        },
        android: { priority: "high", ttl: 24 * 60 * 60 * 1000 }
      });
      const stale = [];
      result.responses.forEach((response, index) => {
        if (!response.success && [
          "messaging/registration-token-not-registered",
          "messaging/invalid-registration-token"
        ].includes(response.error?.code)) stale.push(tokensSnapshot.docs[index].ref.delete());
      });
      await Promise.all(stale);
      if (result.successCount === 0) {
        throw new Error("Group message push delivery failed for all tokens; retrying.");
      }
      await finishPushDelivery(markerRef, claimId, {
        successCount: result.successCount,
        failureCount: result.failureCount
      });
      return { recipientUid, successCount: result.successCount, failureCount: result.failureCount };
    } catch (error) {
      await releasePushDelivery(markerRef, claimId);
      throw error;
    }
  }));
  console.info("Group message push result", {
    groupId: event.params.groupId,
    messageId: event.params.messageId,
    recipients: delivery.length,
    successful: delivery.reduce((sum, item) => sum + (item.successCount || 0), 0)
  });
});

// Deliver a private inbox item and FCM push when a group admin invites a member.
exports.notifyGroupInvitation = onDocumentCreated({
  document: "groupInvitations/{invitationId}",
  region: REGION,
  maxInstances: 20,
  retry: true
}, async (event) => {
  const invitation = event.data?.data();
  if (!invitation || invitation.status !== "pending" ||
      typeof invitation.invitedUid !== "string" ||
      typeof invitation.inviterUid !== "string" ||
      typeof invitation.groupId !== "string") return;

  const groupSnapshot = await db.collection("groups").doc(invitation.groupId).get();
  if (!groupSnapshot.exists) return;
  const adminIds = groupSnapshot.get("adminIds");
  if (!Array.isArray(adminIds) || !adminIds.includes(invitation.inviterUid)) return;

  const recipientUid = invitation.invitedUid;
  const markerRef = db.collection("notificationDelivery")
    .doc("group_invite_" + event.params.invitationId);
  const claimId = await claimPushDelivery(markerRef);
  if (!claimId) return;

  try {
    const senderSnapshot = await db.collection("publicProfiles").doc(invitation.inviterUid).get();
    const senderName = senderSnapshot.get("displayName") || "A group admin";
    const groupName = groupSnapshot.get("name") || invitation.groupName || "a group";
    const title = "Group invitation";
    const body = senderName + " invited you to join " + groupName + ".";
    const notificationId = "group_invite_" + event.params.invitationId;

    await db.collection("users").doc(recipientUid).collection("notifications")
      .doc(notificationId).set({
        type: "group_invitation",
        title,
        body,
        groupId: invitation.groupId,
        invitationId: event.params.invitationId,
        senderUid: invitation.inviterUid,
        read: false,
        createdAt: FieldValue.serverTimestamp()
      }, { merge: true });

    const tokenSnapshot = await db.collection("users").doc(recipientUid).collection("fcmTokens").get();
    const tokens = tokenSnapshot.docs.map((doc) => doc.id).filter(Boolean);
    if (!tokens.length) {
      await finishPushDelivery(markerRef, claimId, { reason: "no_registered_tokens" });
      return;
    }

    const result = await getMessaging().sendEachForMulticast({
      tokens,
      data: {
        type: "group_invitation",
        title,
        body,
        groupId: invitation.groupId,
        invitationId: event.params.invitationId
      },
      android: { priority: "high", ttl: 24 * 60 * 60 * 1000 }
    });
    const stale = [];
    result.responses.forEach((response, index) => {
      if (!response.success && [
        "messaging/registration-token-not-registered",
        "messaging/invalid-registration-token"
      ].includes(response.error?.code)) stale.push(tokenSnapshot.docs[index].ref.delete());
    });
    await Promise.all(stale);
    if (result.successCount === 0) {
      throw new Error("Group invitation push delivery failed for all tokens; retrying.");
    }
    await finishPushDelivery(markerRef, claimId, {
      successCount: result.successCount,
      failureCount: result.failureCount
    });
    console.info("Group invitation push result", {
      invitationId: event.params.invitationId,
      successCount: result.successCount,
      failureCount: result.failureCount
    });
  } catch (error) {
    await releasePushDelivery(markerRef, claimId);
    throw error;
  }
});

// Mint short-lived LiveKit room tokens only for authenticated participants in an active PPA Talk call.
const { defineSecret } = require("firebase-functions/params");
const { AccessToken } = require("livekit-server-sdk");
const LIVEKIT_API_KEY = defineSecret("LIVEKIT_API_KEY");
const LIVEKIT_API_SECRET = defineSecret("LIVEKIT_API_SECRET");
const LIVEKIT_URL = defineSecret("LIVEKIT_URL");
// Record each qualified Reel playback event. The client submits a fresh eventId
// only after playback reaches 50% of the Reel duration. Reusing an eventId is
// idempotent, so network retries cannot duplicate a single playback event.
exports.recordReelView = onCall(
  { region: REGION, maxInstances: 20 },
  async (request) => {
    const viewerUid = request.auth?.uid;
    if (!viewerUid) {
      throw new HttpsError("unauthenticated", "Sign in to view Reels.");
    }
    const reelId = request.data?.reelId;
    const eventId = request.data?.eventId;
    if (typeof reelId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(reelId)) {
      throw new HttpsError("invalid-argument", "A valid Reel ID is required.");
    }
    if (typeof eventId !== "string" || !/^[A-Za-z0-9_-]{16,100}$/.test(eventId)) {
      throw new HttpsError("invalid-argument", "A valid playback event ID is required.");
    }

    const watchedMs = Number(request.data?.watchedMs || 0);
    const durationMs = Number(request.data?.durationMs || 0);
    if (!Number.isFinite(watchedMs) || !Number.isFinite(durationMs) ||
        watchedMs < 0 || durationMs < 0 || watchedMs > 60 * 60 * 1000 ||
        durationMs > 60 * 60 * 1000 || (durationMs > 0 && watchedMs > durationMs * 1.5)) {
      throw new HttpsError("invalid-argument", "Invalid Reel watch duration.");
    }

    const postRef = db.collection("posts").doc(reelId);
    const eventRef = postRef.collection("views").doc(eventId);
    const interactionRef = db.collection("users").doc(viewerUid)
      .collection("reelInteractions").doc(reelId);
    const result = await db.runTransaction(async (tx) => {
      const postSnap = await tx.get(postRef);
      if (!postSnap.exists) {
        throw new HttpsError("not-found", "This Reel is no longer available.");
      }
      const post = postSnap.data() || {};
      const isReel = String(post.postType || "").toLowerCase() === "reel" ||
        String(post.postType || "").toLowerCase() === "reels" ||
        String(post.mediaType || "").toLowerCase().includes("video");
      if (!isReel) {
        throw new HttpsError("failed-precondition", "View counts are only recorded for Reels.");
      }

      const currentCount = Number(post.viewCount ?? post.views ?? 0);
      const safeCount = Number.isFinite(currentCount) && currentCount >= 0 ? currentCount : 0;
      const existingEvent = await tx.get(eventRef);
      const interactionSnap = await tx.get(interactionRef);
      if (existingEvent.exists) {
        return { counted: false, viewCount: safeCount };
      }

      const tags = Array.isArray(post.tags) ? post.tags :
        (Array.isArray(post.hashtags) ? post.hashtags : []);
      const normalizedTags = tags.filter((tag) => typeof tag === "string")
        .map((tag) => tag.trim().toLowerCase().replace(/^#/, "").slice(0, 40))
        .filter(Boolean).slice(0, 20);
      const qualifiedWatch = durationMs >= 1000 && watchedMs >= Math.min(3000, durationMs * 0.5);
      if (qualifiedWatch) {
        const previousWeight = Number(interactionSnap.get("weight") || 0);
        tx.set(interactionRef, {
          reelId,
          creatorUid: post.uid || "",
          tags: normalizedTags,
          weight: Math.min(5, Math.max(1, previousWeight + 1)),
          watchedMs: Math.min(watchedMs, durationMs),
          durationMs,
          watchedAt: FieldValue.serverTimestamp()
        }, { merge: true });
      }

      tx.create(eventRef, {
        eventId,
        viewerUid,
        reelId,
        creatorUid: post.uid || "",
        qualifiedAt: FieldValue.serverTimestamp()
      });
      tx.update(postRef, {
        viewCount: safeCount + 1,
        updatedAt: FieldValue.serverTimestamp()
      });
      return { counted: true, viewCount: safeCount + 1 };
    });
    return result;
  }
);

// Mint a custom token only for the identity authenticated on this callable request.
// The Android client uses this to switch between separately persisted FirebaseAuth
// sessions without ever storing account passwords on the device.
exports.issueOwnAccountSessionToken = onCall(
  { region: REGION, enforceAppCheck: true, maxInstances: 10 },
  async (request) => {
    const uid = request.auth?.uid;
    if (!uid) {
      throw new HttpsError("unauthenticated", "Sign in before switching accounts.");
    }
    await consumeRateLimit("account-session-token", uid, 30, 15 * 60 * 1000);
    return { token: await getAuth().createCustomToken(uid) };
  }
);


// Live Arena wallet, gift and battle APIs use the existing Firebase Auth identity
// and Firestore database. Purchases and creator payouts remain disabled until onboarding.
Object.assign(exports, require("./live-arena-firestore")({
  onCall, HttpsError, db, FieldValue, consumeRateLimit, REGION
}));