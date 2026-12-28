const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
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
const { verifyPaymentSignature, verifyWebhookSignature, toAmountPaise } = require("./marketplace-payments");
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
// Keep marketplace payment secrets and exports out of deployments that explicitly
// skip Razorpay. The payment implementation remains intact for a later deployment.
const RAZORPAY_DEPLOY_ENABLED = process.env.SKIP_RAZORPAY_DEPLOY !== "1";
let RAZORPAY_KEY_ID;
let RAZORPAY_KEY_SECRET;
let RAZORPAY_WEBHOOK_SECRET;
if (RAZORPAY_DEPLOY_ENABLED) {
  RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
  RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");
  RAZORPAY_WEBHOOK_SECRET = defineSecret("RAZORPAY_WEBHOOK_SECRET");
}

exports.createLiveKitToken = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 20,
  secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL]
}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in before joining a call.");
  await consumeRateLimit("livekit-token", uid, 12, 60 * 1000);

  const callId = typeof request.data?.callId === "string" ? request.data.callId.trim() : "";
  if (!/^[A-Za-z0-9_-]{10,128}$/.test(callId)) {
    throw new HttpsError("invalid-argument", "A valid call ID is required.");
  }

  const callRef = db.collection("callSessions").doc(callId);
  const callSnapshot = await callRef.get();
  if (!callSnapshot.exists) throw new HttpsError("not-found", "Call session was not found.");

  const call = callSnapshot.data();
  const isParticipant = call.callerUid === uid || call.calleeUid === uid;
  if (!isParticipant) throw new HttpsError("permission-denied", "You are not a participant in this call.");
  if (!["accepting", "accepted"].includes(call.status)) {
    throw new HttpsError("failed-precondition", "This call is not active.");
  }
  if (!["audio", "video"].includes(call.callType)) {
    throw new HttpsError("failed-precondition", "This call type is not supported.");
  }

  const apiKey = LIVEKIT_API_KEY.value();
  const apiSecret = LIVEKIT_API_SECRET.value();
  const serverUrl = LIVEKIT_URL.value();
  const urlHost = (() => {
    try { return new URL(serverUrl).host; } catch (_) { return "invalid-url"; }
  })();
  if (!apiKey || !apiSecret || !serverUrl || !/^wss:\/\//.test(serverUrl)) {
    console.error("LiveKit token config invalid", {
      hasApiKey: Boolean(apiKey),
      hasApiSecret: Boolean(apiSecret),
      hasServerUrl: Boolean(serverUrl),
      urlProtocolValid: /^wss:\/\//.test(serverUrl || "")
    });
    throw new HttpsError("failed-precondition", "LiveKit server configuration is incomplete.");
  }

  const now = Math.floor(Date.now() / 1000);
  const token = new AccessToken(apiKey, apiSecret, {
    identity: uid,
    ttl: "10m"
  });
  token.addGrant({
    roomJoin: true,
    room: callId,
    canPublish: true,
    canSubscribe: true,
    canPublishData: true
  });

  const jwt = await token.toJwt();
  // Decode only the JWT payload for diagnostics; never log the token or API secret.
  let claims;
  try {
    const payloadPart = jwt.split(".")[1];
    claims = JSON.parse(Buffer.from(payloadPart, "base64url").toString("utf8"));
  } catch (error) {
    console.error("LiveKit JWT payload decode failed", { errorName: error?.name || "Error" });
    throw new HttpsError("internal", "Could not validate the generated LiveKit token.");
  }

  const diagnostic = {
    urlHost,
    identityMatches: claims.sub === uid,
    issuerMatchesApiKey: claims.iss === apiKey,
    hasRoomJoinGrant: claims.video?.roomJoin === true,
    roomMatchesCall: claims.video?.room === callId,
    canPublish: claims.video?.canPublish === true,
    canSubscribe: claims.video?.canSubscribe === true,
    issuedAtPresent: Number.isFinite(claims.iat),
    notBeforePresent: claims.nbf == null || Number.isFinite(claims.nbf),
    expiresAtPresent: Number.isFinite(claims.exp),
    expiresInSeconds: Number.isFinite(claims.exp) ? claims.exp - now : null
  };
  console.info("LiveKit token diagnostics", diagnostic);

  if (!diagnostic.identityMatches || !diagnostic.issuerMatchesApiKey ||
      !diagnostic.hasRoomJoinGrant || !diagnostic.roomMatchesCall ||
      !diagnostic.canPublish || !diagnostic.canSubscribe ||
      !diagnostic.issuedAtPresent || !diagnostic.expiresAtPresent ||
      diagnostic.expiresInSeconds <= 0) {
    console.error("LiveKit generated token failed local validation", diagnostic);
    throw new HttpsError("internal", "Generated LiveKit token did not pass validation.");
  }

  return {
    serverUrl,
    token: jwt,
    roomName: callId,
    identity: uid
  };
});


// Mint a short-lived LiveKit token for an authorized PPA CONNECT Live Arena room.
exports.createLiveArenaLiveKitToken = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 20,
  secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL]
}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in before joining Live Arena.");
  await consumeRateLimit("live-arena-livekit-token", uid, 12, 60 * 1000);

  const roomId = typeof request.data?.roomId === "string" ? request.data.roomId.trim() : "";
  if (!/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) {
    throw new HttpsError("invalid-argument", "A valid Live Arena room ID is required.");
  }

  const [profileSnapshot, roomSnapshot] = await Promise.all([
    db.collection("liveArenaUsers").doc(uid).get(),
    db.collection("liveArenaRooms").doc(roomId).get()
  ]);
  if (!profileSnapshot.exists || profileSnapshot.get("status") !== "active") {
    throw new HttpsError("permission-denied", "An active Live ID is required.");
  }
  if (!roomSnapshot.exists || roomSnapshot.get("status") !== "live") {
    throw new HttpsError("not-found", "This Live Arena room is no longer active.");
  }

  const roomData = roomSnapshot.data();
  const isHost = roomData.hostUid === uid;
  const guestSnapshot = isHost ? null : await db.collection("liveArenaRooms").doc(roomId).collection("guests").doc(uid).get();
  const isAcceptedGuest = Boolean(guestSnapshot && guestSnapshot.exists && guestSnapshot.get("status") === "accepted");
  if (!isHost) {
    const moderation = await db.collection("liveArenaRoomModeration")
      .doc(roomId).collection("members").doc(uid).get();
    if (moderation.exists && ["blocked", "removed"].includes(moderation.get("status"))) {
      throw new HttpsError("permission-denied", "You are no longer allowed to join this Live.");
    }
    const access = await db.collection("liveArenaRoomAccess")
      .where("roomId", "==", roomId)
      .where("uid", "==", uid)
      .limit(1).get();
    const activeAccess = access.docs.filter((doc) => doc.get("activeInRoom") !== false);
    if (activeAccess.length === 0) {
      throw new HttpsError("permission-denied", "Join or rejoin this Live before connecting.");
    }
    if (roomData.visibility === "private") {
      const paidAccess = activeAccess.some((doc) => {
        const paidCoins = doc.get("paidCoins");
        return Number.isSafeInteger(paidCoins) && paidCoins > 0;
      });
      if (!paidAccess) {
        throw new HttpsError("permission-denied", "Pay the private Live entry fee before joining.");
      }
    }
  }

  const apiKey = LIVEKIT_API_KEY.value();
  const apiSecret = LIVEKIT_API_SECRET.value();
  const serverUrl = LIVEKIT_URL.value();
  if (!apiKey || !apiSecret || !serverUrl || !/^wss:\/\//.test(serverUrl)) {
    throw new HttpsError("failed-precondition", "LiveKit server configuration is incomplete.");
  }

  const liveKitRoomName = "live_arena_" + roomId;
  const token = new AccessToken(apiKey, apiSecret, {
    identity: uid,
    // Live Arena sessions can outlast a short-lived token. Android now requests
    // a fresh token before each reconnect; this longer TTL also covers brief outages.
    ttl: "30m",
    name: isHost ? String(roomData.hostName || "Live Creator").slice(0, 80) : "Live Viewer"
  });
  token.addGrant({
    roomJoin: true,
    room: liveKitRoomName,
    canPublish: isHost || isAcceptedGuest,
    canSubscribe: true,
    canPublishData: isHost || isAcceptedGuest
  });
  const jwt = await token.toJwt();
  return { serverUrl, token: jwt, roomName: liveKitRoomName, identity: uid, role: isHost ? "host" : isAcceptedGuest ? "guest" : "viewer" };
});

