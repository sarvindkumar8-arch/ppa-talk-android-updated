const { onCall: firebaseOnCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue, FieldPath } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");
const { createHash, randomBytes } = require("node:crypto");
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
const { calculateAgeFromDateOfBirth } = require("./admin-payout-workflows");
const { canChangeAdminRole, canSuspendAdmin, canReactivateAdmin, canManageAdminTarget, canClaimInvitationActivation, getAdminInvitationStatus, canActivateInvitation, canViewCreatorKyc, canManageCreatorPayouts, canViewAdminPayments, shouldRevokeAdminSessions, ownsInvitationActivation, hasActiveAdminDirectoryAccess, canRecoverInvitationRollback } = require("./admin-access-policy");
const { validateAdminAnnouncement, isAnnouncementAdmin } = require("./admin-notifications");
const { validateCampaign, canManageCampaigns, canViewCampaigns, validateCampaignStatus } = require("./admin-ads");
const { canViewAnalytics, analyticsScopes } = require("./admin-analytics");
const { registerCreatorPayoutSubmissions } = require("./creator-payout-submissions");
const {
  canManageFinancialAdjustments,
  validateFinancialAdjustment,
  calculateAdjustedBalance,
  canReviewFinancialAdjustment
} = require("./admin-financial-adjustments");

initializeApp();
const db = getFirestore();
const REGION = "asia-south1";
const MIN_PASSWORD_LENGTH = 8;
const MAX_FAILED_ATTEMPTS = 5;
const LOCK_MINUTES = 15;

// Central live authorization check for every callable carrying admin claims.
// Firebase ID tokens can outlive refresh-token revocation; the directory is
// therefore checked on each request and must agree with the token role.
function onCall(options, handler) {
  return firebaseOnCall(options, async (request) => {
    const claims = request.auth?.token || {};
    if (claims.admin === true) {
      const uid = request.auth?.uid;
      const snapshot = uid
        ? await db.collection("adminDirectory").doc(uid).get()
        : null;
      const record = snapshot?.exists ? snapshot.data() : null;
      if (!hasActiveAdminDirectoryAccess(claims, record)) {
        throw new HttpsError("permission-denied", "Administrator access is no longer active. Sign in again or contact a Super Admin.");
      }
    }
    return handler(request);
  });
}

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

// Authorize and mint a short-lived URL for media attached to a Firestore post or story.
// This endpoint intentionally accepts a Firestore document ID and verifies the stored
// object path; clients cannot request arbitrary objects from another user's folder.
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
  // Normalize Firebase Storage references without decoding literal path separators.
  let objectPath = rawObjectPath.replace(/^\/+/, "");
  const gsMatch = /^gs:\/\/[^/]+\/(.+)$/.exec(objectPath);
  if (gsMatch) objectPath = gsMatch[1];
  const urlMatch = /^https?:\/\/[^/]+\/v0\/b\/[^/]+\/o\/([^?]+)/.exec(objectPath);
  if (urlMatch) {
    try { objectPath = decodeURIComponent(urlMatch[1]); } catch (_) { objectPath = urlMatch[1]; }
  }
  if (objectPath.startsWith("o/")) objectPath = objectPath.substring(2);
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
  const storedReference = typeof record.storagePath === "string" ? record.storagePath.trim() :
    (typeof record.mediaUrl === "string" ? record.mediaUrl.trim() :
      (typeof record.imageUrl === "string" ? record.imageUrl.trim() : ""));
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
  return { url: signedUrl, expiresInSeconds: 300 };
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


// Admin dashboard summary: every request is authorized from server-verified
// Firebase custom claims. Client-side navigation is never treated as security.
exports.adminGetDashboardSummary = onCall({ region: REGION, maxInstances: 10 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  const allowedRoles = ["super_admin", "finance", "kyc", "moderation"];
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !allowedRoles.includes(role)) {
    throw new HttpsError("permission-denied", "You are not authorized to access the PPA CONNECT admin dashboard.");
  }

  await consumeRateLimit("admin-dashboard-summary", uid, 60, 60 * 60 * 1000);

  const canSeeCommunity = role === "super_admin" || role === "moderation";
  const summary = {
    role,
    totalUsers: null,
    liveRooms: null,
    openReports: null,
    pendingKyc: null,
    pendingWithdrawals: null,
    generatedAt: Date.now()
  };

  if (canSeeCommunity) {
    const [usersCount, liveRoomsCount, userReportsCount, liveReportsCount] = await Promise.all([
      db.collection("users").count().get(),
      db.collection("liveArenaRooms").where("status", "==", "live").count().get(),
      db.collection("userReports").where("status", "==", "open").count().get(),
      db.collection("liveArenaReports").where("status", "==", "open").count().get()
    ]);
    summary.totalUsers = usersCount.data().count;
    summary.liveRooms = liveRoomsCount.data().count;
    summary.openReports = userReportsCount.data().count + liveReportsCount.data().count;
  }

  const canSeeKyc = role === "super_admin" || role === "kyc";
  const canSeeWithdrawals = role === "super_admin" || role === "finance";
  const [kycCount, withdrawalCount] = await Promise.all([
    canSeeKyc ? db.collection("creatorKycCases").where("status", "==", "pending").count().get() : Promise.resolve(null),
    canSeeWithdrawals ? db.collection("creatorWithdrawalRequests").where("status", "==", "pending").count().get() : Promise.resolve(null)
  ]);
  if (kycCount) summary.pendingKyc = kycCount.data().count;
  if (withdrawalCount) summary.pendingWithdrawals = withdrawalCount.data().count;

  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "dashboard.summary.read",
    target: "platform",
    reason: "Admin overview loaded",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });

  return summary;
});


// Super Admin access management for existing Firebase Auth accounts.
// Account creation/invitation is intentionally separate until a verified email
// delivery workflow is configured; this callable never accepts passwords.
exports.adminUpdateAdminAccess = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actorUid = request.auth?.uid;
  const actorClaims = request.auth?.token || {};
  if (!actorUid) throw new HttpsError("unauthenticated", "Sign in as a Super Admin.");
  if (actorClaims.admin !== true || actorClaims.adminRole !== "super_admin") {
    throw new HttpsError("permission-denied", "Only a Super Admin can manage administrator access.");
  }

  await consumeRateLimit("admin-access-management", actorUid, 30, 60 * 60 * 1000);
  const data = request.data || {};
  const targetUid = data.targetUid;
  const operation = data.operation;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  const role = data.role;
  const validRoles = ["super_admin", "finance", "kyc", "moderation"];
  if (typeof targetUid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(targetUid) ||
      !["set_role", "suspend", "reactivate"].includes(operation) ||
      reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid target, action and reason (10–500 characters).");
  }
  if (!canManageAdminTarget(actorUid, targetUid)) {
    throw new HttpsError("failed-precondition", "You cannot change or suspend your own administrator access.");
  }
  if (operation === "set_role" && !validRoles.includes(role)) {
    throw new HttpsError("invalid-argument", "Choose a valid administrator role.");
  }

  let target;
  try {
    target = await getAuth().getUser(targetUid);
  } catch (error) {
    if (error?.code === "auth/user-not-found") {
      throw new HttpsError("not-found", "The target Firebase account does not exist.");
    }
    throw error;
  }
  const directoryRef = db.collection("adminDirectory").doc(targetUid);
  const directorySnap = await directoryRef.get();
  const directory = directorySnap.exists ? directorySnap.data() : {};
  let nextClaims = { ...(target.customClaims || {}) };
  let nextDisabled = target.disabled;
  let nextRole = directory.role || target.customClaims?.adminRole || null;
  let nextStatus = "active";

  if (operation === "set_role") {
    if (!canChangeAdminRole(target.customClaims || {}, role)) {
      throw new HttpsError("failed-precondition", "An active Super Admin cannot be demoted through ordinary access management. Use the trusted recovery procedure.");
    }
    if (target.disabled) {
      throw new HttpsError("failed-precondition", "Reactivate this account before changing its role.");
    }
    nextRole = role;
    nextClaims = { ...nextClaims, admin: true, adminRole: role };
  } else if (operation === "suspend") {
    if (!canSuspendAdmin(target.customClaims || {})) {
      throw new HttpsError("failed-precondition", "The target account is not an active administrator.");
    }
    if (target.customClaims.adminRole === "super_admin") {
      throw new HttpsError("failed-precondition", "Super Admin accounts require a separate recovery procedure and cannot be suspended here.");
    }
    nextRole = target.customClaims.adminRole;
    nextClaims = { ...nextClaims, admin: false, adminRole: "suspended" };
    nextDisabled = true;
    nextStatus = "suspended";
  } else {
    if (!canReactivateAdmin(directory)) {
      throw new HttpsError("failed-precondition", "No suspended administrator record with a recoverable role was found.");
    }
    nextRole = directory.role;
    nextClaims = { ...nextClaims, admin: true, adminRole: nextRole };
    nextDisabled = false;
  }

  await getAuth().setCustomUserClaims(targetUid, nextClaims);
  await getAuth().updateUser(targetUid, { disabled: nextDisabled });
  if (shouldRevokeAdminSessions(operation)) {
    // Force a fresh sign-in/token refresh after an administrator permission change.
    await getAuth().revokeRefreshTokens(targetUid);
  }
  await directoryRef.set({
    uid: targetUid,
    email: target.email || null,
    role: nextRole,
    status: nextStatus,
    updatedAt: FieldValue.serverTimestamp(),
    updatedBy: actorUid,
    ...(directorySnap.exists ? {} : { createdAt: FieldValue.serverTimestamp() })
  }, { merge: true });

  await db.collection("adminAuditLogs").add({
    actorUid,
    actorEmail: typeof actorClaims.email === "string" ? actorClaims.email.slice(0, 254) : null,
    actorRole: "super_admin",
    action: "admin.access." + operation,
    target: targetUid,
    targetEmail: target.email || null,
    targetRole: nextRole,
    reason,
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });

  return { success: true, targetUid, role: nextRole, status: nextStatus };
});


