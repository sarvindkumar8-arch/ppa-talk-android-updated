// Dormant Live Arena Coin Razorpay functions.
// Kept separate from the default Functions entry point until merchant onboarding
// is complete. Do not require this module from index.js before credentials exist.
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp, getApps } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { createHash } = require("node:crypto");
const { verifyPaymentSignature } = require("./marketplace-payments");
if (getApps().length === 0) initializeApp();
const db = getFirestore();
const REGION = "asia-south1";
const RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
const RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");

async function consumeRateLimit(scope, identity, limit, windowMs) {
  const bucket = Math.floor(Date.now() / windowMs);
  const id = createHash("sha256").update(scope + ":" + identity).digest("hex");
  const ref = db.collection("serverRateLimits").doc(id);
  const now = Date.now();
  await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const previous = snapshot.exists ? snapshot.data() : {};
    const count = Number(previous.windowStart || 0) === bucket ? Number(previous.count || 0) + 1 : 1;
    if (count > limit) throw new HttpsError("resource-exhausted", "Too many requests. Please wait and try again.");
    tx.set(ref, { scope, windowStart: bucket, count, updatedAt: FieldValue.serverTimestamp(), expiresAt: new Date(now + Math.max(windowMs * 2, 60 * 60 * 1000)) });
  });
}

RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
  RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");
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
  // Live Arena Coin purchases remain TEST-MODE ONLY until Razorpay onboarding is active.
  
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