// Public ad delivery is read-only: clients receive only approved, date-valid campaign fields.
const AD_PLACEMENTS = new Set(["feed", "reels", "live"]);
function isCampaignActiveForDelivery(data, today) {
  return data && data.status === "approved" &&
    typeof data.startDate === "string" && data.startDate <= today &&
    typeof data.endDate === "string" && data.endDate >= today &&
    typeof data.destinationUrl === "string" && data.destinationUrl.startsWith("https://");
}
exports.getEligibleAdCampaigns = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to load sponsored content.");
  const placement = request.data?.placement;
  if (!AD_PLACEMENTS.has(placement)) throw new HttpsError("invalid-argument", "Choose a valid ad placement.");
  await consumeRateLimit("ad-campaign-delivery", uid, 60, 60 * 60 * 1000);
  const today = new Date().toISOString().slice(0, 10);
  const snap = await db.collection("adminAdCampaigns")
    .where("status", "==", "approved")
    .where("placement", "==", placement)
    .limit(100).get();
  const campaigns = snap.docs
    .filter(doc => isCampaignActiveForDelivery(doc.data(), today))
    .slice(0, 10)
    .map(doc => {
      const d = doc.data();
      return {
        id: doc.id,
        name: String(d.name || "Sponsored").slice(0, 100),
        advertiser: String(d.advertiser || "").slice(0, 80),
        placement,
        destinationUrl: d.destinationUrl
      };
    });
  return { campaigns, generatedAt: Date.now() };
});

// Record coarse, deduplicated delivery events. This is analytics only, not billing or spend settlement.
exports.recordAdCampaignEvent = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to record sponsored content activity.");
  const campaignId = request.data?.campaignId;
  const placement = request.data?.placement;
  const eventType = request.data?.eventType;
  if (typeof campaignId !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(campaignId) ||
      !AD_PLACEMENTS.has(placement) || !["impression", "click"].includes(eventType)) {
    throw new HttpsError("invalid-argument", "Invalid sponsored content event.");
  }
  await consumeRateLimit("ad-campaign-event", uid, 120, 60 * 60 * 1000);
  const campaignRef = db.collection("adminAdCampaigns").doc(campaignId);
  const campaignSnap = await campaignRef.get();
  const today = new Date().toISOString().slice(0, 10);
  if (!campaignSnap.exists || campaignSnap.get("placement") !== placement ||
      !isCampaignActiveForDelivery(campaignSnap.data(), today)) {
    throw new HttpsError("failed-precondition", "This campaign is not currently eligible.");
  }
  const dayKey = today.replace(/-/g, "");
  const eventKey = createHash("sha256")
    .update([uid, campaignId, placement, eventType, dayKey].join(":"))
    .digest("hex");
  const eventRef = db.collection("adCampaignEvents").doc(eventKey);
  try {
    await eventRef.create({
      uid, campaignId, placement, eventType, day: today,
      createdAt: FieldValue.serverTimestamp()
    });
    return { recorded: true, duplicate: false };
  } catch (error) {
    if (error.code === 6 || error.code === "already-exists") {
      return { recorded: true, duplicate: true };
    }
    throw error;
  }
});

// Create a Story record only after verifying the caller owns an uploaded Storage object.
// Server time is authoritative for both timestamps; the Android device clock is never trusted.
exports.createStoryRecord = onCall({
  region: REGION,
  enforceAppCheck: false,
  maxInstances: 30
}, async (request) => {
  const diagnosticId = createHash("sha256")
    .update(String(request.auth?.uid || "anonymous") + ":" + Date.now() + ":" + Math.random())
    .digest("hex").slice(0, 16);
  let stage = "validate-request";
  try {
    const uid = request.auth?.uid;
    if (!uid) {
      console.error("Story create denied", { diagnosticId, stage, reason: "unauthenticated" });
      throw new HttpsError("unauthenticated", "Please sign in again.", { diagnosticId, stage, reason: "unauthenticated" });
    }

    const authorName = typeof request.data?.authorName === "string"
      ? request.data.authorName.trim().slice(0, 80) : "";
    const mediaType = request.data?.mediaType;
    let storagePath = typeof request.data?.storagePath === "string" ? request.data.storagePath.trim() : "";
    while (storagePath.startsWith("/")) storagePath = storagePath.substring(1);
    const mediaUrl = typeof request.data?.mediaUrl === "string" ? request.data.mediaUrl.trim() : "";

    if (!authorName) {
      throw new HttpsError("invalid-argument", "Story author name is missing.", { diagnosticId, stage, reason: "missing-author-name" });
    }
    if (!["image", "video"].includes(mediaType)) {
      throw new HttpsError("invalid-argument", "Story media type must be image or video.", { diagnosticId, stage, reason: "invalid-media-type" });
    }
    if (mediaUrl.length > 4096) {
      throw new HttpsError("invalid-argument", "Story media URL is too long.", { diagnosticId, stage, reason: "media-url-too-long" });
    }

    let verifiedStoragePath = "";
    if (storagePath) {
      const parts = storagePath.split("/");
      if (parts.length !== 3 || !["stories", "reels"].includes(parts[0]) || parts[1] !== uid ||
          !parts[2] || parts[2] === "." || parts[2] === "..") {
        console.error("Story create denied", { diagnosticId, stage, reason: "storage-path-owner-mismatch", uid, folder: parts[0] || "", segmentCount: parts.length });
        throw new HttpsError("permission-denied", "Uploaded Story file does not belong to this account.", { diagnosticId, stage, reason: "storage-path-owner-mismatch" });
      }
      // A Reel shared to Story references the already-uploaded Reel object.
      // Only owner-scoped Story/Reel media paths are accepted.
      verifiedStoragePath = storagePath;
    } else if (!/^https:\/\//i.test(mediaUrl)) {
      throw new HttpsError("invalid-argument", "Story media is missing. Please upload the media again.", { diagnosticId, stage, reason: "missing-media" });
    }

    let storageMetadata = null;
    if (verifiedStoragePath) {
      stage = "verify-storage-object";
      const file = getStorage().bucket().file(verifiedStoragePath);
      const [exists] = await file.exists();
      if (!exists) {
        console.error("Story create failed", { diagnosticId, stage: "verify-storage-object", uid, path: verifiedStoragePath, reason: "object-not-found" });
        throw new HttpsError("not-found", "Uploaded Story file was not found in Firebase Storage.", { diagnosticId, stage: "verify-storage-object", reason: "object-not-found" });
      }
      [storageMetadata] = await file.getMetadata();
      const contentType = String(storageMetadata.contentType || "").toLowerCase();
      if (mediaType === "image" && !contentType.startsWith("image/")) {
        throw new HttpsError("failed-precondition", "Uploaded file is not an image.", { diagnosticId, stage: "verify-storage-metadata", reason: "media-type-mismatch", contentType });
      }
      if (mediaType === "video" && !contentType.startsWith("video/")) {
        throw new HttpsError("failed-precondition", "Uploaded file is not a video.", { diagnosticId, stage: "verify-storage-metadata", reason: "media-type-mismatch", contentType });
      }
    }

    stage = "create-firestore-story-record";
    const createdAt = FieldValue.serverTimestamp();
    const expiresAt = new Date(Date.now() + 24 * 60 * 60 * 1000);
    const storyRef = db.collection("stories").doc();
    await storyRef.create({
      uid,
      authorName,
      mediaUrl: verifiedStoragePath ? "" : mediaUrl,
      storagePath: verifiedStoragePath,
      mediaType,
      createdAt,
      expiresAt
    });

    console.info("Story record created", {
      diagnosticId, stage: "complete", storyId: storyRef.id, uid,
      mediaType, hasStoragePath: Boolean(verifiedStoragePath),
      contentType: storageMetadata?.contentType || "external-url",
      expiresAt: expiresAt.toISOString()
    });
    return {
      success: true,
      storyId: storyRef.id,
      diagnosticId,
      createdAt: Date.now(),
      expiresAt: expiresAt.getTime()
    };
  } catch (error) {
    const code = error instanceof HttpsError ? error.code : (error?.code || "internal");
    console.error("Story record creation failed", {
      diagnosticId, stage: error?.details?.stage || stage,
      code, message: error?.message || String(error),
      reason: error?.details?.reason || "unclassified"
    });
    if (error instanceof HttpsError) throw error;
    throw new HttpsError("internal", "Story record could not be saved. Share the diagnostic ID with support.", {
      diagnosticId, stage, reason: "server-write-failed", firebaseCode: String(code)
    });
  }
});