// Provision invited administrator accounts without sending credentials or granting
// access before the recipient proves control of the invited email address.
exports.adminCreateAdminInvitation = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actorUid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!actorUid) throw new HttpsError("unauthenticated", "Sign in as a Super Admin.");
  if (claims.admin !== true || claims.adminRole !== "super_admin") {
    throw new HttpsError("permission-denied", "Only a Super Admin can invite administrators.");
  }
  await consumeRateLimit("admin-create-invitation", actorUid, 10, 60 * 60 * 1000);
  const data = request.data || {};
  const email = typeof data.email === "string" ? data.email.trim().toLowerCase() : "";
  const role = data.role;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  const roles = ["super_admin", "finance", "kyc", "moderation"];
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 254 ||
      !roles.includes(role) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Enter a valid email, administrator role and reason (10–500 characters).");
  }
  let createdUser;
  try {
    createdUser = await getAuth().createUser({
      email,
      emailVerified: false,
      disabled: false,
      password: randomBytes(32).toString("base64url")
    });
    await db.collection("adminDirectory").doc(createdUser.uid).set({
      uid: createdUser.uid, email, role, status: "pending_setup",
      expiresAt: new Date(Date.now() + 7 * 24 * 60 * 60 * 1000),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(), updatedBy: actorUid
    });
    await db.collection("adminAuditLogs").add({
      actorUid,
      actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
      actorRole: "super_admin", action: "admin.invitation.create",
      target: createdUser.uid, targetEmail: email, targetRole: role, reason,
      outcome: "success", createdAt: FieldValue.serverTimestamp()
    });
    // The dashboard sends the password setup email through Firebase Authentication.
    return { success: true, uid: createdUser.uid, email, role };
  } catch (error) {
    if (createdUser?.uid) {
      await getAuth().deleteUser(createdUser.uid).catch(() => {});
      await db.collection("adminDirectory").doc(createdUser.uid).delete().catch(() => {});
    }
    if (error instanceof HttpsError) throw error;
    if (error?.code === "auth/email-already-exists") {
      throw new HttpsError("already-exists", "An account with this email already exists. Use existing-account role assignment instead.");
    }
    throw new HttpsError("internal", "The administrator invitation could not be created.");
  }
});

// A pending invitee can activate only their own account after Firebase confirms
// the email address. The Super Admin's invitation is the only source of role.
exports.adminActivateInvitedAccess = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with the invited email account.");
  await consumeRateLimit("admin-activate-invitation", uid, 5, 60 * 60 * 1000);
  const directoryRef = db.collection("adminDirectory").doc(uid);
  const user = await getAuth().getUser(uid);
  const activationId = randomBytes(24).toString("hex");
  const nowMs = Date.now();
  const leaseUntilMs = nowMs + 2 * 60 * 1000;

  // Claim activation atomically so parallel requests cannot both activate
  // the same invitation. An expired lease can be safely recovered on retry.
  const role = await db.runTransaction(async (tx) => {
    const snap = await tx.get(directoryRef);
    const data = snap.exists ? snap.data() : {};
    const statusAvailable = canClaimInvitationActivation(data.status, data.activationLeaseUntilMs, nowMs);
    const invitationValid = canActivateInvitation({
      tokenEmailVerified: claims.email_verified === true,
      tokenEmail: claims.email,
      userEmailVerified: user.emailVerified === true,
      userDisabled: user.disabled === true,
      invitationStatus: statusAvailable ? "pending_setup" : data.status,
      invitationExpiresAtMs: data.expiresAt?.toMillis?.(),
      invitationEmail: data.email,
      invitationRole: data.role,
      nowMs
    });
    if (!invitationValid) {
      throw new HttpsError("permission-denied", "A verified, enabled account with a matching pending administrator invitation is required.");
    }
    tx.update(directoryRef, {
      status: "activating",
      activationId,
      activationLeaseUntilMs: leaseUntilMs,
      updatedAt: FieldValue.serverTimestamp()
    });
    return data.role;
  });

  try {
    await getAuth().setCustomUserClaims(uid, { ...(user.customClaims || {}), admin: true, adminRole: role });
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(directoryRef);
      if (!snap.exists || snap.get("status") !== "activating" || snap.get("activationId") !== activationId) {
        throw new HttpsError("aborted", "Administrator activation changed. Please sign in and retry.");
      }
      tx.update(directoryRef, {
        status: "active",
        activationId: FieldValue.delete(),
        activationLeaseUntilMs: FieldValue.delete(),
        activatedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    });
  } catch (error) {
    // Move our own failed activation into a fail-closed rollback state before
    // restoring claims. Other activation attempts cannot take over this record.
    let rollbackOwned = false;
    try {
      rollbackOwned = await db.runTransaction(async (tx) => {
        const snap = await tx.get(directoryRef);
        if (!snap.exists || !ownsInvitationActivation(snap.data(), activationId)) return false;
        tx.update(directoryRef, {
          status: "rollback_pending",
          rollbackCustomClaims: user.customClaims || {},
          updatedAt: FieldValue.serverTimestamp()
        });
        return true;
      });
    } catch (rollbackClaimError) {
      console.error("Could not claim administrator invitation rollback", {
        uid, code: rollbackClaimError?.code || "unknown"
      });
    }

    if (rollbackOwned) {
      try {
        // Restore every pre-existing custom claim, not just the admin fields.
        await getAuth().setCustomUserClaims(uid, user.customClaims || {});
        await getAuth().revokeRefreshTokens(uid);
        await db.runTransaction(async (tx) => {
          const snap = await tx.get(directoryRef);
          if (!snap.exists || !ownsInvitationActivation(snap.data(), activationId, "rollback_pending")) return;
          tx.update(directoryRef, {
            status: "pending_setup",
            activationId: FieldValue.delete(),
            activationLeaseUntilMs: FieldValue.delete(),
            updatedAt: FieldValue.serverTimestamp()
          });
        });
      } catch (rollbackError) {
        // Leave rollback_pending in place. This deliberately blocks another
        // activation until the claims rollback can be recovered safely.
        console.error("Administrator invitation claims rollback failed", {
          uid, code: rollbackError?.code || "unknown"
        });
      }
    }
    throw error;
  }

  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: claims.email.slice(0, 254),
    actorRole: role,
    action: "admin.invitation.accept",
    target: uid,
    targetEmail: claims.email.slice(0, 254),
    targetRole: role,
    reason: "Invitee verified email and activated invited administrator access",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, role };
});


// Super Admin recovery for invitations whose activation rollback could not
// complete. The previous claims snapshot is private in adminDirectory and is
// written atomically with rollback_pending before any restore attempt.
exports.adminRecoverInvitationRollback = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actorUid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!actorUid) throw new HttpsError("unauthenticated", "Sign in as a Super Admin.");
  if (claims.admin !== true || claims.adminRole !== "super_admin") {
    throw new HttpsError("permission-denied", "Only a Super Admin can recover invitation rollback.");
  }
  const targetUid = request.data?.targetUid;
  if (typeof targetUid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(targetUid)) {
    throw new HttpsError("invalid-argument", "Provide a valid invited administrator UID.");
  }
  if (targetUid === actorUid) {
    throw new HttpsError("failed-precondition", "You cannot recover your own invitation rollback.");
  }
  await consumeRateLimit("admin-invitation-rollback-recovery", actorUid, 10, 60 * 60 * 1000);
  const directoryRef = db.collection("adminDirectory").doc(targetUid);
  const snapshot = await directoryRef.get();
  const record = snapshot.exists ? snapshot.data() : null;
  if (!canRecoverInvitationRollback(record)) {
    throw new HttpsError("failed-precondition", "This invitation does not have a recoverable rollback.");
  }
  const activationId = record.activationId;
  const previousClaims = record.rollbackCustomClaims || {};
  try {
    await getAuth().setCustomUserClaims(targetUid, previousClaims);
    await getAuth().revokeRefreshTokens(targetUid);
    await db.runTransaction(async (tx) => {
      const current = await tx.get(directoryRef);
      if (!current.exists || !ownsInvitationActivation(current.data(), activationId, "rollback_pending")) {
        throw new HttpsError("aborted", "Invitation rollback state changed. Refresh and retry.");
      }
      tx.update(directoryRef, {
        status: "pending_setup",
        activationId: FieldValue.delete(),
        activationLeaseUntilMs: FieldValue.delete(),
        rollbackCustomClaims: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp()
      });
    });
  } catch (error) {
    console.error("Administrator invitation rollback recovery failed", {
      actorUid, targetUid, code: error?.code || "unknown"
    });
    throw new HttpsError("unavailable", "Rollback recovery could not be completed. The invitation remains blocked; retry later.");
  }
  await db.collection("adminAuditLogs").add({
    actorUid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: "super_admin",
    action: "admin.invitation.rollback_recover",
    target: targetUid,
    targetEmail: typeof record.email === "string" ? record.email.slice(0, 254) : null,
    targetRole: record.role || null,
    reason: "Recovered a failed administrator invitation activation rollback",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, status: "pending_setup" };
});


// User directory and account enforcement for Super Admin and Moderation.
// The browser never reads private user documents or changes Firebase Auth directly.
exports.adminListPlatformUsers = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can view platform users.");
  }
  await consumeRateLimit("admin-platform-users-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("users").orderBy("createdAt", "desc").limit(100).get();
  const users = await Promise.all(snap.docs.map(async (doc) => {
    const userUid = doc.id;
    const profileSnap = await db.collection("publicProfiles").doc(userUid).get();
    const profile = profileSnap.exists ? profileSnap.data() : {};
    let authUser = null;
    try { authUser = await getAuth().getUser(userUid); } catch (error) {
      if (error?.code !== "auth/user-not-found") throw error;
    }
    const account = doc.data();
    return {
      uid: userUid,
      displayName: typeof profile.displayName === "string" ? profile.displayName : (authUser?.displayName || "PPA CONNECT user"),
      username: typeof profile.username === "string" ? profile.username : "",
      photoUrl: typeof profile.photoUrl === "string" ? profile.photoUrl : null,
      profileVisibility: profile.profileVisibility === "private" ? "private" : "public",
      status: account.accountStatus === "suspended" ? "suspended" : (!authUser ? "auth_missing" : (authUser.disabled ? "disabled" : "active")),
      createdAt: account.createdAt?.toMillis?.() || null,
      ...(role === "super_admin" ? {
        email: authUser?.email || null,
        phoneNumber: authUser?.phoneNumber || null
      } : {})
    };
  }));
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "users.directory.read", target: "users",
    reason: "Administrator viewed platform user directory", outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { users };
});