// Authorize and mint a short-lived URL for media attached to a Firestore post or story.
// This endpoint intentionally accepts a Firestore document ID and verifies the stored
// object path; clients cannot request arbitrary objects from another user's folder.
exports.deleteStoryRecord = onCall({
  region: REGION,
  enforceAppCheck: false,
  maxInstances: 30
}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Please sign in to delete your Story.");

  const storyId = typeof request.data?.storyId === "string" ? request.data.storyId.trim() : "";
  if (!storyId || storyId.length > 150 || storyId.includes("/")) {
    throw new HttpsError("invalid-argument", "A valid Story ID is required.");
  }

  const storyRef = db.collection("stories").doc(storyId);
  const snapshot = await storyRef.get();
  if (!snapshot.exists) return { success: true, deleted: false, alreadyDeleted: true };

  const story = snapshot.data() || {};
  if (story.uid !== uid) {
    console.warn("Story delete denied", { uid, storyId, ownerUid: story.uid || "" });
    throw new HttpsError("permission-denied", "You can delete only your own Stories.");
  }

  const storagePath = typeof story.storagePath === "string" ? story.storagePath.trim() : "";
  if (storagePath) {
    const parts = storagePath.split("/");
    const validOwnerPath = parts.length === 3 &&
      ["stories", "reels"].includes(parts[0]) &&
      parts[1] === uid && Boolean(parts[2]) &&
      parts[2] !== "." && parts[2] !== "..";
    if (!validOwnerPath) {
      console.error("Story delete rejected unsafe storage path", { uid, storyId, folder: parts[0] || "", segmentCount: parts.length });
      throw new HttpsError("failed-precondition", "Story media path is invalid. Contact support.");
    }
    // A Reel shared to Story must remain available on the Feed after the Story expires
    // or is deleted. Delete the object only when it belongs to the dedicated stories folder.
    if (parts[0] === "stories") {
      await getStorage().bucket().file(storagePath).delete({ ignoreNotFound: true });
    }
  }

  await storyRef.delete();
  console.info("Story deleted", { uid, storyId, hadStorageObject: Boolean(storagePath), preservedReelObject: storagePath.startsWith("reels/") });
  return { success: true, deleted: true, storyId };
});