exports.adminSetPlatformUserStatus = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actorUid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!actorUid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can manage platform user access.");
  }
  await consumeRateLimit("admin-platform-user-status", actorUid, 20, 60 * 60 * 1000);
  const data = request.data || {};
  const targetUid = data.targetUid;
  const operation = data.operation;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  if (typeof targetUid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(targetUid) ||
      !["suspend", "reactivate"].includes(operation) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid user, action and reason (10–500 characters).");
  }
  if (targetUid === actorUid) throw new HttpsError("failed-precondition", "You cannot suspend your own account.");
  const userRef = db.collection("users").doc(targetUid);
  const userSnap = await userRef.get();
  if (!userSnap.exists) throw new HttpsError("not-found", "Platform user was not found.");
  let target;
  try { target = await getAuth().getUser(targetUid); } catch (error) {
    if (error?.code === "auth/user-not-found") throw new HttpsError("not-found", "The user's authentication account was not found.");
    throw error;
  }
  if (target.customClaims?.admin === true) {
    throw new HttpsError("failed-precondition", "Administrator accounts must be managed in Admin Management.");
  }
  const currentStatus = userSnap.get("accountStatus") || "active";
  if (operation === "suspend") {
    if (target.disabled || currentStatus === "suspended") throw new HttpsError("failed-precondition", "This account is already suspended or disabled.");
    await getAuth().updateUser(targetUid, { disabled: true });
    await getAuth().revokeRefreshTokens(targetUid);
    await userRef.set({
      accountStatus: "suspended",
      accountStatusUpdatedAt: FieldValue.serverTimestamp(),
      accountStatusUpdatedBy: actorUid
    }, { merge: true });
  } else {
    if (currentStatus !== "suspended") throw new HttpsError("failed-precondition", "Only accounts suspended from this dashboard can be reactivated.");
    await getAuth().updateUser(targetUid, { disabled: false });
    await userRef.set({
      accountStatus: "active",
      accountStatusUpdatedAt: FieldValue.serverTimestamp(),
      accountStatusUpdatedBy: actorUid
    }, { merge: true });
  }
  await db.collection("adminAuditLogs").add({
    actorUid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "users.account." + operation, target: targetUid,
    targetEmail: target.email || null, reason, outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, targetUid, status: operation === "suspend" ? "suspended" : "active" };
});


// Feed post moderation. Hiding changes audience to private using Admin SDK,
// while retaining the original audience so a reviewed post can be restored.
exports.adminListFeedPosts = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can review feed posts.");
  }
  await consumeRateLimit("admin-feed-post-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("posts").orderBy("createdAt", "desc").limit(100).get();
  const posts = await Promise.all(snap.docs.map(async (doc) => {
    const data = doc.data();
    let author = {};
    try {
      const profile = await db.collection("publicProfiles").doc(data.uid || "").get();
      if (profile.exists) author = profile.data();
    } catch (_) {}
    const [likes, comments] = await Promise.all([
      doc.ref.collection("likes").count().get(),
      doc.ref.collection("comments").count().get()
    ]);
    return {
      id: doc.id,
      uid: data.uid || "",
      authorName: data.authorName || author.displayName || "PPA CONNECT user",
      username: author.username || "",
      text: typeof data.text === "string" ? data.text.slice(0, 5000) : "",
      postType: data.postType || "post",
      mediaType: data.mediaType || "",
      audience: data.audience || "public",
      moderationHidden: data.adminModerationHidden === true,
      moderationReason: data.adminModerationReason || "",
      createdAt: data.createdAt?.toMillis?.() || (typeof data.createdAt === "number" ? data.createdAt : null),
      likes: likes.data().count,
      comments: comments.data().count
    };
  }));
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "feed.posts.read", target: "posts",
    reason: "Administrator viewed feed post moderation queue", outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { posts };
});

exports.adminModerateFeedPost = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can moderate feed posts.");
  }
  await consumeRateLimit("admin-feed-post-moderate", uid, 30, 60 * 60 * 1000);
  const data = request.data || {};
  const postId = data.postId;
  const operation = data.operation;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  if (typeof postId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(postId) ||
      !["hide", "restore"].includes(operation) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid post, action and reason (10–500 characters).");
  }
  const ref = db.collection("posts").doc(postId);
  const snap = await ref.get();
  if (!snap.exists) throw new HttpsError("not-found", "The feed post no longer exists.");
  const current = snap.data();
  if (operation === "hide") {
    if (current.adminModerationHidden === true) throw new HttpsError("failed-precondition", "This post is already hidden.");
    const originalAudience = ["public", "friends", "private"].includes(current.audience) ? current.audience : "public";
    await ref.update({
      audience: "private",
      adminModerationHidden: true,
      adminModerationOriginalAudience: originalAudience,
      adminModerationReason: reason,
      adminModerationUpdatedAt: FieldValue.serverTimestamp(),
      adminModerationUpdatedBy: uid
    });
  } else {
    if (current.adminModerationHidden !== true) throw new HttpsError("failed-precondition", "This post is not hidden by moderation.");
    const originalAudience = ["public", "friends", "private"].includes(current.adminModerationOriginalAudience)
      ? current.adminModerationOriginalAudience : "public";
    await ref.update({
      audience: originalAudience,
      adminModerationHidden: FieldValue.delete(),
      adminModerationOriginalAudience: FieldValue.delete(),
      adminModerationReason: FieldValue.delete(),
      adminModerationUpdatedAt: FieldValue.serverTimestamp(),
      adminModerationUpdatedBy: uid
    });
  }
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "feed.post." + operation, target: postId,
    targetUid: current.uid || null, reason, outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, postId, status: operation === "hide" ? "hidden" : "restored" };
});


// Stories moderation: expire a story for viewers while preserving its original expiry.
exports.adminListStories = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can review stories.");
  }
  await consumeRateLimit("admin-stories-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("stories").orderBy("createdAt", "desc").limit(100).get();
  const stories = await Promise.all(snap.docs.map(async (doc) => {
    const data = doc.data();
    let profile = {};
    try {
      const p = await db.collection("publicProfiles").doc(data.uid || "").get();
      if (p.exists) profile = p.data();
    } catch (_) {}
    const expiresAt = data.expiresAt?.toMillis?.() || null;
    return {
      id: doc.id, uid: data.uid || "",
      authorName: data.authorName || profile.displayName || "PPA CONNECT user",
      username: profile.username || "",
      mediaType: data.mediaType || "",
      createdAt: data.createdAt?.toMillis?.() || null,
      expiresAt,
      hidden: data.adminModerationHidden === true,
      expired: expiresAt !== null && expiresAt <= Date.now(),
      reason: data.adminModerationReason || ""
    };
  }));
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "stories.read", target: "stories",
    reason: "Administrator viewed story moderation queue", outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { stories };
});

exports.adminModerateStory = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can moderate stories.");
  }
  await consumeRateLimit("admin-story-moderate", uid, 30, 60 * 60 * 1000);
  const data = request.data || {};
  const storyId = data.storyId;
  const operation = data.operation;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  if (typeof storyId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(storyId) ||
      !["hide", "restore"].includes(operation) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid story, action and reason (10–500 characters).");
  }
  const ref = db.collection("stories").doc(storyId);
  const snap = await ref.get();
  if (!snap.exists) throw new HttpsError("not-found", "The story no longer exists.");
  const current = snap.data();
  if (operation === "hide") {
    if (current.adminModerationHidden === true) throw new HttpsError("failed-precondition", "This story is already hidden.");
    if (!current.expiresAt || typeof current.expiresAt.toMillis !== "function") {
      throw new HttpsError("failed-precondition", "Story expiry data is missing; it cannot be safely hidden.");
    }
    await ref.update({
      adminModerationHidden: true,
      adminModerationOriginalExpiresAt: current.expiresAt,
      expiresAt: Timestamp.fromMillis(1),
      adminModerationReason: reason,
      adminModerationUpdatedAt: FieldValue.serverTimestamp(),
      adminModerationUpdatedBy: uid
    });
  } else {
    if (current.adminModerationHidden !== true || !current.adminModerationOriginalExpiresAt) {
      throw new HttpsError("failed-precondition", "This story has no restorable moderation record.");
    }
    await ref.update({
      expiresAt: current.adminModerationOriginalExpiresAt,
      adminModerationHidden: FieldValue.delete(),
      adminModerationOriginalExpiresAt: FieldValue.delete(),
      adminModerationReason: FieldValue.delete(),
      adminModerationUpdatedAt: FieldValue.serverTimestamp(),
      adminModerationUpdatedBy: uid
    });
  }
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role, action: "stories." + operation, target: storyId,
    targetUid: current.uid || null, reason, outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, storyId, status: operation === "hide" ? "hidden" : "restored" };
});


// Read-only audit history is restricted to Super Admin. The browser never
// reads the audit collection directly.
exports.adminListAuditLogs = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in as a Super Admin.");
  if (claims.admin !== true || claims.adminRole !== "super_admin") {
    throw new HttpsError("permission-denied", "Only a Super Admin can view administrator audit history.");
  }
  await consumeRateLimit("admin-audit-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("adminAuditLogs")
    .orderBy("createdAt", "desc")
    .limit(50)
    .get();
  const entries = snap.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      actorUid: data.actorUid || "",
      actorEmail: data.actorEmail || null,
      actorRole: data.actorRole || "",
      action: data.action || "",
      target: data.target || "",
      targetEmail: data.targetEmail || null,
      targetRole: data.targetRole || null,
      reason: data.reason || "",
      outcome: data.outcome || "",
      createdAt: data.createdAt?.toMillis?.() || null
    };
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: "super_admin",
    action: "admin.audit.read",
    target: "adminAuditLogs",
    reason: "Super Admin viewed audit history",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { entries };
});


// List only the administrator directory managed through Super Admin controls.
// This endpoint never exposes ordinary Firebase users.
exports.adminListAdministrators = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in as a Super Admin.");
  if (claims.admin !== true || claims.adminRole !== "super_admin") {
    throw new HttpsError("permission-denied", "Only a Super Admin can view administrator accounts.");
  }
  await consumeRateLimit("admin-list-administrators", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("adminDirectory").orderBy("updatedAt", "desc").limit(100).get();
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: "super_admin",
    action: "admin.directory.read",
    target: "adminDirectory",
    reason: "Viewed the managed administrator directory",
    outcome: "success",
    recordCount: snap.size,
    createdAt: FieldValue.serverTimestamp()
  });
  return {
    administrators: snap.docs.map((doc) => {
      const data = doc.data();
      return {
        uid: doc.id,
        email: data.email || null,
        role: data.role || null,
        status: getAdminInvitationStatus({
          status: data.status,
          invitationExpiresAtMs: data.expiresAt?.toMillis?.()
        }),
        updatedAt: data.updatedAt?.toMillis?.() || null
      };
    })
  };
});


function requireKycAdmin(request) {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canViewCreatorKyc(claims)) {
    throw new HttpsError("permission-denied", "Only KYC or Super Admin can access identity documents and KYC cases.");
  }
  return { uid, claims, role: claims.adminRole };
}