exports.getSecureMediaUrl = onCall({
  region: REGION,
  // Temporarily disable App Check on this endpoint to isolate App Check rejection.
  // Firebase Auth, ownership, audience, path and record validation remain enforced.
  enforceAppCheck: false,
  maxInstances: 30
}, async (request) => {
  const viewerUid = request.auth?.uid;
  if (!viewerUid) throw new HttpsError("unauthenticated", "Sign in to view this media.");
  await consumeRateLimit("secure-media-url", viewerUid, 120, 60 * 1000);

  const requestedMediaType = request.data?.mediaType;
  // Android feed passes "image" for photo posts; normalize it to a post record.
  const mediaType = requestedMediaType === "image" ? "post" :
    requestedMediaType === "video" ? "reel" : requestedMediaType;
  const collection = mediaType === "story" ? "stories" :
    (mediaType === "post" || mediaType === "reel") ? "posts" : "";
  const documentId = typeof request.data?.documentId === "string" ? request.data.documentId.trim() : "";
  const rawObjectPath = typeof request.data?.objectPath === "string" ? request.data.objectPath.trim() : "";
  // Normalize every supported Firebase Storage reference to the same bucket-relative
  // object name before comparing the request with the Firestore attachment fields.
  // This keeps the attachment check strict while handling gs://, download URLs,
  // URL-encoded object names and plain Storage paths consistently.
  const normalizeStorageObjectPath = (value) => {
    if (typeof value !== "string") return "";
    let path = value.trim().replace(/^\/+/, "");
    const gsMatch = /^gs:\/\/[^/]+\/(.+)$/.exec(path);
    if (gsMatch) path = gsMatch[1];
    const urlMatch = /^https?:\/\/[^/]+\/v0\/b\/[^/]+\/o\/([^?]+)/.exec(path);
    if (urlMatch) {
      try { path = decodeURIComponent(urlMatch[1]); } catch (_) { path = urlMatch[1]; }
    }
    if (path.startsWith("o/")) path = path.substring(2);
    return path.replace(/^\/+/, "");
  };
  let objectPath = normalizeStorageObjectPath(rawObjectPath);
  if (!collection) { console.error("Secure media rejected request", { stage: "media-type", requestedMediaType }); throw new HttpsError("invalid-argument", "Unsupported media type."); }
  if (!/^[A-Za-z0-9_-]{1,150}$/.test(documentId)) {
    console.error("Secure media invalid document ID", {mediaType, documentIdLength: documentId.length});
    throw new HttpsError("invalid-argument", "Invalid post/story document ID.");
  }
  const docSnapshot = await db.collection(collection).doc(documentId).get();
  if (!docSnapshot.exists) { console.error("Secure media record not found", { stage: "firestore-lookup", mediaType, collection, documentId }); throw new HttpsError("not-found", "Media record was not found."); }
  const record = docSnapshot.data();
  const ownerUid = record.uid;
  // Treat Firestore's storagePath as canonical rather than rejecting client formatting.
  // The request path is only required to identify the same stored object.
  const canonicalStoragePath = normalizeStorageObjectPath(record.storagePath);
  const savedPostPaths = Array.isArray(record.mediaPaths)
    ? [...new Set(record.mediaPaths.map(normalizeStorageObjectPath).filter(Boolean))]
    : [];
  // A multi-photo feed item must resolve to the exact requested object. Compare
  // normalized Storage object names so equivalent gs://, HTTPS and encoded
  // references do not produce a false "not attached" error. Never select a
  // different photo or accept an object absent from the post record.
  const requestedPathIsSaved = mediaType === "post" && objectPath &&
    (savedPostPaths.includes(objectPath) || canonicalStoragePath === objectPath);
  if (mediaType === "post" && objectPath && !requestedPathIsSaved) {
    console.error("Secure media rejected unsaved post photo path", {
      documentId,
      requestedPath: objectPath,
      savedPathCount: savedPostPaths.length,
      hasCanonicalStoragePath: Boolean(canonicalStoragePath)
    });
    throw new HttpsError("permission-denied", "This photo is not attached to the requested post.");
  }
  const storedReference = requestedPathIsSaved ? objectPath :
    (canonicalStoragePath ||
      (typeof record.mediaUrl === "string" ? record.mediaUrl.trim() :
        (typeof record.imageUrl === "string" ? record.imageUrl.trim() : "")));
  // Normalize legacy Firebase URLs and gs:// references using prefix parsing.
  let canonicalPath = storedReference;
  while (canonicalPath.startsWith("/")) canonicalPath = canonicalPath.substring(1);
  if (canonicalPath.startsWith("gs://")) {
    const bucketSlash = canonicalPath.indexOf("/", 5);
    canonicalPath = bucketSlash >= 0 ? canonicalPath.substring(bucketSlash + 1) : "";
  }
  if (canonicalPath.startsWith("http://") || canonicalPath.startsWith("https://")) {
    const objectMarker = canonicalPath.indexOf("/o/");
    if (objectMarker >= 0) {
      const encodedObject = canonicalPath.substring(objectMarker + 3).split("?")[0];
      try { canonicalPath = decodeURIComponent(encodedObject); } catch (_) { canonicalPath = encodedObject; }
    }
  }
  if (canonicalPath.startsWith("o/")) canonicalPath = canonicalPath.substring(2);
  const pathSegments = canonicalPath.split("/");
  const objectFolder = pathSegments[0];
  const folderMatchesType = mediaType === "story"
    ? ["stories", "reels"].includes(objectFolder)
    : mediaType === "reel"
      ? objectFolder === "reels" && record.postType === "reel"
      : ["post_photos", "profile_photos", "cover_photos"].includes(objectFolder) || (objectFolder === "reels" && record.postType === "reel");
  // Accept nested object-name segments as valid bucket-relative Storage paths.
  // Firebase object names may contain additional slash-separated segments.
  const canonicalStructureValid = pathSegments.length >= 3 &&
    ["post_photos", "profile_photos", "cover_photos", "stories", "reels"].includes(pathSegments[0]) &&
    pathSegments.every((segment) => segment && segment !== "." && segment !== "..") &&
    pathSegments[1].length <= 128 &&
    pathSegments.slice(2).join("/").length <= 900;
  if (!canonicalPath) {
    console.error("Secure media record missing storagePath", {mediaType, documentId});
    throw new HttpsError("failed-precondition", "Media record is missing storagePath.");
  }
  if (!canonicalStructureValid) {
    console.error("Secure media canonical path malformed", {mediaType, documentId, segmentCount: pathSegments.length, folder: objectFolder});
    throw new HttpsError("failed-precondition", "Media record storagePath has an invalid structure.");
  }
  if (typeof ownerUid !== "string" || !ownerUid.trim()) {
    console.error("Secure media record missing owner UID", {mediaType, documentId});
    throw new HttpsError("failed-precondition", "Media record is missing its owner UID.");
  }
  if (pathSegments[1] !== ownerUid) {
    console.error("Secure media owner/path mismatch", {mediaType, documentId, ownerUidLength: ownerUid.length, pathUidLength: pathSegments[1]?.length || 0});
    throw new HttpsError("permission-denied", "Media owner does not match storagePath.");
  }
  if (!folderMatchesType) {
    console.error("Secure media folder/type mismatch", {mediaType, documentId, folder: objectFolder, postType: record.postType || ""});
    throw new HttpsError("permission-denied", "Media storage folder does not match media type.");
  }
  // Firestore record is canonical; request path is not used as an additional
  // string equality check because equivalent Firebase references may differ in encoding.
  objectPath = canonicalPath;

  if (mediaType === "story") {
    const expiresAt = record.expiresAt?.toMillis ? record.expiresAt.toMillis() : 0;
    if (!expiresAt || expiresAt <= Date.now()) {
      console.error("Secure media story expired or expiry missing", { stage: "story-expiry", documentId });
      throw new HttpsError("not-found", "This story has expired or has no valid expiry.");
    }
  }

  let canView = viewerUid === ownerUid;
  const profileSnapshot = await db.collection("publicProfiles").doc(ownerUid).get();
  const visibility = profileSnapshot.get("profileVisibility") || "private";
  if (collection === "posts") {
    const audience = typeof record.audience === "string" ? record.audience.toLowerCase() : "public";
    if (!["public", "friends", "private"].includes(audience)) {
      console.error("Secure media invalid post audience", { stage: "post-audience", documentId, audience });
      throw new HttpsError("permission-denied", "This post has an invalid audience setting.");
    }
    canView = canView || (audience === "public" && visibility === "public");
    if (!canView && audience !== "private") {
      const pairIds = [ownerUid + "_" + viewerUid, viewerUid + "_" + ownerUid];
      const [friendEntry, requestSnapshots] = await Promise.all([
        db.collection("friends").doc(ownerUid).collection("list").doc(viewerUid).get(),
        Promise.all(pairIds.map((id) => db.collection("friendRequests").doc(id).get()))
      ]);
      canView = friendEntry.exists && requestSnapshots.some((snapshot) =>
        snapshot.exists && snapshot.get("status") === "accepted"
      );
    }
  } else {
    // Honor explicit story audience settings; retain profile-visibility fallback for legacy stories.
    const storyAudience = typeof record.audience === "string" ? record.audience.toLowerCase() : "";
    if (storyAudience && !["public", "friends", "private"].includes(storyAudience)) {
      console.error("Secure media invalid story audience", { stage: "story-audience", documentId, storyAudience });
      throw new HttpsError("permission-denied", "This story has an invalid audience setting.");
    }
    canView = canView || (storyAudience === "public" && visibility === "public") ||
      (!storyAudience && visibility === "public");
    const allowFriendAccess = ["public", "friends"].includes(storyAudience) || (!storyAudience && !canView);
    if (!canView && allowFriendAccess) {
      const pairIds = [ownerUid + "_" + viewerUid, viewerUid + "_" + ownerUid];
      const [friendEntry, requestSnapshots] = await Promise.all([
        db.collection("friends").doc(ownerUid).collection("list").doc(viewerUid).get(),
        Promise.all(pairIds.map((id) => db.collection("friendRequests").doc(id).get()))
      ]);
      canView = friendEntry.exists && requestSnapshots.some((snapshot) =>
        snapshot.exists && snapshot.get("status") === "accepted"
      );
    }
  }
  if (!canView) { console.error("Secure media access denied", { stage: "audience-check", mediaType, documentId, collection, audience: record.audience || "legacy-default", profileVisibility: visibility, viewerIsOwner: viewerUid === ownerUid }); throw new HttpsError("permission-denied", "You cannot view this media."); }

  const file = getStorage().bucket().file(objectPath);
  const [exists] = await file.exists();
  if (!exists) { console.error("Secure media Storage object missing", { stage: "storage-exists", mediaType, documentId, folder: objectFolder, pathSegmentCount: pathSegments.length }); throw new HttpsError("not-found", "Media file was not found."); }
  const [metadata] = await file.getMetadata();
  if (metadata.metadata?.firebaseStorageDownloadTokens) {
    await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: null } });
  }
  let signedUrl;
  try {
    [signedUrl] = await file.getSignedUrl({ action: "read", expires: Date.now() + 5 * 60 * 1000 });
  } catch (error) {
    console.error("Secure media signed URL generation failed", { stage: "signed-url", mediaType, documentId, code: error?.code || "unknown", name: error?.name || "Error" });
    throw error;
  }
  // Return the exact Storage object selected by the resolver for client-side
  // diagnostics. The signed URL remains the only media URL exposed to clients.
  console.info("Secure media URL resolved", {
    mediaType,
    documentId,
    requestedObjectPath: rawObjectPath,
    resolvedObjectPath: objectPath
  });
  return { url: signedUrl, objectPath, expiresInSeconds: 300 };
});

exports.getSecureProfileMediaUrl = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 20
}, async (request) => {
  const viewerUid = request.auth?.uid;
  if (!viewerUid) throw new HttpsError("unauthenticated", "Sign in to view this photo.");
  await consumeRateLimit("secure-profile-media-url", viewerUid, 60, 60 * 1000);

  const profileUid = typeof request.data?.profileUid === "string" ? request.data.profileUid.trim() : "";
  const objectPath = typeof request.data?.objectPath === "string" ? request.data.objectPath.trim() : "";
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(profileUid) ||
      !new RegExp("^(profile_photos|cover_photos)/" + profileUid + "/original_[A-Za-z0-9_.-]+$").test(objectPath)) {
    throw new HttpsError("invalid-argument", "Invalid profile media reference.");
  }

  const profileSnapshot = await db.collection("publicProfiles").doc(profileUid).get();
  if (!profileSnapshot.exists) throw new HttpsError("not-found", "Profile was not found.");
  const expectedPathField = objectPath.startsWith("profile_photos/") ? "photoOriginalPath" : "coverPhotoOriginalPath";
  const storedPath = profileSnapshot.get(expectedPathField);
  if (storedPath !== objectPath) {
    throw new HttpsError("permission-denied", "The requested original photo is not the profile's current stored media.");
  }
  const visibility = profileSnapshot.get("profileVisibility");
  let canView = viewerUid === profileUid || visibility === "public";
  if (!canView) {
    const pairIds = [profileUid + "_" + viewerUid, viewerUid + "_" + profileUid];
    const [friendEntry, requestSnapshots] = await Promise.all([
      db.collection("friends").doc(profileUid).collection("list").doc(viewerUid).get(),
      Promise.all(pairIds.map((id) => db.collection("friendRequests").doc(id).get()))
    ]);
    canView = friendEntry.exists && requestSnapshots.some((snapshot) =>
      snapshot.exists && snapshot.get("status") === "accepted"
    );
  }
  if (!canView) throw new HttpsError("permission-denied", "Only the owner, public viewers, or accepted friends can view this original photo.");

  const file = getStorage().bucket().file(objectPath);
  const [exists] = await file.exists();
  if (!exists) throw new HttpsError("not-found", "Original photo was not found.");
  const [metadata] = await file.getMetadata();
  if (metadata.metadata?.firebaseStorageDownloadTokens) {
    await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: null } });
  }
  const [signedUrl] = await file.getSignedUrl({ action: "read", expires: Date.now() + 5 * 60 * 1000 });
  return { url: signedUrl, expiresInSeconds: 300 };
});

// One-time owner-triggered migration for legacy post, story and reel media.
// Backfills trusted object paths and revokes bearer download tokens.
exports.revokeLegacyContentMediaTokens = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 5
}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to secure your media.");
  const requestedUid = typeof request.data?.ownerUid === "string" ? request.data.ownerUid.trim() : "";
  if (requestedUid !== uid) throw new HttpsError("permission-denied", "Only the media owner can migrate their media.");
  const markerRef = db.collection("users").doc(uid);
  const marker = await markerRef.get();
  if (marker.get("contentMediaTokensRevokedAt")) return { alreadySecured: true, migratedCount: 0, revokedCount: 0 };
  await consumeRateLimit("content-media-migration", uid, 1, 60 * 60 * 1000);

  const bucket = getStorage().bucket();
  let migratedCount = 0;
  let revokedCount = 0;
  for (const collection of ["posts", "stories"]) {
    let query = db.collection(collection).where("uid", "==", uid).orderBy(FieldPath.documentId()).limit(200);
    while (true) {
      const page = await query.get();
      if (page.empty) break;
      for (const doc of page.docs) {
        const record = doc.data();
        let objectPath = typeof record.storagePath === "string" ? record.storagePath : "";
        if (!objectPath && typeof record.mediaUrl === "string") {
          try {
            const parsed = new URL(record.mediaUrl);
            const objectSegment = parsed.pathname.split("/o/")[1];
            if (objectSegment) objectPath = decodeURIComponent(objectSegment);
          } catch (_) {}
        }
        const isFirebaseStorageUrl = typeof record.mediaUrl === "string" &&
          /https:\/\/firebasestorage\.googleapis\.com\//i.test(record.mediaUrl);
        const validObjectPath = /^(post_photos|stories|reels)\/[A-Za-z0-9_-]{1,128}\/[A-Za-z0-9_.-]{1,180}$/.test(objectPath);
        if (!validObjectPath) {
          // External media URLs are not managed by this Firebase migration.
          // A malformed stored path or legacy Firebase URL must fail closed.
          if (objectPath || isFirebaseStorageUrl) {
            throw new HttpsError("failed-precondition",
              "A legacy Firebase media reference could not be mapped safely. Migration stopped without marking this account secured.");
          }
          continue;
        }
        if (objectPath.split("/")[1] !== uid) {
          throw new HttpsError("failed-precondition",
            "A media object path does not belong to this account. Migration stopped without marking this account secured.");
        }
        const folder = objectPath.split("/")[0];
        const validFolder = collection === "stories"
          ? ["stories", "reels"].includes(folder)
          : ["post_photos", "reels"].includes(folder);
        if (!validFolder) {
          throw new HttpsError("failed-precondition",
            "A media object is stored in an unexpected folder. Migration stopped without marking this account secured.");
        }

        const file = bucket.file(objectPath);
        const [exists] = await file.exists();
        if (!exists) {
          throw new HttpsError("failed-precondition",
            "A referenced media object is missing from Storage. Migration stopped without marking this account secured.");
        }
        const [metadata] = await file.getMetadata();
        if (metadata.metadata?.firebaseStorageDownloadTokens) {
          await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: null } });
          revokedCount += 1;
        }
        if (record.storagePath !== objectPath) {
          await doc.ref.update({ storagePath: objectPath });
          migratedCount += 1;
        }
      }
      if (page.size < 200) break;
      query = db.collection(collection).where("uid", "==", uid).orderBy(FieldPath.documentId()).startAfter(page.docs[page.docs.length - 1]).limit(200);
    }
  }
  await markerRef.set({ contentMediaTokensRevokedAt: FieldValue.serverTimestamp() }, { merge: true });
  console.info("Legacy content media migration completed", { uid, migratedCount, revokedCount });
  return { alreadySecured: false, migratedCount, revokedCount };
});