function requirePayoutAdmin(request) {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canManageCreatorPayouts(claims)) {
    throw new HttpsError("permission-denied", "Only Finance or Super Admin can access creator withdrawals.");
  }
  return { uid, claims, role: claims.adminRole };
}

function timestampMillis(value) {
  return value && typeof value.toMillis === "function" ? value.toMillis() : null;
}

exports.adminListCreatorKycCases = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-list", actor.uid, 60, 60 * 60 * 1000);
  const snap = await db.collection("creatorKycCases").orderBy("submittedAt", "desc").limit(100).get();
  await db.collection("adminAuditLogs").add({
    actorUid: actor.uid,
    actorEmail: typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null,
    actorRole: actor.role,
    action: "kyc.cases.read",
    target: "creatorKycCases",
    reason: "Administrator viewed the creator identity review queue",
    outcome: "success",
    recordCount: snap.size,
    createdAt: FieldValue.serverTimestamp()
  });
  return {
    cases: snap.docs.map((doc) => {
      const data = doc.data();
      const age = calculateAgeFromDateOfBirth(data.dateOfBirth);
      return {
        uid: doc.id,
        legalName: data.legalName || "",
        dateOfBirth: data.dateOfBirth || "",
        age,
        documents: Array.isArray(data.documents) ? data.documents.map((item) => ({
          label: item.label || "Identity document",
          storagePath: item.storagePath || ""
        })) : [],
        status: data.status || "unknown",
        identityVerified: data.identityVerified === true,
        ageVerified: data.ageVerified === true,
        submittedAt: timestampMillis(data.submittedAt),
        reviewerUid: data.reviewerUid || null,
        reviewerEmail: data.reviewerEmail || null,
        reviewedAt: timestampMillis(data.reviewedAt),
        reviewReason: data.reviewReason || null
      };
    })
  };
});

exports.adminGetCreatorKycDocumentUrl = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-document-url", actor.uid, 60, 60 * 60 * 1000);
  const uid = request.data?.uid;
  const storagePath = request.data?.storagePath;
  if (typeof uid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(uid) ||
      typeof storagePath !== "string" || !storagePath.startsWith("creator-kyc/" + uid + "/")) {
    throw new HttpsError("invalid-argument", "Invalid KYC document reference.");
  }
  const caseSnap = await db.collection("creatorKycCases").doc(uid).get();
  const docs = caseSnap.exists && Array.isArray(caseSnap.get("documents")) ? caseSnap.get("documents") : [];
  if (!docs.some((item) => item?.storagePath === storagePath)) {
    throw new HttpsError("permission-denied", "This document is not attached to the selected KYC case.");
  }
  const file = getStorage().bucket().file(storagePath);
  const [exists] = await file.exists();
  if (!exists) throw new HttpsError("not-found", "KYC document file was not found.");
  const [url] = await file.getSignedUrl({ action: "read", expires: Date.now() + 5 * 60 * 1000 });
  await db.collection("adminAuditLogs").add({
    actorUid: actor.uid,
    actorEmail: typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null,
    actorRole: actor.role,
    action: "kyc.document.accessed",
    target: uid,
    reason: "Issued a five-minute signed URL for an attached identity document",
    outcome: "success",
    storagePath,
    createdAt: FieldValue.serverTimestamp()
  });
  return { url, expiresInSeconds: 300 };
});

exports.adminReviewCreatorKyc = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-review", actor.uid, 40, 60 * 60 * 1000);
  const data = request.data || {};
  const uid = data.uid;
  const decision = data.decision;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  if (typeof uid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(uid) ||
      !["approve", "reject", "more_info"].includes(decision) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid KYC case, decision and reason (10–500 characters).");
  }
  const identityVerified = data.identityVerified === true;
  const caseRef = db.collection("creatorKycCases").doc(uid);
  const auditRef = db.collection("adminAuditLogs").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  let finalStatus = decision === "approve" ? "approved" : decision === "reject" ? "rejected" : "more_info";
  if (decision === "approve") {
    const evidence = await caseRef.get();
    const docs = evidence.exists && Array.isArray(evidence.get("documents")) ? evidence.get("documents") : [];
    if (!docs.length) {
      throw new HttpsError("failed-precondition", "At least one uploaded identity document is required before approval.");
    }
    const checks = await Promise.all(docs.map((item) =>
      typeof item?.storagePath === "string" ? getStorage().bucket().file(item.storagePath).exists() : Promise.resolve([false])
    ));
    if (checks.some((result) => result[0] !== true)) {
      throw new HttpsError("failed-precondition", "One or more KYC evidence files are missing. Ask the creator to resubmit them.");
    }
  }
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(caseRef);
    if (!snap.exists) throw new HttpsError("not-found", "KYC case was not found.");
    const current = snap.data();
    if (!["pending", "more_info"].includes(current.status)) {
      throw new HttpsError("failed-precondition", "This KYC case is not awaiting review.");
    }
    const age = calculateAgeFromDateOfBirth(current.dateOfBirth);
    if (decision === "approve" && (!identityVerified || age === null || age < 18)) {
      throw new HttpsError("failed-precondition", "Approval requires a verified government identity document confirming age 18 or above.");
    }
    tx.update(caseRef, {
      status: finalStatus,
      identityVerified: decision === "approve" ? true : false,
      ageVerified: decision === "approve" ? true : false,
      reviewerUid: actor.uid,
      reviewerEmail: actorEmail,
      reviewerRole: actor.role,
      reviewReason: reason,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    tx.create(auditRef, {
      actorUid: actor.uid, actorEmail, actorRole: actor.role,
      action: "kyc.case." + finalStatus, target: uid, reason,
      outcome: "success", createdAt: FieldValue.serverTimestamp()
    });
  });
  return { success: true, uid, status: finalStatus };
});

exports.adminListCreatorWithdrawals = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requirePayoutAdmin(request);
  await consumeRateLimit("admin-withdrawal-list", actor.uid, 60, 60 * 60 * 1000);
  const snap = await db.collection("creatorWithdrawalRequests").orderBy("createdAt", "desc").limit(100).get();
  await db.collection("adminAuditLogs").add({
    actorUid: actor.uid,
    actorEmail: typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null,
    actorRole: actor.role,
    action: "finance.withdrawals.read",
    target: "creatorWithdrawalRequests",
    reason: "Administrator viewed creator withdrawal and payout destination records",
    outcome: "success",
    recordCount: snap.size,
    createdAt: FieldValue.serverTimestamp()
  });
  return {
    requests: snap.docs.map((doc) => {
      const data = doc.data();
      return {
        id: doc.id,
        uid: data.uid || "",
        diamonds: Number.isSafeInteger(data.diamonds) ? data.diamonds : 0,
        amountPaise: Number.isSafeInteger(data.amountPaise) ? data.amountPaise : 0,
        paisePerDiamond: Number.isSafeInteger(data.paisePerDiamond) ? data.paisePerDiamond : 0,
        feePaise: Number.isSafeInteger(data.feePaise) ? data.feePaise : 0,
        payoutMethod: data.payoutMethod || "",
        payoutDetails: data.payoutDetails || {},
        status: data.status || "unknown",
        transferReference: data.transferReference || null,
        reviewReason: data.reviewReason || null,
        createdAt: timestampMillis(data.createdAt),
        reviewedAt: timestampMillis(data.reviewedAt),
        paidAt: timestampMillis(data.paidAt)
      };
    })
  };
});

exports.adminReviewCreatorWithdrawal = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requirePayoutAdmin(request);
  await consumeRateLimit("admin-withdrawal-review", actor.uid, 40, 60 * 60 * 1000);
  const data = request.data || {};
  const requestId = data.requestId;
  const decision = data.decision;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  const transferReference = typeof data.transferReference === "string" ? data.transferReference.trim() : "";
  if (typeof requestId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(requestId) ||
      !["approve", "reject", "mark_paid"].includes(decision) || reason.length < 10 || reason.length > 500 ||
      (decision === "mark_paid" && (transferReference.length < 4 || transferReference.length > 100))) {
    throw new HttpsError("invalid-argument", "Provide a valid withdrawal action and reason. Marking paid also requires a transfer reference.");
  }
  const requestRef = db.collection("creatorWithdrawalRequests").doc(requestId);
  const auditRef = db.collection("adminAuditLogs").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  let nextStatus = decision === "approve" ? "approved" : decision === "reject" ? "rejected" : "paid";
  let refundedBalance = null;
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(requestRef);
    if (!snap.exists) throw new HttpsError("not-found", "Withdrawal request was not found.");
    const item = snap.data();
    if (decision === "approve" || decision === "reject") {
      if (item.status !== "pending") throw new HttpsError("failed-precondition", "Only pending withdrawals can be approved or rejected.");
    } else if (item.status !== "approved") {
      throw new HttpsError("failed-precondition", "Only an approved withdrawal can be marked paid.");
    }

    if (decision === "approve") {
      const kycSnap = await tx.get(db.collection("creatorKycCases").doc(item.uid));
      if (!kycSnap.exists || kycSnap.get("status") !== "approved" ||
          kycSnap.get("identityVerified") !== true || kycSnap.get("ageVerified") !== true) {
        throw new HttpsError("failed-precondition", "The creator's approved 18+ KYC must remain valid before payout approval.");
      }
      tx.update(requestRef, {
        status: "approved", reviewerUid: actor.uid, reviewerEmail: actorEmail,
        reviewerRole: actor.role, reviewReason: reason,
        reviewedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
      });
    } else if (decision === "reject") {
      const walletRef = db.collection("liveArenaWallets").doc(item.uid);
      const walletSnap = await tx.get(walletRef);
      const diamonds = item.diamonds;
      if (!Number.isSafeInteger(diamonds) || diamonds <= 0) throw new HttpsError("failed-precondition", "Withdrawal Diamond quantity is invalid.");
      const current = walletSnap.exists ? walletSnap.get("diamondBalance") : 0;
      if (!Number.isSafeInteger(current) || current < 0 || !Number.isSafeInteger(current + diamonds)) {
        throw new HttpsError("failed-precondition", "Wallet balance cannot safely accept the withdrawal refund.");
      }
      refundedBalance = current + diamonds;
      const ledgerRef = db.collection("liveArenaWalletLedger").doc();
      tx.set(walletRef, { uid: item.uid, diamondBalance: refundedBalance, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(ledgerRef, {
        uid: item.uid, currency: "diamond", delta: diamonds, balanceAfter: refundedBalance,
        type: "withdrawal_refund", referenceId: requestId, withdrawalRequestId: requestId,
        reason, createdAt: FieldValue.serverTimestamp()
      });
      tx.update(requestRef, {
        status: "rejected", reviewerUid: actor.uid, reviewerEmail: actorEmail,
        reviewerRole: actor.role, reviewReason: reason, refundedDiamonds: diamonds,
        refundBalanceAfter: refundedBalance, reviewedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    } else {
      tx.update(requestRef, {
        status: "paid", transferReference, paidByUid: actor.uid, paidByEmail: actorEmail,
        paidByRole: actor.role, reviewReason: reason, paidAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    }
    tx.create(auditRef, {
      actorUid: actor.uid, actorEmail, actorRole: actor.role,
      action: "withdrawal." + nextStatus, target: item.uid, reason,
      outcome: "success", withdrawalRequestId: requestId,
      amountPaise: item.amountPaise || null, diamonds: item.diamonds || null,
      createdAt: FieldValue.serverTimestamp()
    });
  });
  return { success: true, requestId, status: nextStatus, refundedBalance };
});


// Financial balance corrections are request/review workflows. The request creator
// can never approve or reject their own request; wallet and ledger changes happen
// together in one Firestore transaction only after an independent approval.
function requireFinancialAdmin(request) {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canManageFinancialAdjustments(claims)) {
    throw new HttpsError("permission-denied", "Only Finance or Super Admin can manage wallet adjustment requests.");
  }
  return { uid, claims, role: claims.adminRole };
}

exports.adminCreateFinancialAdjustmentRequest = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireFinancialAdmin(request);
  await consumeRateLimit("admin-financial-adjustment-create", actor.uid, 20, 60 * 60 * 1000);
  const data = request.data || {};
  let input;
  try {
    input = validateFinancialAdjustment({
      targetUid: data.targetUid,
      currency: data.currency,
      delta: data.delta,
      reason: data.reason
    });
  } catch (error) {
    throw new HttpsError("invalid-argument", error.message);
  }

  let target;
  try {
    target = await getAuth().getUser(input.targetUid);
  } catch (error) {
    if (error?.code === "auth/user-not-found") {
      throw new HttpsError("not-found", "The target Firebase user does not exist.");
    }
    throw error;
  }

  const requestRef = db.collection("adminFinancialAdjustmentRequests").doc();
  const auditRef = db.collection("adminAuditLogs").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  const targetEmail = target.email || null;
  await db.runTransaction(async (tx) => {
    tx.create(requestRef, {
      targetUid: input.targetUid,
      targetEmail,
      currency: input.currency,
      delta: input.delta,
      reason: input.reason,
      status: "pending",
      requestedByUid: actor.uid,
      requestedByEmail: actorEmail,
      requestedByRole: actor.role,
      createdAt: FieldValue.serverTimestamp()
    });
    tx.create(auditRef, {
      actorUid: actor.uid,
      actorEmail,
      actorRole: actor.role,
      action: "finance.adjustment.requested",
      target: input.targetUid,
      targetEmail,
      reason: input.reason,
      outcome: "pending",
      adjustmentRequestId: requestRef.id,
      currency: input.currency,
      delta: input.delta,
      createdAt: FieldValue.serverTimestamp()
    });
  });
  return { success: true, requestId: requestRef.id, status: "pending" };
});