exports.revokeLegacyProfileMediaTokens = onCall({
  region: REGION,
  enforceAppCheck: true,
  maxInstances: 10
}, async (request) => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in to secure your profile photos.");
  const profileUid = typeof request.data?.profileUid === "string" ? request.data.profileUid.trim() : "";
  if (profileUid !== uid) throw new HttpsError("permission-denied", "Only the profile owner can secure legacy photo links.");

  const markerRef = db.collection("users").doc(uid);
  const marker = await markerRef.get();
  const legacyMediaAlreadySecured = !!marker.get("profileMediaTokensRevokedAt");
  const directoryPrivacyAlreadySecured = !!marker.get("profileDirectoryPrivacyV2At");
  if (legacyMediaAlreadySecured && directoryPrivacyAlreadySecured) {
    return { alreadySecured: true, directoryPrivacySecured: true };
  }

  const bucket = getStorage().bucket();
  let revokedCount = 0;
  for (const folder of ["profile_photos", "cover_photos"]) {
    const [files] = await bucket.getFiles({ prefix: folder + "/" + uid + "/original_" });
    for (const file of files) {
      const [metadata] = await file.getMetadata();
      if (metadata.metadata?.firebaseStorageDownloadTokens) {
        await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: null } });
        revokedCount += 1;
      }
    }
  }
  // Replace legacy token URLs in the profile document with non-secret object paths.
  const profileRef = db.collection("publicProfiles").doc(uid);
  const profileDoc = await profileRef.get();
  if (profileDoc.exists) {
    const profileUpdates = {};
    for (const [urlField, pathField, folder] of [
      ["photoOriginalUrl", "photoOriginalPath", "profile_photos"],
      ["coverPhotoOriginalUrl", "coverPhotoOriginalPath", "cover_photos"]
    ]) {
      const legacyUrl = profileDoc.get(urlField);
      let objectPath = profileDoc.get(pathField);
      if (!objectPath && typeof legacyUrl === "string") {
        try {
          const parsed = new URL(legacyUrl);
          const objectSegment = parsed.pathname.split("/o/")[1];
          if (objectSegment) objectPath = decodeURIComponent(objectSegment);
        } catch (_) {}
      }
      const validOriginalPath = typeof objectPath === "string" &&
        new RegExp("^" + folder + "/" + uid + "/original_[A-Za-z0-9_.-]+$").test(objectPath);
      if (validOriginalPath) {
        profileUpdates[pathField] = objectPath;
        profileUpdates[urlField] = FieldValue.delete();
      } else if (objectPath) {
        // Do not migrate an untrusted or malformed path into the profile record.
        console.warn("Skipping malformed legacy original media path", { uid, folder });
      }
    }
    if (Object.keys(profileUpdates).length) await profileRef.update(profileUpdates);
  }

  // Keep existing profile-photo feed posts rendering with their safe thumbnail URLs.
  const profilePosts = await db.collection("posts").where("uid", "==", uid).get();
  let migratedPostCount = 0;
  for (const postDoc of profilePosts.docs) {
    const post = postDoc.data();
    if (!["profile", "cover"].includes(post.photoKind) || typeof post.thumbnailUrl !== "string" || !post.thumbnailUrl) continue;
    let originalPath = post.originalPath;
    if (!originalPath && typeof post.mediaUrl === "string") {
      try {
        const parsed = new URL(post.mediaUrl);
        const objectSegment = parsed.pathname.split("/o/")[1];
        if (objectSegment) originalPath = decodeURIComponent(objectSegment);
      } catch (_) {}
    }
    const update = { mediaUrl: post.thumbnailUrl };
    if (typeof originalPath === "string" &&
        (originalPath.startsWith("profile_photos/" + uid + "/original_") ||
         originalPath.startsWith("cover_photos/" + uid + "/original_"))) {
      update.originalPath = originalPath;
    }
    await postDoc.ref.update(update);
    migratedPostCount += 1;
  }

  // Remove bearer photo URLs from the signed-in-readable directory for private
  // profiles. Name and username remain discoverable; media URLs do not.
  const currentProfile = await db.collection("publicProfiles").doc(uid).get();
  const visibility = currentProfile.get("profileVisibility") || "private";
  if (visibility !== "public") {
    await db.collection("profileDirectory").doc(uid).set({
      uid,
      displayName: currentProfile.get("displayName") || "PPA Talk user",
      username: currentProfile.get("username") || "",
      photoUrl: FieldValue.delete(),
      coverPhotoUrl: FieldValue.delete(),
      profileVisibility: visibility,
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
  }

  const markerUpdates = {
    profileDirectoryPrivacyV2At: FieldValue.serverTimestamp()
  };
  if (!legacyMediaAlreadySecured) {
    markerUpdates.profileMediaTokensRevokedAt = FieldValue.serverTimestamp();
  }
  await markerRef.set(markerUpdates, { merge: true });
  return {
    alreadySecured: false,
    directoryPrivacySecured: true,
    revokedCount,
    migratedPostCount
  };
});