exports.adminListFinancialAdjustmentRequests = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireFinancialAdmin(request);
  await consumeRateLimit("admin-financial-adjustment-list", actor.uid, 60, 60 * 60 * 1000);
  const snap = await db.collection("adminFinancialAdjustmentRequests")
    .orderBy("createdAt", "desc")
    .limit(100)
    .get();
  return {
    requests: snap.docs.map((doc) => {
      const data = doc.data();
      return {
        id: doc.id,
        targetUid: data.targetUid || "",
        targetEmail: data.targetEmail || null,
        currency: data.currency || "",
        delta: Number.isSafeInteger(data.delta) ? data.delta : 0,
        reason: data.reason || "",
        status: data.status || "unknown",
        requestedByUid: data.requestedByUid || "",
        requestedByEmail: data.requestedByEmail || null,
        requestedByRole: data.requestedByRole || "",
        reviewerUid: data.reviewerUid || null,
        reviewerEmail: data.reviewerEmail || null,
        reviewReason: data.reviewReason || null,
        balanceBefore: Number.isSafeInteger(data.balanceBefore) ? data.balanceBefore : null,
        balanceAfter: Number.isSafeInteger(data.balanceAfter) ? data.balanceAfter : null,
        createdAt: data.createdAt?.toMillis?.() || null,
        reviewedAt: data.reviewedAt?.toMillis?.() || null
      };
    })
  };
});

exports.adminReviewFinancialAdjustmentRequest = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireFinancialAdmin(request);
  await consumeRateLimit("admin-financial-adjustment-review", actor.uid, 30, 60 * 60 * 1000);
  const data = request.data || {};
  const requestId = data.requestId;
  const decision = data.decision;
  const reviewReason = typeof data.reviewReason === "string" ? data.reviewReason.trim() : "";
  if (typeof requestId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(requestId) ||
      !["approve", "reject"].includes(decision) ||
      reviewReason.length < 10 || reviewReason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid request, decision and review reason (10–500 characters).");
  }

  const requestRef = db.collection("adminFinancialAdjustmentRequests").doc(requestId);
  const auditRef = db.collection("adminAuditLogs").doc();
  const ledgerRef = db.collection("liveArenaWalletLedger").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  let result = { success: true, requestId, status: decision === "approve" ? "approved" : "rejected", balanceAfter: null };

  await db.runTransaction(async (tx) => {
    const requestSnap = await tx.get(requestRef);
    if (!requestSnap.exists) throw new HttpsError("not-found", "Financial adjustment request was not found.");
    const adjustment = requestSnap.data();
    if (adjustment.status !== "pending") {
      throw new HttpsError("failed-precondition", "This adjustment request has already been reviewed.");
    }
    if (!canReviewFinancialAdjustment(adjustment.requestedByUid, actor.uid)) {
      throw new HttpsError("permission-denied", "The requester cannot approve or reject their own adjustment.");
    }

    const reviewedAt = FieldValue.serverTimestamp();
    const commonReview = {
      status: decision === "approve" ? "approved" : "rejected",
      reviewerUid: actor.uid,
      reviewerEmail: actorEmail,
      reviewerRole: actor.role,
      reviewReason,
      reviewedAt
    };

    if (decision === "reject") {
      tx.update(requestRef, commonReview);
    } else {
      const currency = adjustment.currency;
      const balanceField = currency === "coin" ? "coinBalance" : currency === "diamond" ? "diamondBalance" : null;
      if (!balanceField || !Number.isSafeInteger(adjustment.delta) || adjustment.delta === 0 ||
          typeof adjustment.targetUid !== "string") {
        throw new HttpsError("failed-precondition", "The stored adjustment request is invalid.");
      }
      const walletRef = db.collection("liveArenaWallets").doc(adjustment.targetUid);
      const walletSnap = await tx.get(walletRef);
      const wallet = walletSnap.exists ? walletSnap.data() : {};
      let balanceAfter;
      try {
        balanceAfter = calculateAdjustedBalance(wallet[balanceField], adjustment.delta);
      } catch (error) {
        throw new HttpsError("failed-precondition", error.message);
      }
      const balanceBefore = wallet[balanceField] === undefined || wallet[balanceField] === null ? 0 : wallet[balanceField];
      tx.set(walletRef, {
        uid: adjustment.targetUid,
        [balanceField]: balanceAfter,
        updatedAt: FieldValue.serverTimestamp()
      }, { merge: true });
      tx.create(ledgerRef, {
        uid: adjustment.targetUid,
        currency,
        delta: adjustment.delta,
        balanceAfter,
        type: "admin_adjustment",
        referenceId: requestId,
        adjustmentRequestId: requestId,
        reason: adjustment.reason,
        requestedByUid: adjustment.requestedByUid,
        reviewedByUid: actor.uid,
        createdAt: FieldValue.serverTimestamp()
      });
      tx.update(requestRef, { ...commonReview, balanceBefore, balanceAfter });
      result.balanceAfter = balanceAfter;
    }

    tx.create(auditRef, {
      actorUid: actor.uid,
      actorEmail,
      actorRole: actor.role,
      action: "finance.adjustment." + (decision === "approve" ? "approved" : "rejected"),
      target: adjustment.targetUid || "",
      targetEmail: adjustment.targetEmail || null,
      reason: reviewReason,
      outcome: decision === "approve" ? "success" : "rejected",
      adjustmentRequestId: requestId,
      currency: adjustment.currency || null,
      delta: Number.isSafeInteger(adjustment.delta) ? adjustment.delta : null,
      requestedByUid: adjustment.requestedByUid || null,
      createdAt: FieldValue.serverTimestamp()
    });
  });
  return result;
});


// Live Arena wallet, gift and battle APIs use the existing Firebase Auth identity
// and Firestore database. Purchases and creator payouts remain disabled until onboarding.
Object.assign(exports, require("./live-arena-firestore")({
  onCall, HttpsError, db, FieldValue, consumeRateLimit, REGION
}));


// Friends & Groups administration. This is a read-only directory view: it never
// changes friendships, group membership, invitations, or private group messages.
exports.adminListFriendsAndGroups = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can view Friends & Groups.");
  }
  await consumeRateLimit("admin-friends-groups-list", uid, 30, 60 * 60 * 1000);

  const [requestSnap, groupSnap, invitationSnap, edgeSnap] = await Promise.all([
    db.collection("friendRequests").limit(200).get(),
    db.collection("groups").orderBy("createdAt", "desc").limit(100).get(),
    db.collection("groupInvitations").limit(150).get(),
    db.collectionGroup("list").limit(500).get()
  ]);

  const requests = requestSnap.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      fromUid: typeof data.fromUid === "string" ? data.fromUid : "",
      toUid: typeof data.toUid === "string" ? data.toUid : "",
      status: typeof data.status === "string" ? data.status : "unknown"
    };
  }).filter((item) => item.fromUid && item.toUid);

  const groups = groupSnap.docs.map((doc) => {
    const data = doc.data();
    const members = Array.isArray(data.memberIds) ? data.memberIds.filter((v) => typeof v === "string") : [];
    const admins = Array.isArray(data.adminIds) ? data.adminIds.filter((v) => typeof v === "string") : [];
    return {
      id: doc.id,
      name: typeof data.name === "string" ? data.name : "Unnamed group",
      description: typeof data.description === "string" ? data.description.slice(0, 300) : "",
      ownerUid: typeof data.ownerUid === "string" ? data.ownerUid : "",
      memberCount: members.length,
      adminCount: admins.length,
      visibility: data.visibility === "private" ? "private" : "public",
      createdAt: data.createdAt?.toMillis?.() || (typeof data.createdAt === "number" ? data.createdAt : null)
    };
  });

  const invitations = invitationSnap.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      groupId: typeof data.groupId === "string" ? data.groupId : "",
      groupName: typeof data.groupName === "string" ? data.groupName : "",
      inviterUid: typeof data.inviterUid === "string" ? data.inviterUid : "",
      invitedUid: typeof data.invitedUid === "string" ? data.invitedUid : "",
      status: typeof data.status === "string" ? data.status : "unknown",
      createdAt: data.createdAt?.toMillis?.() || (typeof data.createdAt === "number" ? data.createdAt : null)
    };
  });

  const edgeDocs = edgeSnap.docs.filter((doc) => /^friends\/[^/]+\/list\/[^/]+$/.test(doc.ref.path)).slice(0, 250);
  const edges = edgeDocs.map((doc) => {
    const parts = doc.ref.path.split("/");
    return { ownerUid: parts[1], friendUid: parts[3] };
  });
  const profileUids = [...new Set([
    ...requests.flatMap((item) => [item.fromUid, item.toUid]),
    ...groups.map((item) => item.ownerUid),
    ...edges.flatMap((item) => [item.ownerUid, item.friendUid]),
    ...invitations.flatMap((item) => [item.inviterUid, item.invitedUid])
  ].filter(Boolean))].slice(0, 300);
  const profilePairs = await Promise.all(profileUids.map(async (profileUid) => {
    try {
      const snap = await db.collection("publicProfiles").doc(profileUid).get();
      const data = snap.exists ? snap.data() : {};
      return [profileUid, {
        displayName: typeof data.displayName === "string" ? data.displayName : "PPA CONNECT member",
        username: typeof data.username === "string" ? data.username : ""
      }];
    } catch (_) {
      return [profileUid, { displayName: "PPA CONNECT member", username: "" }];
    }
  }));
  const profiles = Object.fromEntries(profilePairs);
  const friendEdges = edges.map((edge) => ({
    ...edge,
    ownerName: profiles[edge.ownerUid]?.displayName || "PPA CONNECT member",
    friendName: profiles[edge.friendUid]?.displayName || "PPA CONNECT member",
    ownerUsername: profiles[edge.ownerUid]?.username || "",
    friendUsername: profiles[edge.friendUid]?.username || ""
  }));

  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "community.friends_groups.read",
    target: "friendRequests, friends, groups, groupInvitations",
    reason: "Administrator viewed Friends & Groups directory",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { requests, groups, invitations, friendEdges };
});


// Battles & Debates console: bounded metadata only; no chat or wallet data.
exports.adminListLiveArenaBattles = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can view Battles & Debates.");
  }
  await consumeRateLimit("admin-live-arena-battles-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("liveArenaBattles").orderBy("createdAt", "desc").limit(100).get();
  const ids = [...new Set(snap.docs.flatMap((doc) => {
    const d = doc.data();
    return [d.hostAUid, d.hostBUid].filter((v) => typeof v === "string" && v);
  }))].slice(0, 200);
  const profiles = {};
  await Promise.all(ids.map(async (profileUid) => {
    try {
      const profile = await db.collection("liveArenaUsers").doc(profileUid).get();
      profiles[profileUid] = profile.exists ? {
        name: String(profile.get("name") || "Live Creator").slice(0, 60),
        liveId: typeof profile.get("liveId") === "string" ? profile.get("liveId") : ""
      } : { name: "Live Creator", liveId: "" };
    } catch (_) {
      profiles[profileUid] = { name: "Live Creator", liveId: "" };
    }
  }));
  const battles = await Promise.all(snap.docs.map(async (doc) => {
    const d = doc.data();
    const roomId = typeof d.roomId === "string" ? d.roomId : "";
    let roomStatus = "";
    if (roomId) {
      try {
        const room = await db.collection("liveArenaRooms").doc(roomId).get();
        roomStatus = room.exists ? String(room.get("status") || "") : "missing";
      } catch (_) { roomStatus = "unavailable"; }
    }
    const hostAUid = typeof d.hostAUid === "string" ? d.hostAUid : "";
    const hostBUid = typeof d.hostBUid === "string" ? d.hostBUid : "";
    return {
      id: doc.id,
      mode: d.mode === "debate" ? "debate" : "battle",
      topic: String(d.topic || "").slice(0, 160),
      status: String(d.status || "unknown").slice(0, 30),
      hostAUid,
      hostBUid,
      hostAName: profiles[hostAUid]?.name || "Live Creator",
      hostBName: profiles[hostBUid]?.name || "Live Creator",
      hostALiveId: profiles[hostAUid]?.liveId || "",
      hostBLiveId: profiles[hostBUid]?.liveId || "",
      scoreA: Number.isSafeInteger(d.scoreA) && d.scoreA >= 0 ? d.scoreA : 0,
      scoreB: Number.isSafeInteger(d.scoreB) && d.scoreB >= 0 ? d.scoreB : 0,
      currentTurnUid: typeof d.currentTurnUid === "string" ? d.currentTurnUid : "",
      turnNumber: Number.isSafeInteger(d.turnNumber) && d.turnNumber >= 0 ? d.turnNumber : 0,
      createdAt: d.createdAt?.toMillis?.() || null,
      startedAt: d.startedAt?.toMillis?.() || null,
      endedAt: d.endedAt?.toMillis?.() || null,
      expiresAt: d.expiresAt?.toMillis?.() || null,
      winnerUid: typeof d.winnerUid === "string" ? d.winnerUid : "",
      roomId,
      roomStatus
    };
  }));
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "live_arena.battles_debates.read",
    target: "liveArenaBattles",
    reason: "Administrator viewed Battles & Debates records",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { battles };
});


// Gifts & Diamonds finance console. Reads catalogue, gift transactions and
// a bounded top-wallet snapshot; never returns media URLs or payout/KYC data.
exports.adminListGiftsAndDiamonds = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canViewAdminPayments(claims)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Finance can view Gifts & Diamonds.");
  }
  await consumeRateLimit("admin-gifts-diamonds-list", uid, 30, 60 * 60 * 1000);
  const [giftSnap, txSnap, walletSnap, walletCount] = await Promise.all([
    db.collection("liveArenaGifts").limit(100).get(),
    db.collection("liveArenaGiftTransactions").orderBy("createdAt", "desc").limit(100).get(),
    db.collection("liveArenaWallets").orderBy("diamondBalance", "desc").limit(50).get(),
    db.collection("liveArenaWallets").count().get()
  ]);
  const walletUids = walletSnap.docs.map((doc) => doc.id);
  const profiles = {};
  await Promise.all(walletUids.map(async (walletUid) => {
    try {
      const profile = await db.collection("liveArenaUsers").doc(walletUid).get();
      profiles[walletUid] = profile.exists ? String(profile.get("name") || "Live Creator").slice(0, 60) : "Live Creator";
    } catch (_) { profiles[walletUid] = "Live Creator"; }
  }));
  const gifts = giftSnap.docs.map((doc) => {
    const d = doc.data();
    return { id: doc.id, name: String(d.name || "Gift").slice(0, 60),
      coinPrice: Number.isSafeInteger(d.coinPrice) ? d.coinPrice : 0,
      active: d.active === true };
  }).sort((a, b) => a.coinPrice - b.coinPrice);
  const transactions = txSnap.docs.map((doc) => {
    const d = doc.data();
    return { id: doc.id, giftName: String(d.giftName || "Virtual gift").slice(0, 60),
      giftId: typeof d.giftId === "string" ? d.giftId : "",
      quantity: Number.isSafeInteger(d.quantity) ? d.quantity : 1,
      coins: Number.isSafeInteger(d.coins) ? d.coins : 0,
      diamonds: Number.isSafeInteger(d.diamonds) ? d.diamonds : 0,
      senderUid: typeof d.senderUid === "string" ? d.senderUid : "",
      receiverUid: typeof d.receiverUid === "string" ? d.receiverUid : "",
      roomId: typeof d.roomId === "string" ? d.roomId : "",
      battleId: typeof d.battleId === "string" ? d.battleId : "",
      createdAt: d.createdAt?.toMillis?.() || null };
  });
  const wallets = walletSnap.docs.map((doc) => {
    const d = doc.data();
    return { uid: doc.id, name: profiles[doc.id] || "Live Creator",
      coins: Number.isSafeInteger(d.coinBalance) && d.coinBalance >= 0 ? d.coinBalance : 0,
      diamonds: Number.isSafeInteger(d.diamondBalance) && d.diamondBalance >= 0 ? d.diamondBalance : 0 };
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "finance.gifts_diamonds.read",
    target: "liveArenaGifts, liveArenaGiftTransactions, liveArenaWallets",
    reason: "Administrator viewed gift catalogue and bounded wallet activity",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { gifts, transactions, wallets, walletCount: walletCount.data().count,
    transactionCountReturned: transactions.length, transactionsMayBePartial: transactions.length === 100,
    walletsMayBePartial: walletCount.data().count > wallets.length };
});


// Live Arena operations console: room metadata and safety reports only.
// No private chat history, media URLs, wallet balances, or KYC evidence are returned.
exports.adminListLiveArenaOperations = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can view Live Arena operations.");
  }
  await consumeRateLimit("admin-live-arena-operations-list", uid, 30, 60 * 60 * 1000);
  const [roomSnap, reportSnap] = await Promise.all([
    db.collection("liveArenaRooms").where("status", "==", "live").limit(50).get(),
    db.collection("liveArenaReports").orderBy("createdAt", "desc").limit(100).get()
  ]);
  const rooms = await Promise.all(roomSnap.docs.map(async (doc) => {
    const data = doc.data();
    const hostUid = typeof data.hostUid === "string" ? data.hostUid : "";
    const [liveProfile, guests, moderation] = await Promise.all([
      hostUid ? db.collection("liveArenaUsers").doc(hostUid).get() : Promise.resolve(null),
      doc.ref.collection("guests").where("status", "==", "accepted").count().get(),
      db.collection("liveArenaRoomModeration").doc(doc.id).collection("members").count().get()
    ]);
    return {
      roomId: doc.id,
      hostUid,
      hostName: String(data.hostName || liveProfile?.get("name") || "Live Creator").slice(0, 60),
      liveId: liveProfile?.get("liveId") || "",
      title: String(data.title || "Live").slice(0, 100),
      visibility: data.visibility === "private" ? "private" : "public",
      entryCoins: Number.isSafeInteger(data.entryCoins) ? data.entryCoins : 0,
      viewerCount: Number.isSafeInteger(data.viewerCount) ? data.viewerCount : 0,
      acceptedGuests: guests.data().count,
      moderatedMembers: moderation.data().count,
      battleId: typeof data.battleId === "string" ? data.battleId : "",
      isBattleRoom: data.isBattleRoom === true,
      battleMode: data.battleMode === "debate" ? "debate" : "battle",
      liveStartedAt: data.liveStartedAt?.toMillis?.() || null,
      createdAt: data.createdAt?.toMillis?.() || null
    };
  }));
  const reports = reportSnap.docs.map((doc) => {
    const data = doc.data();
    return {
      id: doc.id,
      roomId: typeof data.roomId === "string" ? data.roomId : "",
      reporterUid: typeof data.reporterUid === "string" ? data.reporterUid : "",
      targetUid: typeof data.targetUid === "string" ? data.targetUid : "",
      reason: String(data.reason || "Other").slice(0, 100),
      details: String(data.details || "").slice(0, 500),
      messageText: String(data.messageText || "").slice(0, 500),
      status: String(data.status || "open"),
      createdAt: data.createdAt?.toMillis?.() || null,
      reviewNote: String(data.reviewNote || "").slice(0, 500)
    };
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "live_arena.operations.read",
    target: "liveArenaRooms, liveArenaReports",
    reason: "Administrator viewed Live Arena operations",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { rooms, reports };
});