if (RAZORPAY_DEPLOY_ENABLED) {
  // Marketplace payments are deliberately TEST-MODE ONLY until the merchant
  // completes onboarding and explicitly approves a separate live-payment release.
  const MARKETPLACE_FULFILMENT = ["Seller Delivery", "Self Pickup", "Local Meet-up"];
  
  function requireRazorpayTestCredentials() {
    const keyId = RAZORPAY_KEY_ID.value();
    const keySecret = RAZORPAY_KEY_SECRET.value();
    if (!keyId || !keySecret || !keyId.startsWith("rzp_test_")) {
      throw new HttpsError(
        "failed-precondition",
        "Razorpay Test Mode is not configured. Add RAZORPAY_KEY_ID (rzp_test_...) and RAZORPAY_KEY_SECRET in Firebase Secret Manager."
      );
    }
    return { keyId, keySecret };
  }
  
  async function razorpayApi(path, method, body, credentials) {
    const response = await fetch("https://api.razorpay.com/v1/" + path, {
      method,
      headers: {
        "Authorization": "Basic " + Buffer.from(credentials.keyId + ":" + credentials.keySecret).toString("base64"),
        "Content-Type": "application/json"
      },
      ...(body ? { body: JSON.stringify(body) } : {})
    });
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
      console.error("Razorpay API request failed", { path, status: response.status, code: payload.error?.code });
      throw new HttpsError("unavailable", "Razorpay test service could not process this request.");
    }
    return payload;
  }
  
  async function finalizeCapturedMarketplaceOrder(orderId, payment) {
    const orderRef = db.collection("marketplaceOrders").doc(orderId);
    const listingRef = db.collection("listings").doc(payment.listingId);
    return db.runTransaction(async (tx) => {
      const orderSnap = await tx.get(orderRef);
      if (!orderSnap.exists) throw new Error("Marketplace order not found.");
      const order = orderSnap.data();
      if (order.paymentStatus === "captured" || order.status === "paid") {
        return { alreadyProcessed: true, status: "paid" };
      }
      const listingSnap = await tx.get(listingRef);
      if (!listingSnap.exists) {
        tx.update(orderRef, {
          paymentStatus: "refund_required",
          status: "payment_review",
          providerPaymentId: payment.id,
          updatedAt: FieldValue.serverTimestamp()
        });
        return { alreadyProcessed: false, status: "refund_required" };
      }
      const stock = Number(listingSnap.get("stock") || 0);
      const quantity = Number(order.quantity || 1);
      if (stock < quantity) {
        tx.update(orderRef, {
          paymentStatus: "refund_required",
          status: "payment_review",
          providerPaymentId: payment.id,
          updatedAt: FieldValue.serverTimestamp()
        });
        return { alreadyProcessed: false, status: "refund_required" };
      }
      const remaining = stock - quantity;
      tx.update(listingRef, {
        stock: remaining,
        ...(remaining === 0 ? { status: "sold" } : {}),
        updatedAt: FieldValue.serverTimestamp()
      });
      tx.update(orderRef, {
        paymentStatus: "captured",
        status: "paid",
        providerPaymentId: payment.id,
        paidAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
      return { alreadyProcessed: false, status: "paid" };
    });
  }
  
  const LIVE_ARENA_COIN_PACKAGES = Object.freeze({49:49, 99:100, 479:500, 949:1000, 4599:5000});
  exports.getLiveArenaCoinOfferStatus = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to view Coin offers.");
    const offer = await db.collection("liveArenaCoinOfferStatus").doc(uid).get();
    return { starterOfferAvailable: offer.get("starterOfferUsed") !== true };
  });

  exports.createLiveArenaCoinOrder = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in before buying Coins.");
    await consumeRateLimit("live-arena-coin-order", uid, 8, 60 * 60 * 1000);
    const amountRupees = Number(request.data?.amountRupees);
    const coins = LIVE_ARENA_COIN_PACKAGES[amountRupees];
    if (!coins) throw new HttpsError("invalid-argument", "Choose a valid Coin package.");
    if (amountRupees === 49) {
      const starterOffer = await db.collection("liveArenaCoinOfferStatus").doc(uid).get();
      if (starterOffer.get("starterOfferUsed") === true) {
        throw new HttpsError("failed-precondition", "The ₹49 New Users Only Starter Offer has already been used.");
      }
    }
    const credentials = requireRazorpayTestCredentials();
    const orderRef = db.collection("liveArenaCoinOrders").doc();
    const amountPaise = amountRupees * 100;
    const providerOrder = await razorpayApi("orders", "POST", {
      amount: amountPaise, currency: "INR",
      receipt: "ppa_coin_" + orderRef.id.slice(0, 24),
      notes: { purchaseType: "live_arena_coins", uid, coinOrderId: orderRef.id, coins: String(coins) }
    }, credentials);
    await orderRef.set({
      uid, coins, amountRupees, amountPaise, currency: "INR",
      provider: "razorpay", providerMode: "test", providerOrderId: providerOrder.id,
      paymentStatus: "created", createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    return { coinOrderId: orderRef.id, keyId: credentials.keyId,
      razorpayOrderId: providerOrder.id, amount: amountPaise, currency: "INR",
      coins, amountRupees, mode: "test" };
  });

  exports.verifyLiveArenaCoinPayment = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to verify this Coin purchase.");
    const orderId = request.data?.razorpay_order_id;
    const paymentId = request.data?.razorpay_payment_id;
    const signature = request.data?.razorpay_signature;
    if (typeof orderId !== "string" || typeof paymentId !== "string" || typeof signature !== "string") {
      throw new HttpsError("invalid-argument", "Payment verification data is incomplete.");
    }
    const credentials = requireRazorpayTestCredentials();
    const matches = await db.collection("liveArenaCoinOrders")
      .where("providerOrderId", "==", orderId).limit(1).get();
    if (matches.empty) throw new HttpsError("not-found", "Coin purchase order not found.");
    const orderDoc = matches.docs[0];
    const order = orderDoc.data();
    if (order.uid !== uid) throw new HttpsError("permission-denied", "This purchase belongs to another account.");
    if (order.paymentStatus === "captured") return { verified: true, status: "captured", coins: order.coins };
    if (!verifyPaymentSignature(orderId, paymentId, signature, credentials.keySecret)) {
      throw new HttpsError("permission-denied", "Payment signature verification failed.");
    }
    let payment = await razorpayApi("payments/" + encodeURIComponent(paymentId), "GET", null, credentials);
    if (payment.order_id !== orderId || Number(payment.amount) !== Number(order.amountPaise) || payment.currency !== "INR") {
      throw new HttpsError("failed-precondition", "Payment details do not match this Coin package.");
    }
    if (payment.status === "authorized") {
      payment = await razorpayApi("payments/" + encodeURIComponent(paymentId) + "/capture",
        "POST", { amount: Number(order.amountPaise), currency: "INR" }, credentials);
    }
    if (payment.status !== "captured") {
      await orderDoc.ref.update({ paymentStatus: payment.status || "failed",
        providerPaymentId: paymentId, updatedAt: FieldValue.serverTimestamp() });
      return { verified: false, status: payment.status || "failed", coins: 0 };
    }
    const walletRef = db.collection("liveArenaWallets").doc(uid);
    const ledgerRef = db.collection("liveArenaWalletLedger").doc("coin_purchase_" + orderDoc.id);
    const result = await db.runTransaction(async (tx) => {
      const freshOrder = await tx.get(orderDoc.ref);
      const ledger = await tx.get(ledgerRef);
      if (freshOrder.get("paymentStatus") === "captured" || ledger.exists) {
        return { alreadyCredited: true, coins: Number(freshOrder.get("coins") || order.coins) };
      }
      const wallet = await tx.get(walletRef);
      const starterOfferRef = db.collection("liveArenaCoinOfferStatus").doc(uid);
      const starterOffer = order.amountRupees === 49 ? await tx.get(starterOfferRef) : null;
      if (order.amountRupees === 49 && starterOffer?.get("starterOfferUsed") === true) {
        tx.update(orderDoc.ref, { paymentStatus: "captured_refund_required",
          providerPaymentId: payment.id, paidAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp() });
        return { alreadyCredited: false, refundRequired: true, coins: 0 };
      }
      const previous = Number(wallet.get("coinBalance") || 0);
      const next = previous + Number(order.coins);
      if (!Number.isSafeInteger(next)) throw new HttpsError("failed-precondition", "Coin wallet balance limit reached.");
      tx.set(walletRef, { uid, coinBalance: next, diamondBalance: Number(wallet.get("diamondBalance") || 0),
        updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(ledgerRef, { uid, type: "coin_purchase", currency: "coins",
        delta: Number(order.coins), balanceAfter: next, amountRupees: order.amountRupees,
        provider: "razorpay", providerPaymentId: payment.id, createdAt: FieldValue.serverTimestamp() });
      tx.update(orderDoc.ref, { paymentStatus: "captured", providerPaymentId: payment.id,
        paidAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      if (order.amountRupees === 49) {
        tx.set(starterOfferRef, { uid, starterOfferUsed: true, usedAt: FieldValue.serverTimestamp(),
          coinOrderId: orderDoc.id }, { merge: true });
      }
      return { alreadyCredited: false, coins: Number(order.coins), balance: next };
    });
    return { verified: true, status: "captured", ...result };
  });

  exports.createMarketplacePaymentOrder = onCall({
    region: REGION,
    enforceAppCheck: true,
    maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Please sign in before checkout.");
    await consumeRateLimit("marketplace-create-payment", uid, 8, 60 * 60 * 1000);
    const listingId = request.data?.listingId;
    const fulfillmentMethod = request.data?.fulfillmentMethod;
    if (typeof listingId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(listingId) ||
        !MARKETPLACE_FULFILMENT.includes(fulfillmentMethod)) {
      throw new HttpsError("invalid-argument", "Invalid listing or fulfilment selection.");
    }
    const credentials = requireRazorpayTestCredentials();
    const listingSnap = await db.collection("listings").doc(listingId).get();
    if (!listingSnap.exists) throw new HttpsError("not-found", "This listing is no longer available.");
    const listing = listingSnap.data();
    if (listing.status !== "active" || Number(listing.stock || 0) < 1) {
      throw new HttpsError("failed-precondition", "This listing is currently unavailable.");
    }
    if (listing.sellerId === uid) throw new HttpsError("failed-precondition", "You cannot buy your own listing.");
    if (!Array.isArray(listing.fulfillmentOptions) || !listing.fulfillmentOptions.includes(fulfillmentMethod)) {
      throw new HttpsError("failed-precondition", "The seller does not offer this delivery or pickup method.");
    }
    const amountPaise = toAmountPaise(listing.price);
    if (!amountPaise || amountPaise > 50000000) {
      throw new HttpsError("failed-precondition", "This listing has an invalid or unsupported price.");
    }
  
    const orderRef = db.collection("marketplaceOrders").doc();
    const providerOrder = await razorpayApi("orders", "POST", {
      amount: amountPaise,
      currency: "INR",
      receipt: "ppa_" + orderRef.id.slice(0, 28),
      notes: { marketplaceOrderId: orderRef.id, listingId }
    }, credentials);
  
    await orderRef.set({
      buyerId: uid,
      sellerId: listing.sellerId,
      listingId,
      listingTitle: String(listing.title || "Marketplace item").slice(0, 120),
      quantity: 1,
      unitPricePaise: amountPaise,
      totalAmountPaise: amountPaise,
      currency: "INR",
      fulfillmentMethod,
      provider: "razorpay",
      providerMode: "test",
      providerOrderId: providerOrder.id,
      paymentStatus: "created",
      status: "awaiting_payment",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
  
    return {
      marketplaceOrderId: orderRef.id,
      keyId: credentials.keyId,
      razorpayOrderId: providerOrder.id,
      amount: amountPaise,
      currency: "INR",
      mode: "test"
    };
  });
  
  exports.verifyMarketplacePayment = onCall({
    region: REGION,
    enforceAppCheck: true,
    maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Please sign in to verify this payment.");
    const razorpayOrderId = request.data?.razorpay_order_id;
    const paymentId = request.data?.razorpay_payment_id;
    const signature = request.data?.razorpay_signature;
    if (typeof razorpayOrderId !== "string" || typeof paymentId !== "string" || typeof signature !== "string") {
      throw new HttpsError("invalid-argument", "Payment verification data is incomplete.");
    }
    const credentials = requireRazorpayTestCredentials();
    const query = await db.collection("marketplaceOrders")
      .where("providerOrderId", "==", razorpayOrderId)
      .limit(1).get();
    if (query.empty) throw new HttpsError("not-found", "Marketplace order not found.");
    const orderDoc = query.docs[0];
    const order = orderDoc.data();
    if (order.buyerId !== uid) throw new HttpsError("permission-denied", "This payment does not belong to your account.");
    if (!verifyPaymentSignature(order.providerOrderId, paymentId, signature, credentials.keySecret)) {
      throw new HttpsError("permission-denied", "Payment signature verification failed.");
    }
    let payment = await razorpayApi("payments/" + encodeURIComponent(paymentId), "GET", null, credentials);
    if (payment.order_id !== order.providerOrderId ||
        Number(payment.amount) !== Number(order.totalAmountPaise) ||
        payment.currency !== "INR") {
      throw new HttpsError("failed-precondition", "Payment details do not match this Marketplace order.");
    }
    if (payment.status === "authorized") {
      // Capture only after the callback signature and provider order/amount have
      // been verified on the server. If auto-capture is enabled, this branch is skipped.
      try {
        payment = await razorpayApi("payments/" + encodeURIComponent(paymentId) + "/capture",
          "POST", { amount: Number(order.totalAmountPaise), currency: "INR" }, credentials);
      } catch (error) {
        console.warn("Marketplace payment is authorized but capture is pending", { orderId: orderDoc.id });
        await orderDoc.ref.update({
          paymentStatus: "authorized",
          providerPaymentId: paymentId,
          updatedAt: FieldValue.serverTimestamp()
        });
        return { verified: false, status: "authorized" };
      }
    }
    if (payment.status !== "captured") {
      await orderDoc.ref.update({
        paymentStatus: payment.status === "authorized" ? "authorized" : "failed",
        providerPaymentId: payment.id || paymentId,
        updatedAt: FieldValue.serverTimestamp()
      });
      return { verified: false, status: payment.status };
    }
    const result = await finalizeCapturedMarketplaceOrder(orderDoc.id, {
      id: payment.id,
      listingId: order.listingId
    });
    return { verified: result.status === "paid", status: result.status };
  });
  
  exports.razorpayMarketplaceWebhook = onRequest({
    region: REGION,
    maxInstances: 10,
    secrets: [RAZORPAY_WEBHOOK_SECRET]
  }, async (req, res) => {
    if (req.method !== "POST") return res.status(405).send("Method not allowed");
    const signature = req.get("X-Razorpay-Signature") || "";
    const webhookSecret = RAZORPAY_WEBHOOK_SECRET.value();
    if (!webhookSecret || !verifyWebhookSignature(req.rawBody, signature, webhookSecret)) {
      return res.status(401).send("Invalid webhook signature");
    }
    const eventId = req.get("X-Razorpay-Event-Id") ||
      createHash("sha256").update(req.rawBody).digest("hex");
    const eventRef = db.collection("marketplacePaymentEvents").doc(eventId.replace(/[^A-Za-z0-9_-]/g, "_").slice(0, 140));
    const event = req.body?.event;
    const entity = req.body?.payload?.payment?.entity;
    try {
      if (!["payment.captured", "payment.failed"].includes(event) || !entity?.order_id) {
        await eventRef.create({ event, ignored: true, receivedAt: FieldValue.serverTimestamp() }).catch(() => {});
        return res.status(200).send("Ignored");
      }
      const matches = await db.collection("marketplaceOrders")
        .where("providerOrderId", "==", entity.order_id).limit(1).get();
      if (matches.empty) {
        await eventRef.create({ event, unmatched: true, receivedAt: FieldValue.serverTimestamp() }).catch(() => {});
        return res.status(200).send("Order not found");
      }
      const orderDoc = matches.docs[0];
      if (event === "payment.failed") {
        await db.runTransaction(async (tx) => {
          const seen = await tx.get(eventRef);
          if (seen.exists) return;
          const freshOrder = await tx.get(orderDoc.ref);
          tx.create(eventRef, { event, orderId: orderDoc.id, receivedAt: FieldValue.serverTimestamp() });
          if (freshOrder.exists && freshOrder.get("paymentStatus") !== "captured") {
            tx.update(orderDoc.ref, {
              paymentStatus: "failed",
              providerPaymentId: entity.id,
              updatedAt: FieldValue.serverTimestamp()
            });
          }
        });
        return res.status(200).send("Recorded");
      }
      const expectedAmount = Number(orderDoc.get("totalAmountPaise"));
      if (Number(entity.amount) !== expectedAmount || entity.currency !== "INR") {
        await eventRef.create({ event, orderId: orderDoc.id, amountMismatch: true,
          receivedAt: FieldValue.serverTimestamp() }).catch(() => {});
        return res.status(200).send("Amount mismatch flagged");
      }
      const result = await db.runTransaction(async (tx) => {
        const seen = await tx.get(eventRef);
        if (seen.exists) return { duplicate: true };
        const orderSnap = await tx.get(orderDoc.ref);
        const listingRef = db.collection("listings").doc(orderDoc.get("listingId"));
        const listingSnap = await tx.get(listingRef);
        tx.create(eventRef, { event, orderId: orderDoc.id, receivedAt: FieldValue.serverTimestamp() });
        if (!orderSnap.exists || orderSnap.get("paymentStatus") === "captured") return { duplicate: true };
        if (!listingSnap.exists || Number(listingSnap.get("stock") || 0) < Number(orderSnap.get("quantity") || 1)) {
          tx.update(orderDoc.ref, { paymentStatus: "refund_required", status: "payment_review",
            providerPaymentId: entity.id, updatedAt: FieldValue.serverTimestamp() });
          return { refundRequired: true };
        }
        const remaining = Number(listingSnap.get("stock") || 0) - Number(orderSnap.get("quantity") || 1);
        tx.update(listingRef, { stock: remaining, ...(remaining === 0 ? { status: "sold" } : {}),
          updatedAt: FieldValue.serverTimestamp() });
        tx.update(orderDoc.ref, { paymentStatus: "captured", status: "paid",
          providerPaymentId: entity.id, paidAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp() });
        return { paid: true };
      });
      return res.status(200).send(result.refundRequired ? "Refund review required" : "Recorded");
    } catch (error) {
      console.error("Marketplace Razorpay webhook failed", error);
      return res.status(500).send("Webhook processing failed");
    }
  });
}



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