exports.adminReviewLiveArenaReport = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can review Live Arena reports.");
  }
  await consumeRateLimit("admin-live-arena-report-review", uid, 40, 60 * 60 * 1000);
  const data = request.data || {};
  const reportId = data.reportId;
  const status = data.status;
  const reviewNote = typeof data.reviewNote === "string" ? data.reviewNote.trim() : "";
  if (typeof reportId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(reportId) ||
      !["resolved", "dismissed"].includes(status) || reviewNote.length < 10 || reviewNote.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid report decision and review note (10–500 characters).");
  }
  const ref = db.collection("liveArenaReports").doc(reportId);
  let targetUid = null;
  let roomId = null;
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Live Arena report not found.");
    if (snap.get("status") !== "open") throw new HttpsError("failed-precondition", "This report has already been reviewed.");
    targetUid = snap.get("targetUid") || null;
    roomId = snap.get("roomId") || null;
    tx.update(ref, {
      status,
      reviewedBy: uid,
      reviewNote,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "live_arena.report." + status,
    target: reportId,
    targetUid,
    roomId,
    reason: reviewNote,
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, reportId, status };
});


// Community safety queue based on the app's userReports and postReports schema.
exports.adminListSafetyReports = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can view safety reports.");
  }
  await consumeRateLimit("admin-safety-reports-list", uid, 30, 60 * 60 * 1000);
  const [userSnap, postSnap] = await Promise.all([
    db.collection("userReports").orderBy("createdAt", "desc").limit(100).get(),
    db.collection("postReports").orderBy("createdAt", "desc").limit(100).get()
  ]);
  const users = userSnap.docs.map((doc) => {
    const d = doc.data();
    return {
      id: doc.id, type: "user",
      reporterUid: typeof d.reporterUid === "string" ? d.reporterUid : "",
      targetUid: typeof d.targetUid === "string" ? d.targetUid : "",
      reason: typeof d.reason === "string" ? d.reason : "Other",
      details: typeof d.details === "string" ? d.details.slice(0, 500) : "",
      status: typeof d.status === "string" ? d.status : "open",
      createdAt: d.createdAt?.toMillis?.() || null,
      reviewNote: typeof d.reviewNote === "string" ? d.reviewNote.slice(0, 500) : ""
    };
  });
  const posts = postSnap.docs.map((doc) => {
    const d = doc.data();
    return {
      id: doc.id, type: "post",
      reporterUid: typeof d.reporterUid === "string" ? d.reporterUid : "",
      targetUid: typeof d.postOwnerUid === "string" ? d.postOwnerUid : "",
      postId: typeof d.postId === "string" ? d.postId : "",
      reason: typeof d.reason === "string" ? d.reason : "Post or reel report",
      details: "",
      status: typeof d.status === "string" ? d.status : "open",
      createdAt: d.createdAt?.toMillis?.() || null,
      reviewNote: typeof d.reviewNote === "string" ? d.reviewNote.slice(0, 500) : ""
    };
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "safety.reports.read",
    target: "userReports, postReports",
    reason: "Administrator viewed community safety queue",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { reports: [...users, ...posts].sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)) };
});

exports.adminReviewSafetyReport = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "moderation"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Moderation can review safety reports.");
  }
  await consumeRateLimit("admin-safety-report-review", uid, 40, 60 * 60 * 1000);
  const d = request.data || {};
  const type = d.type;
  const reportId = d.reportId;
  const status = d.status;
  const reviewNote = typeof d.reviewNote === "string" ? d.reviewNote.trim() : "";
  if (!["user", "post"].includes(type) || typeof reportId !== "string" ||
      !/^[A-Za-z0-9_-]{1,150}$/.test(reportId) ||
      !["resolved", "dismissed"].includes(status) ||
      reviewNote.length < 10 || reviewNote.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid report type, decision and review note (10–500 characters).");
  }
  const collectionName = type === "user" ? "userReports" : "postReports";
  const ref = db.collection(collectionName).doc(reportId);
  let targetUid = null;
  let reporterUid = null;
  let postId = null;
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Safety report not found.");
    const currentStatus = snap.get("status") || "open";
    if (currentStatus !== "open") throw new HttpsError("failed-precondition", "This report has already been reviewed.");
    targetUid = type === "user" ? snap.get("targetUid") || null : snap.get("postOwnerUid") || null;
    reporterUid = snap.get("reporterUid") || null;
    postId = snap.get("postId") || null;
    tx.set(ref, {
      status,
      reviewedBy: uid,
      reviewNote,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    }, { merge: true });
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "safety.report." + type + "." + status,
    target: reportId,
    targetUid,
    reporterUid,
    postId,
    reason: reviewNote,
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { success: true, reportId, type, status };
});


// Payments console: read-only reconciliation view for Live Arena Coin purchases
// and Marketplace checkouts. Refund execution remains with the payment provider.
exports.adminListPayments = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  const role = claims.adminRole;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["super_admin", "finance"].includes(role)) {
    throw new HttpsError("permission-denied", "Only Super Admin or Finance can view Payments.");
  }
  await consumeRateLimit("admin-payments-list", uid, 30, 60 * 60 * 1000);
  const [coinSnap, marketSnap, coinCount, marketCount] = await Promise.all([
    db.collection("liveArenaCoinOrders").orderBy("createdAt", "desc").limit(100).get(),
    db.collection("marketplaceOrders").orderBy("createdAt", "desc").limit(100).get(),
    db.collection("liveArenaCoinOrders").count().get(),
    db.collection("marketplaceOrders").count().get()
  ]);
  const coinOrders = coinSnap.docs.map((doc) => {
    const d = doc.data();
    return {
      id: doc.id, uid: typeof d.uid === "string" ? d.uid : "",
      coins: Number.isSafeInteger(d.coins) && d.coins >= 0 ? d.coins : 0,
      amountRupees: Number.isSafeInteger(d.amountRupees) && d.amountRupees >= 0 ? d.amountRupees : 0,
      currency: d.currency === "INR" ? "INR" : "INR",
      provider: String(d.provider || "unknown").slice(0, 30),
      providerMode: String(d.providerMode || "unknown").slice(0, 20),
      paymentStatus: String(d.paymentStatus || "unknown").slice(0, 40),
      providerOrderId: typeof d.providerOrderId === "string" ? d.providerOrderId : "",
      providerPaymentId: typeof d.providerPaymentId === "string" ? d.providerPaymentId : "",
      createdAt: d.createdAt?.toMillis?.() || null,
      paidAt: d.paidAt?.toMillis?.() || null
    };
  });
  const marketplaceOrders = marketSnap.docs.map((doc) => {
    const d = doc.data();
    return {
      id: doc.id,
      buyerId: typeof d.buyerId === "string" ? d.buyerId : "",
      sellerId: typeof d.sellerId === "string" ? d.sellerId : "",
      listingId: typeof d.listingId === "string" ? d.listingId : "",
      listingTitle: String(d.listingTitle || "Marketplace item").slice(0, 120),
      totalAmountPaise: Number.isSafeInteger(d.totalAmountPaise) && d.totalAmountPaise >= 0 ? d.totalAmountPaise : 0,
      currency: d.currency === "INR" ? "INR" : "INR",
      fulfillmentMethod: String(d.fulfillmentMethod || "").slice(0, 30),
      provider: String(d.provider || "unknown").slice(0, 30),
      providerMode: String(d.providerMode || "unknown").slice(0, 20),
      paymentStatus: String(d.paymentStatus || "unknown").slice(0, 40),
      orderStatus: String(d.status || "unknown").slice(0, 40),
      providerOrderId: typeof d.providerOrderId === "string" ? d.providerOrderId : "",
      providerPaymentId: typeof d.providerPaymentId === "string" ? d.providerPaymentId : "",
      createdAt: d.createdAt?.toMillis?.() || null,
      paidAt: d.paidAt?.toMillis?.() || null
    };
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: role,
    action: "finance.payments.read",
    target: "liveArenaCoinOrders, marketplaceOrders",
    reason: "Administrator viewed payment reconciliation records",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return {
    coinOrders, marketplaceOrders,
    coinOrderCount: coinCount.data().count,
    marketplaceOrderCount: marketCount.data().count,
    coinOrdersMayBePartial: coinCount.data().count > coinOrders.length,
    marketplaceOrdersMayBePartial: marketCount.data().count > marketplaceOrders.length
  };
});


// Super Admin push announcements. The app currently renders admin_announcement
// through Android's system notification UI when backgrounded; foreground/in-app
// feed rendering requires a separate Android client update.
exports.adminSendAnnouncement = onCall({
  region: REGION,
  maxInstances: 3,
  timeoutSeconds: 120
}, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!isAnnouncementAdmin(claims)) {
    throw new HttpsError("permission-denied", "Only Super Admin can send platform announcements.");
  }
  await consumeRateLimit("admin-announcement-send", uid, 5, 60 * 60 * 1000);
  const validated = validateAdminAnnouncement(request.data || {});
  if (!validated.ok) throw new HttpsError("invalid-argument", validated.error);
  const { title, body, requestId } = validated.value;
  const announcementRef = db.collection("adminAnnouncements").doc(requestId);
  try {
    await announcementRef.create({
      title, body, audience: "all_registered_devices", status: "sending",
      createdByUid: uid,
      createdByEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
      createdAt: FieldValue.serverTimestamp(),
      deliveryStartedAt: FieldValue.serverTimestamp()
    });
  } catch (error) {
    if (error.code === 6 || error.code === "already-exists") {
      throw new HttpsError("already-exists", "This announcement request has already been submitted.");
    }
    throw error;
  }

  try {
    const tokenSnapshot = await db.collectionGroup("fcmTokens").limit(5001).get();
    const truncated = tokenSnapshot.size > 5000;
    const tokenDocs = tokenSnapshot.docs.slice(0, 5000);
    const successTokens = new Set();
    const staleRefs = [];
    let successCount = 0;
    let failureCount = 0;
    for (let offset = 0; offset < tokenDocs.length; offset += 500) {
      const batchDocs = tokenDocs.slice(offset, offset + 500);
      const tokens = batchDocs.map(doc => doc.id).filter(Boolean);
      if (!tokens.length) continue;
      const result = await getMessaging().sendEachForMulticast({
        tokens,
        notification: { title, body },
        data: {
          type: "admin_announcement",
          announcementId: requestId,
          title,
          body
        },
        android: { priority: "normal", ttl: 24 * 60 * 60 * 1000 }
      });
      successCount += result.successCount;
      failureCount += result.failureCount;
      result.responses.forEach((response, index) => {
        if (response.success) successTokens.add(batchDocs[index].id);
        else if ([
          "messaging/registration-token-not-registered",
          "messaging/invalid-registration-token"
        ].includes(response.error?.code)) staleRefs.push(batchDocs[index].ref);
      });
    }
    for (let i = 0; i < staleRefs.length; i += 450) {
      const batch = db.batch();
      staleRefs.slice(i, i + 450).forEach(ref => batch.delete(ref));
      await batch.commit();
    }
    const status = successCount > 0 ? (truncated || failureCount > 0 ? "partially_sent" : "sent") : "failed";
    await announcementRef.update({
      status, registeredTokensFound: tokenSnapshot.size,
      successCount, failureCount, staleTokensRemoved: staleRefs.length,
      recipientLimitReached: truncated,
      deliveryCompletedAt: FieldValue.serverTimestamp()
    });
    await db.collection("adminAuditLogs").add({
      actorUid: uid,
      actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
      actorRole: claims.adminRole,
      action: "notifications.announcement.send",
      target: requestId,
      reason: "Sent platform push announcement to registered devices",
      outcome: status,
      createdAt: FieldValue.serverTimestamp()
    });
    return {
      announcementId: requestId, status, registeredTokensFound: tokenSnapshot.size,
      successCount, failureCount, recipientLimitReached: truncated
    };
  } catch (error) {
    await announcementRef.update({
      status: "delivery_error",
      deliveryError: String(error?.message || "Push delivery failed").slice(0, 300),
      deliveryCompletedAt: FieldValue.serverTimestamp()
    }).catch(() => {});
    throw new HttpsError("internal", "Announcement delivery could not be completed. Check announcement history before retrying.");
  }
});

exports.adminListAnnouncements = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!isAnnouncementAdmin(claims)) {
    throw new HttpsError("permission-denied", "Only Super Admin can view platform announcements.");
  }
  await consumeRateLimit("admin-announcement-list", uid, 30, 60 * 60 * 1000);
  const snapshot = await db.collection("adminAnnouncements").orderBy("createdAt", "desc").limit(50).get();
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: claims.adminRole,
    action: "notifications.announcements.read",
    target: "adminAnnouncements",
    reason: "Viewed platform push announcement history",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return { announcements: snapshot.docs.map(doc => {
    const d = doc.data();
    return {
      id: doc.id, title: String(d.title || "").slice(0, 80),
      body: String(d.body || "").slice(0, 500),
      audience: String(d.audience || "all_registered_devices"),
      status: String(d.status || "unknown"),
      registeredTokensFound: Number.isSafeInteger(d.registeredTokensFound) ? d.registeredTokensFound : 0,
      successCount: Number.isSafeInteger(d.successCount) ? d.successCount : 0,
      failureCount: Number.isSafeInteger(d.failureCount) ? d.failureCount : 0,
      recipientLimitReached: d.recipientLimitReached === true,
      createdAt: d.createdAt?.toMillis?.() || null,
      deliveryCompletedAt: d.deliveryCompletedAt?.toMillis?.() || null
    };
  }) };
});


// Admin campaign registry only. The Android client currently has no ad-serving
// or impression/click tracking integration; approved status is not a live delivery signal.
exports.adminListAdCampaigns = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canViewCampaigns(claims)) throw new HttpsError("permission-denied", "Only Super Admin or Finance can view campaigns.");
  await consumeRateLimit("admin-ad-campaign-list", uid, 30, 60 * 60 * 1000);
  const snap = await db.collection("adminAdCampaigns").orderBy("createdAt", "desc").limit(100).get();
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: claims.adminRole, action: "ads.campaigns.read", target: "adminAdCampaigns",
    reason: "Viewed campaign registry", outcome: "success", createdAt: FieldValue.serverTimestamp()
  });
  return { campaigns: snap.docs.map(doc => {
    const d = doc.data();
    return {
      id: doc.id, name: String(d.name || "").slice(0, 100),
      advertiser: String(d.advertiser || "").slice(0, 80),
      placement: String(d.placement || "unknown"),
      destinationUrl: String(d.destinationUrl || "").slice(0, 500),
      budgetRupees: Number.isSafeInteger(d.budgetRupees) ? d.budgetRupees : 0,
      startDate: String(d.startDate || ""), endDate: String(d.endDate || ""),
      status: String(d.status || "draft"),
      createdAt: d.createdAt?.toMillis?.() || null,
      updatedAt: d.updatedAt?.toMillis?.() || null,
      createdByUid: String(d.createdByUid || "")
    };
  }) };
});

exports.adminCreateAdCampaign = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canManageCampaigns(claims)) throw new HttpsError("permission-denied", "Only Super Admin can create campaigns.");
  await consumeRateLimit("admin-ad-campaign-create", uid, 20, 60 * 60 * 1000);
  const result = validateCampaign(request.data || {});
  if (!result.ok) throw new HttpsError("invalid-argument", result.error);
  const ref = db.collection("adminAdCampaigns").doc();
  await ref.create({
    ...result.value, status: "draft",
    createdByUid: uid, createdByEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: claims.adminRole, action: "ads.campaign.create", target: ref.id,
    reason: "Created a campaign draft", outcome: "success", createdAt: FieldValue.serverTimestamp()
  });
  return { campaignId: ref.id, status: "draft" };
});

exports.adminSetAdCampaignStatus = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canManageCampaigns(claims)) throw new HttpsError("permission-denied", "Only Super Admin can review campaigns.");
  await consumeRateLimit("admin-ad-campaign-status", uid, 30, 60 * 60 * 1000);
  const id = request.data?.campaignId;
  const status = request.data?.status;
  const reason = typeof request.data?.reason === "string" ? request.data.reason.trim() : "";
  if (typeof id !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(id) || !validateCampaignStatus(status) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a campaign, approved/paused status and a reason (10–500 characters).");
  }
  const ref = db.collection("adminAdCampaigns").doc(id);
  await db.runTransaction(async tx => {
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Campaign not found.");
    const current = snap.data().status || "draft";
    if (current === status) throw new HttpsError("failed-precondition", "Campaign already has this status.");
    tx.update(ref, { status, updatedAt: FieldValue.serverTimestamp(), reviewedByUid: uid, reviewReason: reason });
  });
  await db.collection("adminAuditLogs").add({
    actorUid: uid, actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: claims.adminRole, action: "ads.campaign.status", target: id,
    reason, outcome: status, createdAt: FieldValue.serverTimestamp()
  });
  return { campaignId: id, status };
});


// Aggregate platform analytics from existing Firestore collections.
// Role scopes prevent community, financial and KYC metrics from crossing boundaries.
exports.adminGetPlatformAnalytics = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (!canViewAnalytics(claims)) throw new HttpsError("permission-denied", "Administrator access is required.");
  await consumeRateLimit("admin-platform-analytics", uid, 30, 60 * 60 * 1000);
  const scopes = analyticsScopes(claims.adminRole);
  const result = {
    role: claims.adminRole,
    generatedAt: Date.now(),
    totalUsers: null, totalPosts: null, totalStories: null, liveRooms: null, openReports: null,
    giftTransactions: null, coinOrders: null, marketplaceOrders: null, withdrawalRequests: null, pendingKyc: null
  };
  const count = async (collection, query) => {
    let ref = db.collection(collection);
    if (query) ref = ref.where(query.field, query.op, query.value);
    const snapshot = await ref.count().get();
    return snapshot.data().count;
  };
  const tasks = [];
  if (scopes.community) {
    tasks.push(
      count("users").then(v => result.totalUsers = v),
      count("posts").then(v => result.totalPosts = v),
      count("stories").then(v => result.totalStories = v),
      count("liveArenaRooms", {field:"status",op:"==",value:"live"}).then(v => result.liveRooms = v),
      Promise.all([
        count("userReports", {field:"status",op:"==",value:"open"}),
        count("liveArenaReports", {field:"status",op:"==",value:"open"})
      ]).then(([a,b]) => result.openReports = a+b)
    );
  }
  if (scopes.finance) {
    tasks.push(
      count("liveArenaGiftTransactions").then(v => result.giftTransactions = v),
      count("liveArenaCoinOrders").then(v => result.coinOrders = v),
      count("marketplaceOrders").then(v => result.marketplaceOrders = v),
      count("creatorWithdrawalRequests").then(v => result.withdrawalRequests = v)
    );
  }
  if (scopes.kyc) {
    tasks.push(count("creatorKycCases", {field:"status",op:"==",value:"pending"}).then(v => result.pendingKyc = v));
  }
  await Promise.all(tasks);
  await db.collection("adminAuditLogs").add({
    actorUid: uid,
    actorEmail: typeof claims.email === "string" ? claims.email.slice(0, 254) : null,
    actorRole: claims.adminRole,
    action: "analytics.platform.read",
    target: "platform",
    reason: "Viewed role-scoped platform analytics",
    outcome: "success",
    createdAt: FieldValue.serverTimestamp()
  });
  return result;
});


// Creator-facing KYC and withdrawal submission endpoints. All private records and
// wallet holds are written through authenticated server-side transactions.
Object.assign(exports, registerCreatorPayoutSubmissions({
  onCall, HttpsError, db, FieldValue, consumeRateLimit, getStorage
}));
