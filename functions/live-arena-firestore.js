"use strict";

const { createHash } = require("node:crypto");
const { defineSecret } = require("firebase-functions/params");
const { RoomServiceClient } = require("livekit-server-sdk");
const { calculateWithdrawalQuote, calculateAgeFromDateOfBirth, validateKycSubmission, validatePayoutDestination } = require("./admin-payout-workflows");
const LIVEKIT_API_KEY = defineSecret("LIVEKIT_API_KEY");
const LIVEKIT_API_SECRET = defineSecret("LIVEKIT_API_SECRET");
const LIVEKIT_URL = defineSecret("LIVEKIT_URL");

const MAX_BALANCE = Number.MAX_SAFE_INTEGER;
const normalizeLiveChatText = (value) => String(value || "")
  .normalize("NFKD").toLocaleLowerCase("en")
  .replace(/[\u0300-\u036f]/g, "")
  .replace(/[0134578@$]/g, (c) => ({ "0":"o", "1":"i", "3":"e", "4":"u", "5":"s", "7":"t", "8":"b", "@":"a", "$":"s" }[c] || c))
  .replace(/[^\p{L}\p{M}]/gu, "");
const LIVE_CHAT_BLOCKED_WORDS = ["fuck", "shit", "bitch", "asshole", "motherfucker", "भोसड़ी", "भोसड़ीके", "चूतिया", "मादरचोद", "बहनचोद", "गांड", "हरामी", "mierda", "puta", "puto", "cono", "joder", "merde", "connard", "scheisse", "arschloch"];
const isLiveChatTextAllowed = (value) => {
  const normalized = normalizeLiveChatText(value);
  return !LIVE_CHAT_BLOCKED_WORDS.some((word) => normalized.includes(word));
};
const CREATOR_SHARE_BPS = 7000; // All eligible Live Arena earnings: 70% creator, 30% platform.
function isLiveArenaGiftSenderAuthorized({ senderUid, senderHasActiveAccess, isBattleRoom, battleHostAUid, battleHostBUid }) {
  if (senderHasActiveAccess === true) return true;
  return isBattleRoom === true && [battleHostAUid, battleHostBUid].includes(senderUid);
}

function isLiveArenaViewerSessionActive(accessData) {
  // Older access records predate activeInRoom and represent an active session.
  return !accessData || accessData.activeInRoom !== false;
}

function isValidLiveArenaProfileAge(age) {
  return Number.isSafeInteger(age) && age >= 1 && age <= 120;
}

function safePositiveInt(value, label, max = 999999) {
  if (!Number.isSafeInteger(value) || value <= 0 || value > max) {
    throw new TypeError(label + " is invalid.");
  }
  return value;
}

function isValidLiveArenaGiftQuantity(quantity) {
  return Number.isSafeInteger(quantity) && quantity >= 1 && quantity <= 1000;
}

function calculateGiftEconomics(coinPrice, quantity) {
  safePositiveInt(coinPrice, "Gift coin price");
  if (!isValidLiveArenaGiftQuantity(quantity)) throw new TypeError("Gift quantity is invalid.");
  const coins = coinPrice * quantity;
  if (!Number.isSafeInteger(coins)) throw new TypeError("Gift total is too large.");
  const diamonds = Math.floor((coins * CREATOR_SHARE_BPS) / 10000);
  return { coins, diamonds };
}

function calculateWinner(scoreA, scoreB) {
  const a = safePositiveInt(scoreA, "Score", MAX_BALANCE);
  const b = safePositiveInt(scoreB, "Score", MAX_BALANCE);
  return a > b ? "hostA" : b > a ? "hostB" : null;
}

function buildLiveArenaTaskArchive(task, endedAt, endedReason) {
  if (!task || !["active", "completed"].includes(task.status)) return null;
  const wasActive = task.status === "active";
  return {
    ...task,
    status: wasActive ? "ended" : "completed",
    endedAt: task.endedAt || task.completedAt || endedAt,
    ...(wasActive ? { endedReason } : {})
  };
}

function calculateCreatorRoomAnalytics(rooms, nowMs = Date.now()) {
  const cutoff = nowMs - 7 * 24 * 60 * 60 * 1000;
  const toMillis = (value) => value && typeof value.toMillis === "function" ? value.toMillis() :
    value instanceof Date ? value.getTime() : Number(value) || 0;
  let liveSessionsAllTime = 0;
  let liveSessions7d = 0;
  let liveMinutesAllTime = 0;
  let liveMinutes7d = 0;
  for (const room of rooms) {
    liveSessionsAllTime += 1;
    const startedAt = toMillis(room.createdAt);
    const endedAt = toMillis(room.endedAt);
    if (startedAt > 0 && startedAt >= cutoff && startedAt <= nowMs) liveSessions7d += 1;
    if (startedAt > 0) {
      const durationMinutes = Math.floor(Math.max(0, (endedAt > 0 ? endedAt : nowMs) - startedAt) / 60000);
      liveMinutesAllTime += durationMinutes;
      if (startedAt >= cutoff) liveMinutes7d += durationMinutes;
    }
  }
  return { liveSessionsAllTime, liveSessions7d, liveMinutesAllTime, liveMinutes7d };
}

function requestId(uid, idemKey) {
  return createHash("sha256").update(uid + ":" + idemKey).digest("hex");
}

module.exports = function createLiveArenaFunctions({ onCall, HttpsError, db, FieldValue, consumeRateLimit, REGION }) {
  const fail = (code, message) => { throw new HttpsError(code, message); };
  const requireUid = (request) => {
    const uid = request.auth && request.auth.uid;
    if (!uid) fail("unauthenticated", "Sign in to use Live Arena.");
    return uid;
  };
  const walletRef = (uid) => db.collection("liveArenaWallets").doc(uid);
  const liveUserRef = (uid) => db.collection("liveArenaUsers").doc(uid);
  const makeLiveArenaId = (uid) => "PPA" + createHash("sha256").update("live-arena:" + uid).digest("hex").slice(0, 8).toUpperCase();
  const requireLiveUser = async (uid) => {
    const ref = liveUserRef(uid);
    const snap = await ref.get();
    if (!snap.exists || snap.get("status") !== "active") fail("failed-precondition", "Complete your Live Arena profile first.");
    const profile = snap.data();
    if (typeof profile.liveId !== "string" || !/^PPA[0-9A-F]{8}$/.test(profile.liveId)) {
      profile.liveId = makeLiveArenaId(uid);
      await ref.set({ liveId: profile.liveId, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    }
    return profile;
  };
  const roomRef = (roomId) => db.collection("liveArenaRooms").doc(roomId);
  const ledgerCollection = db.collection("liveArenaWalletLedger");

  const registerLiveArenaUser = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-register", uid, 5, 60 * 60 * 1000);
    const data = request.data || {};
    const name = typeof data.name === "string" ? data.name.trim() : "";
    const gender = data.gender;
    const profilePhotoUrl = typeof data.profilePhotoUrl === "string" ? data.profilePhotoUrl.trim() : "";
    if (name.length < 2 || name.length > 60) fail("invalid-argument", "Name must be 2 to 60 characters.");
    if (!["male", "female", "other"].includes(gender)) fail("invalid-argument", "Choose a valid gender.");
    if (profilePhotoUrl && (!/^https:\/\//i.test(profilePhotoUrl) || profilePhotoUrl.length > 4096)) fail("invalid-argument", "Profile photo URL is invalid.");
    const ref = liveUserRef(uid);
    await db.runTransaction(async (tx) => {
      const existing = await tx.get(ref);
      if (existing.exists && existing.get("status") === "active") {
        fail("already-exists", "Your Live Arena profile is already registered.");
      }
      tx.set(ref, { uid, name, gender, profilePhotoUrl, liveId: makeLiveArenaId(uid), status: "active",
        createdAt: existing.exists ? existing.get("createdAt") : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    });
    return { registered: true, uid };
  });

  const getLiveArenaUserProfile = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-profile-read", uid, 60, 60 * 60 * 1000);
    const snap = await liveUserRef(uid).get();
    if (!snap.exists || snap.get("status") !== "active") return { registered: false, profile: snap.exists ? snap.data() : null };
    const profile = await requireLiveUser(uid);
    return { registered: true, profile };
  });

  const getLiveArenaWallet = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-wallet-read", uid, 120, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const snap = await walletRef(uid).get();
    const data = snap.exists ? snap.data() : {};
    return {
      coins: Number.isSafeInteger(data.coinBalance) ? data.coinBalance : 0,
      diamonds: Number.isSafeInteger(data.diamondBalance) ? data.diamondBalance : 0,
      paymentMode: "disabled_until_razorpay_account",
      payoutsEnabled: false
    };
  });

  const listLiveArenaWalletTransactions = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-wallet-history", uid, 60, 60 * 60 * 1000);
    const snap = await ledgerCollection.where("uid", "==", uid)
      .orderBy("createdAt", "desc").limit(30).get();
    const transactions = snap.docs.map((doc) => {
      const data = doc.data();
      const createdAt = data.createdAt && typeof data.createdAt.toDate === "function"
        ? data.createdAt.toDate().toISOString() : null;
      return {
        transactionId: doc.id,
        type: typeof data.type === "string" ? data.type : "wallet_update",
        currency: typeof data.currency === "string" ? data.currency : "",
        delta: Number.isSafeInteger(data.delta) ? data.delta : 0,
        balanceAfter: Number.isSafeInteger(data.balanceAfter) ? data.balanceAfter : 0,
        createdAt
      };
    }).sort((a, b) => (b.createdAt || "").localeCompare(a.createdAt || "")).slice(0, 30);
    return { transactions };
  });

  const getLiveArenaGiftCatalog = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-gift-catalog", uid, 60, 60 * 60 * 1000);
    await requireLiveUser(uid);

    const giftsRef = db.collection("liveArenaGifts");
    const existing = await giftsRef.limit(1).get();
    if (existing.empty) {
      const defaults = [
        { id: "rose", name: "Rose", coinPrice: 1 },
        { id: "lolly", name: "Lolly", coinPrice: 3 },
        { id: "choco", name: "Choco", coinPrice: 5 },
        { id: "heart", name: "Heart", coinPrice: 10 },
        { id: "star", name: "Star", coinPrice: 15 },
        { id: "cake", name: "Cake", coinPrice: 29 },
        { id: "teddy", name: "Teddy", coinPrice: 49 },
        { id: "crown", name: "Crown", coinPrice: 99 },
        { id: "champion", name: "Champion", coinPrice: 499 },
        { id: "diamond", name: "Diamond", coinPrice: 999 }
      ];
      const batch = db.batch();
      defaults.forEach((gift) => {
        const { id, ...data } = gift;
        batch.set(giftsRef.doc(id), { ...data, active: true, createdAt: FieldValue.serverTimestamp() });
      });
      await batch.commit();
    }

    const snap = await giftsRef.where("active", "==", true).limit(100).get();
    return { gifts: snap.docs.map((doc) => {
      const d = doc.data();
      return { giftId: doc.id, name: String(d.name || "Gift").slice(0, 60),
        coinPrice: Number.isSafeInteger(d.coinPrice) ? d.coinPrice : 0,
        iconUrl: typeof d.iconUrl === "string" ? d.iconUrl : null };
    }).filter((gift) => gift.coinPrice > 0)
      .sort((a, b) => a.coinPrice - b.coinPrice) };
  });

  const createLiveArenaBattle = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-create-battle", uid, 10, 60 * 60 * 1000);
    const opponentLiveId = typeof (request.data && request.data.opponentLiveId) === "string"
      ? request.data.opponentLiveId.trim().toUpperCase() : "";
    const topic = typeof (request.data && request.data.topic) === "string" ? request.data.topic.trim().slice(0, 160) : "";
    const mode = request.data && request.data.mode === "debate" ? "debate" : "battle";
    if (!/^PPA[0-9A-F]{8}$/.test(opponentLiveId)) fail("invalid-argument", "Enter a valid PPA Live ID.");
    if (!topic) fail("invalid-argument", "Enter a debate or battle topic.");
    const opponentQuery = await db.collection("liveArenaUsers").where("liveId", "==", opponentLiveId).limit(2).get();
    if (opponentQuery.size !== 1) fail("not-found", "No unique active creator was found for this PPA Live ID.");
    const opponentUid = opponentQuery.docs[0].id;
    if (opponentUid === uid) fail("invalid-argument", "You cannot invite yourself.");
    await requireLiveUser(opponentUid);
    const ref = db.collection("liveArenaBattles").doc();
    await ref.create({
      hostAUid: uid, hostBUid: opponentUid, topic, mode, status: "pending",
      invitedUid: opponentUid, invitedBy: uid,
      scoreA: 0, scoreB: 0, durationSeconds: mode === "debate" ? 300 : 600,
      currentTurnUid: mode === "debate" ? uid : null, turnNumber: mode === "debate" ? 1 : 0,
      expiresAt: new Date(Date.now() + 10 * 60 * 1000),
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
    });
    return { battleId: ref.id, status: "pending", opponentUid };
  });

  const startLiveArenaBattle = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    const hostProfile = await requireLiveUser(uid);
    const battleId = request.data && request.data.battleId;
    if (typeof battleId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(battleId)) fail("invalid-argument", "Invalid battle.");
    const ref = db.collection("liveArenaBattles").doc(battleId);
    const first = await ref.get();
    if (!first.exists) fail("not-found", "Battle not found.");
    const initial = first.data();
    if (initial.hostAUid !== uid) fail("permission-denied", "Only the creator who sent the invitation can start this battle.");
    if (initial.status === "live" && typeof initial.roomId === "string") return { battleId, status: "live", roomId: initial.roomId };
    if (initial.status !== "accepted") fail("failed-precondition", "The opponent must accept this invitation before the battle starts.");
    const opponentProfile = await requireLiveUser(initial.hostBUid);
    const liveRoomRef = db.collection("liveArenaRooms").doc();
    const guestRef = liveRoomRef.collection("guests").doc(initial.hostBUid);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) fail("not-found", "Battle not found.");
      const b = snap.data();
      if (b.hostAUid !== uid) fail("permission-denied", "Only the invitation creator can start this battle.");
      if (b.status === "live" && typeof b.roomId === "string") return { battleId, status: "live", roomId: b.roomId };
      if (b.status !== "accepted") fail("failed-precondition", "The opponent must accept this invitation before the battle starts.");
      if (b.expiresAt && typeof b.expiresAt.toMillis === "function" && b.expiresAt.toMillis() <= Date.now()) {
        fail("deadline-exceeded", "This battle invitation has expired.");
      }
      tx.create(liveRoomRef, {
        hostUid: uid, hostName: String(hostProfile.name || "Live Creator").slice(0, 60),
        hostPhotoUrl: String(hostProfile.profilePhotoUrl || ""), title: ("Battle: " + String(b.topic || "Live debate")).slice(0, 100),
        visibility: "public", entryCoins: 0, status: "live", viewerCount: 1,
        battleId, isBattleRoom: true, battleMode: b.mode === "debate" ? "debate" : "battle",
        battleHostAUid: b.hostAUid, battleHostBUid: b.hostBUid,
        createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
      });
      tx.create(guestRef, {
        uid: b.hostBUid, displayName: String(opponentProfile.name || "Live Creator").slice(0, 60),
        status: "accepted", invitedBy: uid, acceptedAt: FieldValue.serverTimestamp(),
        isBattleParticipant: true, createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
      });
      tx.update(ref, {
        status: "live", roomId: liveRoomRef.id, startedAt: FieldValue.serverTimestamp(),
        ...(b.mode === "debate" ? {
          currentTurnUid: b.hostAUid, turnNumber: 1,
          turnStartedAt: FieldValue.serverTimestamp(), turnEndsAt: new Date(Date.now() + 60 * 1000)
        } : {}),
        updatedAt: FieldValue.serverTimestamp()
      });
      return { battleId, status: "live", roomId: liveRoomRef.id };
    });
  });

  const listLiveArenaBattles = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-list-battles", uid, 1200, 60 * 60 * 1000);
    const [incoming, outgoing] = await Promise.all([
      db.collection("liveArenaBattles").where("hostBUid", "==", uid).limit(50).get(),
      db.collection("liveArenaBattles").where("hostAUid", "==", uid).limit(50).get()
    ]);
    const byId = new Map();
    [...incoming.docs, ...outgoing.docs].forEach((doc) => {
      const b = doc.data();
      byId.set(doc.id, {
        battleId: doc.id, hostAUid: b.hostAUid, hostBUid: b.hostBUid,
        invitedUid: b.invitedUid || b.hostBUid, topic: String(b.topic || "").slice(0, 160),
        mode: b.mode === "debate" ? "debate" : "battle",
        currentTurnUid: typeof b.currentTurnUid === "string" ? b.currentTurnUid : "",
        turnNumber: Number.isSafeInteger(b.turnNumber) ? b.turnNumber : 0,
        turnEndsAt: b.turnEndsAt && typeof b.turnEndsAt.toMillis === "function" ? b.turnEndsAt.toMillis() : null,
        status: String(b.status || "unknown"),
        createdAt: b.createdAt && typeof b.createdAt.toMillis === "function" ? b.createdAt.toMillis() : 0,
        endedAt: b.endedAt && typeof b.endedAt.toMillis === "function" ? b.endedAt.toMillis() : null,
        expiresAt: b.expiresAt && typeof b.expiresAt.toMillis === "function" ? b.expiresAt.toMillis() : null,
        winnerUid: typeof b.winnerUid === "string" ? b.winnerUid : null,
        scoreA: Number.isSafeInteger(b.scoreA) ? b.scoreA : 0,
        scoreB: Number.isSafeInteger(b.scoreB) ? b.scoreB : 0,
        roomId: typeof b.roomId === "string" ? b.roomId : ""
      });
    });
    return { battles: [...byId.values()].sort((a, b) => b.createdAt - a.createdAt).slice(0, 50) };
  });

  const respondToLiveArenaBattle = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-battle-response", uid, 20, 60 * 60 * 1000);
    const battleId = request.data && request.data.battleId;
    const response = request.data && request.data.response;
    if (typeof battleId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(battleId) ||
        !["accept", "reject"].includes(response)) fail("invalid-argument", "Invalid battle response.");
    const ref = db.collection("liveArenaBattles").doc(battleId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) fail("not-found", "Battle invitation not found.");
      const battle = snap.data();
      if (battle.hostBUid !== uid || battle.invitedUid !== uid) {
        fail("permission-denied", "Only the invited opponent can respond to this battle.");
      }
      if (battle.status !== "pending") fail("failed-precondition", "This invitation is no longer waiting for a response.");
      if (battle.expiresAt && typeof battle.expiresAt.toMillis === "function" && battle.expiresAt.toMillis() <= Date.now()) {
        tx.update(ref, { status: "expired", respondedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
        return { battleId, status: "expired" };
      }
      const status = response === "accept" ? "accepted" : "rejected";
      tx.update(ref, { status, respondedAt: FieldValue.serverTimestamp(), respondedBy: uid,
        updatedAt: FieldValue.serverTimestamp() });
      return { battleId, status };
    });
  });

  const passLiveArenaDebateTurn = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const battleId = request.data && request.data.battleId;
    const expectedTurnNumber = request.data && request.data.expectedTurnNumber;
    if (typeof battleId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(battleId) ||
        !Number.isSafeInteger(expectedTurnNumber) || expectedTurnNumber < 1) {
      fail("invalid-argument", "Invalid debate turn request.");
    }
    const ref = db.collection("liveArenaBattles").doc(battleId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) fail("not-found", "Debate not found.");
      const debate = snap.data();
      if (debate.mode !== "debate" || debate.status !== "live") fail("failed-precondition", "This debate is not live.");
      if (![debate.hostAUid, debate.hostBUid].includes(uid)) fail("permission-denied", "Only a debate participant can pass the turn.");
      const now = Date.now();
      const deadline = debate.turnEndsAt && typeof debate.turnEndsAt.toMillis === "function"
        ? debate.turnEndsAt.toMillis() : 0;
      const currentTurnNumber = Number.isSafeInteger(debate.turnNumber) ? debate.turnNumber : 0;
      // Both clients may attempt the automatic timeout transition. A stale request
      // returns the already-advanced turn instead of advancing it a second time.
      if (expectedTurnNumber !== currentTurnNumber) {
        return { success: true, stale: true, currentTurnUid: debate.currentTurnUid || "",
          turnNumber: currentTurnNumber, turnEndsAt: deadline };
      }
      if (debate.currentTurnUid !== uid && deadline > now) {
        fail("failed-precondition", "Wait for the current speaker's turn to finish.");
      }
      const nextUid = debate.currentTurnUid === debate.hostAUid ? debate.hostBUid : debate.hostAUid;
      const turnNumber = currentTurnNumber + 1;
      const turnEndsAt = new Date(now + 60 * 1000);
      tx.update(ref, {
        currentTurnUid: nextUid, turnNumber,
        turnStartedAt: FieldValue.serverTimestamp(), turnEndsAt,
        updatedAt: FieldValue.serverTimestamp()
      });
      return { success: true, currentTurnUid: nextUid, turnNumber, turnEndsAt: turnEndsAt.getTime() };
    });
  });

  const endLiveArenaBattle = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10,
    secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL] }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const battleId = request.data && request.data.battleId;
    if (typeof battleId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(battleId)) fail("invalid-argument", "Invalid battle.");
    const ref = db.collection("liveArenaBattles").doc(battleId);
    const result = await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) fail("not-found", "Battle not found.");
      const b = snap.data();
      if (![b.hostAUid, b.hostBUid].includes(uid)) fail("permission-denied", "Only a battle host can end it.");
      if (b.status === "ended") return { battleId, status: "ended", winnerUid: b.winnerUid || null,
        roomId: b.roomId || null, scoreA: b.scoreA || 0, scoreB: b.scoreB || 0 };
      if (b.status !== "live") fail("failed-precondition", "Battle is not live.");
      const scoreA = Number.isSafeInteger(b.scoreA) && b.scoreA >= 0 ? b.scoreA : 0;
      const scoreB = Number.isSafeInteger(b.scoreB) && b.scoreB >= 0 ? b.scoreB : 0;
      const winnerUid = scoreA > scoreB ? b.hostAUid : scoreB > scoreA ? b.hostBUid : null;
      tx.update(ref, { status: "ended", winnerUid, endedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      return { battleId, status: "ended", winnerUid, scoreA, scoreB, roomId: b.roomId || null };
    });

    // Ending a battle from either creator's control must also close its shared LiveKit room.
    if (result.roomId && /^[A-Za-z0-9_-]{1,150}$/.test(result.roomId)) {
      const liveRoomRef = roomRef(result.roomId);
      await db.runTransaction(async (tx) => {
        const liveRoomSnap = await tx.get(liveRoomRef);
        if (!liveRoomSnap.exists || liveRoomSnap.get("status") !== "live") return;
        const endedAt = FieldValue.serverTimestamp();
        const archivedTask = buildLiveArenaTaskArchive(
          liveRoomSnap.get("activeTask"), endedAt, "battle_ended"
        );
        if (archivedTask) {
          const taskId = archivedTask.taskId || db.collection("liveArenaTaskIds").doc().id;
          tx.set(liveRoomRef.collection("taskHistory").doc(taskId), archivedTask, { merge: true });
        }
        tx.update(liveRoomRef, { status: "ended", viewerCount: 0, endedAt,
          endedByBattle: true, updatedAt: FieldValue.serverTimestamp() });
      });
      const accessSnap = await db.collection("liveArenaRoomAccess").where("roomId", "==", result.roomId).get();
      const activeSessions = accessSnap.docs.filter((doc) => doc.get("activeInRoom") !== false);
      for (let offset = 0; offset < activeSessions.length; offset += 400) {
        const batch = db.batch();
        activeSessions.slice(offset, offset + 400).forEach((doc) => batch.update(doc.ref, {
          activeInRoom: false, revokedReason: "battle_ended", leftAt: FieldValue.serverTimestamp()
        }));
        await batch.commit();
      }
      const apiKey = LIVEKIT_API_KEY.value();
      const apiSecret = LIVEKIT_API_SECRET.value();
      const serverUrl = LIVEKIT_URL.value();
      if (activeSessions.length && apiKey && apiSecret && serverUrl && serverUrl.startsWith("wss://")) {
        const roomService = new RoomServiceClient("https://" + serverUrl.slice("wss://".length), apiKey, apiSecret);
        for (let offset = 0; offset < activeSessions.length; offset += 25) {
          await Promise.allSettled(activeSessions.slice(offset, offset + 25).map(async (doc) => {
            const participantUid = doc.get("uid");
            if (typeof participantUid !== "string" || !participantUid) throw new Error("Invalid participant identity");
            await roomService.removeParticipant("live_arena_" + result.roomId, participantUid);
          }));
        }
      }
    }
    return result;
  });

  const sendLiveArenaGift = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const senderUid = requireUid(request);
    await requireLiveUser(senderUid);
    await consumeRateLimit("live-arena-send-gift", senderUid, 60, 60 * 60 * 1000);
    const data = request.data || {};
    const receiverUid = data.receiverUid;
    const giftId = data.giftId;
    const idemKey = data.idempotencyKey;
    const quantity = data.quantity === undefined ? 1 : data.quantity;
    const battleId = data.battleId || null;
    const roomId = data.roomId || null;
    if (typeof receiverUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(receiverUid) || receiverUid === senderUid) {
      fail("invalid-argument", "Choose a valid gift recipient.");
    }
    if (typeof giftId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(giftId)) fail("invalid-argument", "Invalid gift.");
    if (typeof idemKey !== "string" || !/^[A-Za-z0-9_-]{12,100}$/.test(idemKey)) fail("invalid-argument", "A unique idempotency key is required.");
    if (!isValidLiveArenaGiftQuantity(quantity)) fail("invalid-argument", "Gift quantity must be between 1 and 1000.");
    if (battleId !== null && (typeof battleId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(battleId))) fail("invalid-argument", "Invalid battle.");
    if (roomId !== null && (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId))) fail("invalid-argument", "Invalid Live room.");
    await requireLiveUser(receiverUid);
    const giftRef = db.collection("liveArenaGifts").doc(giftId);
    const senderRef = walletRef(senderUid);
    const receiverRef = walletRef(receiverUid);
    const battleRef = battleId ? db.collection("liveArenaBattles").doc(battleId) : null;
    const liveRoomRef = roomId ? roomRef(roomId) : null;
    const dedupeRef = db.collection("liveArenaGiftRequests").doc(requestId(senderUid, idemKey));
    const senderLedgerRef = ledgerCollection.doc();
    const receiverLedgerRef = ledgerCollection.doc();
    const giftTxRef = db.collection("liveArenaGiftTransactions").doc();
    return db.runTransaction(async (tx) => {
      const duplicate = await tx.get(dedupeRef);
      if (duplicate.exists) return { duplicate: true, giftTransactionId: duplicate.get("giftTransactionId") };
      const giftSnap = await tx.get(giftRef);
      const senderSnap = await tx.get(senderRef);
      const receiverSnap = await tx.get(receiverRef);
      const battleSnap = battleRef ? await tx.get(battleRef) : null;
      const liveRoomSnap = liveRoomRef ? await tx.get(liveRoomRef) : null;
      const senderAccessSnap = liveRoomRef
        ? await tx.get(db.collection("liveArenaRoomAccess").doc(requestId(senderUid, roomId))) : null;
      if (!giftSnap.exists || giftSnap.get("active") !== true) fail("not-found", "Gift is not available.");
      if (liveRoomRef) {
        const isBattleRoom = Boolean(battleRef && liveRoomSnap.exists &&
          liveRoomSnap.get("battleId") === battleId && battleSnap.exists);
        const roomIsBattle = isBattleRoom &&
          [battleSnap.get("hostAUid"), battleSnap.get("hostBUid")].includes(receiverUid);
        const senderHasActiveAccess = senderAccessSnap && senderAccessSnap.exists &&
          isLiveArenaViewerSessionActive(senderAccessSnap.data());
        const senderIsAuthorized = isLiveArenaGiftSenderAuthorized({
          senderUid, senderHasActiveAccess, isBattleRoom,
          battleHostAUid: battleSnap && battleSnap.exists ? battleSnap.get("hostAUid") : "",
          battleHostBUid: battleSnap && battleSnap.exists ? battleSnap.get("hostBUid") : ""
        });
        if (!liveRoomSnap.exists || liveRoomSnap.get("status") !== "live") {
          fail("failed-precondition", "Gifts can only be sent in an active Live.");
        }
        if (!senderIsAuthorized) {
          fail("permission-denied", "Join this Live before sending a gift.");
        }
        if (liveRoomSnap.get("hostUid") !== receiverUid && !roomIsBattle) {
          fail("failed-precondition", "Gift recipient must be the creator or an authorized battle participant in this active Live.");
        }
      }
      if (battleRef && (!battleSnap.exists || battleSnap.get("status") !== "live" ||
          ![battleSnap.get("hostAUid"), battleSnap.get("hostBUid")].includes(receiverUid))) {
        fail("failed-precondition", "Recipient must be a host in an active battle.");
      }
      const coinPrice = giftSnap.get("coinPrice");
      let economics;
      try { economics = calculateGiftEconomics(coinPrice, quantity); } catch (_) { fail("failed-precondition", "Gift price or quantity is invalid."); }
      const sender = senderSnap.exists ? senderSnap.data() : {};
      const receiver = receiverSnap.exists ? receiverSnap.data() : {};
      const coinsBefore = Number.isSafeInteger(sender.coinBalance) && sender.coinBalance >= 0 ? sender.coinBalance : 0;
      const diamondsBefore = Number.isSafeInteger(receiver.diamondBalance) && receiver.diamondBalance >= 0 ? receiver.diamondBalance : 0;
      if (coinsBefore < economics.coins) fail("failed-precondition", "Not enough coins. Coin top-up is unavailable until Razorpay onboarding.");
      const coinsAfter = coinsBefore - economics.coins;
      const diamondsAfter = diamondsBefore + economics.diamonds;
      if (!Number.isSafeInteger(diamondsAfter) || diamondsAfter > MAX_BALANCE) fail("resource-exhausted", "Wallet balance limit reached.");
      const common = { giftId, giftName: String(giftSnap.get("name") || "Virtual gift").slice(0, 60),
        quantity, coins: economics.coins, diamonds: economics.diamonds,
        senderUid, receiverUid, battleId, roomId, createdAt: FieldValue.serverTimestamp() };
      tx.set(senderRef, { coinBalance: coinsAfter, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.set(receiverRef, { diamondBalance: diamondsAfter, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(giftTxRef, common);
      tx.create(dedupeRef, { giftTransactionId: giftTxRef.id, createdAt: FieldValue.serverTimestamp() });
      tx.create(senderLedgerRef, { uid: senderUid, currency: "coin", delta: -economics.coins,
        balanceAfter: coinsAfter, type: "gift_sent", referenceId: giftTxRef.id, createdAt: FieldValue.serverTimestamp() });
      tx.create(receiverLedgerRef, { uid: receiverUid, currency: "diamond", delta: economics.diamonds,
        balanceAfter: diamondsAfter, type: "gift_received", referenceId: giftTxRef.id, createdAt: FieldValue.serverTimestamp() });
      if (battleRef) {
        const b = battleSnap.data();
        const scoreField = receiverUid === b.hostAUid ? "scoreA" : "scoreB";
        const score = Number.isSafeInteger(b[scoreField]) && b[scoreField] >= 0 ? b[scoreField] : 0;
        if (!Number.isSafeInteger(score + economics.coins)) fail("resource-exhausted", "Battle score limit reached.");
        tx.update(battleRef, { [scoreField]: score + economics.coins, updatedAt: FieldValue.serverTimestamp() });
      }
      if (liveRoomRef) {
        const room = liveRoomSnap.data();
        const task = room.activeTask;
        if (task && task.status === "active") {
          const target = Number.isSafeInteger(task.targetCoins) && task.targetCoins > 0 ? task.targetCoins : 0;
          const current = Number.isSafeInteger(task.progressCoins) && task.progressCoins >= 0 ? task.progressCoins : 0;
          if (target > 0) {
            const progressCoins = Math.min(target, current + economics.coins);
            tx.update(liveRoomRef, {
              "activeTask.progressCoins": progressCoins,
              "activeTask.status": progressCoins >= target ? "completed" : "active",
              ...(progressCoins >= target ? { "activeTask.completedAt": FieldValue.serverTimestamp() } : {}),
              updatedAt: FieldValue.serverTimestamp()
            });
            if (progressCoins >= target) {
              const historyRef = liveRoomRef.collection("taskHistory").doc(task.taskId || giftTxRef.id);
              const completedAt = FieldValue.serverTimestamp();
              tx.set(historyRef, { ...task, progressCoins, status: "completed",
                completedAt, endedAt: completedAt, endedReason: "target_reached",
                completedByGiftTransactionId: giftTxRef.id }, { merge: true });
            }
          }
        }
      }
      return { duplicate: false, giftTransactionId: giftTxRef.id, coinsSpent: economics.coins,
        diamondsEarned: economics.diamonds, coinsLeft: coinsAfter };
    });
  });

  const listLiveArenaRoomGiftActivity = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-gift-activity", uid, 1200, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    const battleId = room.get("battleId");
    const battle = typeof battleId === "string" ? await db.collection("liveArenaBattles").doc(battleId).get() : null;
    const battleHost = battle && battle.exists && [battle.get("hostAUid"), battle.get("hostBUid")].includes(uid);
    const access = await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
    const activeViewer = access.exists && isLiveArenaViewerSessionActive(access.data());
    if (room.get("hostUid") !== uid && !battleHost && !activeViewer) fail("permission-denied", "Join this Live to view gift activity.");
    const snap = await db.collection("liveArenaGiftTransactions").where("roomId", "==", roomId).limit(50).get();
    const entries = snap.docs.map((doc) => ({ id: doc.id, ...doc.data() }))
      .sort((x, y) => {
        const xt = x.createdAt && typeof x.createdAt.toMillis === "function" ? x.createdAt.toMillis() : 0;
        const yt = y.createdAt && typeof y.createdAt.toMillis === "function" ? y.createdAt.toMillis() : 0;
        return yt - xt;
      }).slice(0, 20);
    const users = await Promise.all([...new Set(entries.flatMap((entry) => [entry.senderUid, entry.receiverUid]))]
      .map(async (userUid) => {
        const profile = await liveUserRef(userUid).get();
        return [userUid, String(profile.get("name") || "Live creator").slice(0, 60)];
      }));
    const names = Object.fromEntries(users);
    return { activity: entries.map((entry) => ({
      transactionId: entry.id, giftName: String(entry.giftName || "Virtual gift"),
      quantity: Number.isSafeInteger(entry.quantity) ? entry.quantity : 1,
      coins: Number.isSafeInteger(entry.coins) ? entry.coins : 0,
      senderName: names[entry.senderUid] || "Viewer",
      receiverName: names[entry.receiverUid] || "Creator",
      createdAt: entry.createdAt && typeof entry.createdAt.toDate === "function" ? entry.createdAt.toDate().toISOString() : null
    })) };
  });

  const updateLiveArenaTask = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-update-task", uid, 30, 60 * 60 * 1000);
    const data = request.data || {};
    const roomId = data.roomId;
    const title = typeof data.title === "string" ? data.title.trim().slice(0, 80) : "";
    const description = typeof data.description === "string" ? data.description.trim().slice(0, 240) : "";
    const targetCoins = data.targetCoins;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    if (!title || !description) fail("invalid-argument", "Enter a task title and description.");
    if (!Number.isSafeInteger(targetCoins) || targetCoins < 1 || targetCoins > 1000000) fail("invalid-argument", "Task target must be 1 to 1000000 gift coins.");
    const ref = roomRef(roomId);
    const newTaskId = db.collection("liveArenaTaskIds").doc().id;
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists || snap.get("status") !== "live") fail("not-found", "Live room is not active.");
      if (snap.get("hostUid") !== uid) fail("permission-denied", "Only the creator can manage Live tasks.");
      const previous = snap.get("activeTask");
      if (previous && previous.status === "active") {
        const historyRef = ref.collection("taskHistory").doc(previous.taskId || db.collection("liveArenaTaskIds").doc().id);
        tx.set(historyRef, { ...previous, status: "ended", endedAt: FieldValue.serverTimestamp(),
          endedReason: "replaced_by_new_task" });
      }
      tx.update(ref, { activeTask: { taskId: newTaskId, title, description, targetCoins, progressCoins: 0,
        status: "active", createdAt: FieldValue.serverTimestamp(), createdBy: uid },
        updatedAt: FieldValue.serverTimestamp() });
    });
    return { success: true, taskId: newTaskId, title, targetCoins, progressCoins: 0, status: "active" };
  });

  const endLiveArenaTask = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-end-task", uid, 30, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists || snap.get("status") !== "live") fail("not-found", "Live room is not active.");
      if (snap.get("hostUid") !== uid) fail("permission-denied", "Only the creator can end Live tasks.");
      const task = snap.get("activeTask");
      if (!task || task.status !== "active") return { success: true, status: task ? task.status : "none" };
      const historyRef = ref.collection("taskHistory").doc(task.taskId || db.collection("liveArenaTaskIds").doc().id);
      tx.set(historyRef, { ...task, status: "ended", endedAt: FieldValue.serverTimestamp(), endedReason: "creator_ended" });
      tx.update(ref, { "activeTask.status": "ended", "activeTask.endedAt": FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp() });
      return { success: true, status: "ended", taskId: task.taskId || historyRef.id };
    });
  });

  const getLiveArenaTask = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-task-read", uid, 1200, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const snap = await roomRef(roomId).get();
    if (!snap.exists || snap.get("status") !== "live") fail("not-found", "Live room is not active.");
    if (snap.get("hostUid") !== uid) {
      const access = await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
      if (!access.exists || access.get("activeInRoom") === false) fail("permission-denied", "Join or rejoin this Live to view its task.");
    }
    const task = snap.get("activeTask") || null;
    return { task };
  });

  const listLiveArenaTaskHistory = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-task-history", uid, 30, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists) fail("not-found", "Live room not found.");
    if (room.get("hostUid") !== uid) {
      const access = await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
      if (!access.exists || access.get("activeInRoom") === false) fail("permission-denied", "Join this Live to view task history.");
    }
    // Start with the newest-created task records so the bounded history window
    // does not get stuck on the first 100 documents. Sort that window by its
    // actual end/completion time below (older completed records may lack endedAt).
    const snap = await ref.collection("taskHistory").orderBy("createdAt", "desc").limit(100).get();
    const timestamp = (value) => value && typeof value.toMillis === "function" ? value.toMillis() :
      value instanceof Date ? value.getTime() : Number(value) || 0;
    const tasks = snap.docs.map((doc) => ({ taskId: doc.id, ...doc.data() }));
    tasks.sort((a, b) => timestamp(b.endedAt || b.completedAt || b.createdAt) -
      timestamp(a.endedAt || a.completedAt || a.createdAt));
    return { tasks: tasks.slice(0, 50) };
  });

  const submitCreatorKyc = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 5 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-kyc-submit", uid, 5, 24 * 60 * 60 * 1000);
    let submission;
    try {
      submission = validateKycSubmission({
        uid,
        legalName: request.data?.legalName,
        dateOfBirth: request.data?.dateOfBirth,
        documents: request.data?.documents
      });
    } catch (error) {
      fail("invalid-argument", error.message);
    }
    const liveProfile = await liveUserRef(uid).get();
    if (!liveProfile.exists || liveProfile.get("status") !== "active") {
      fail("failed-precondition", "Complete your Live Arena profile before submitting withdrawal KYC.");
    }
    const caseRef = db.collection("creatorKycCases").doc(uid);
    await db.runTransaction(async (tx) => {
      const existing = await tx.get(caseRef);
      if (existing.exists && ["pending", "approved", "in_review"].includes(existing.get("status"))) {
        fail("failed-precondition", "Your KYC case is already pending, in review or approved.");
      }
      tx.set(caseRef, {
        uid,
        legalName: submission.legalName,
        dateOfBirth: submission.dateOfBirth,
        documents: submission.documents,
        status: "pending",
        ageVerified: false,
        identityVerified: false,
        submittedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
        submissionVersion: existing.exists ? Number(existing.get("submissionVersion") || 0) + 1 : 1,
        reviewerUid: FieldValue.delete(),
        reviewerRole: FieldValue.delete(),
        reviewedAt: FieldValue.delete(),
        reviewReason: FieldValue.delete()
      });
    });
    return { success: true, status: "pending" };
  });

  const requestCreatorRedeem = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 5 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-withdrawal-submit", uid, 5, 24 * 60 * 60 * 1000);
    const data = request.data || {};
    let quote;
    let destination;
    try {
      quote = calculateWithdrawalQuote(data.diamonds);
      destination = validatePayoutDestination({
        payoutMethod: data.payoutMethod,
        upiId: data.upiId,
        bankAccount: data.bankAccount
      });
    } catch (error) {
      fail("invalid-argument", error.message);
    }

    const caseRef = db.collection("creatorKycCases").doc(uid);
    const wallet = walletRef(uid);
    const requestRef = db.collection("creatorWithdrawalRequests").doc();
    const ledgerRef = db.collection("liveArenaWalletLedger").doc();
    await db.runTransaction(async (tx) => {
      const [kycSnap, walletSnap] = await Promise.all([tx.get(caseRef), tx.get(wallet)]);
      if (!kycSnap.exists || kycSnap.get("status") !== "approved" ||
          kycSnap.get("ageVerified") !== true || kycSnap.get("identityVerified") !== true) {
        fail("failed-precondition", "Complete and pass withdrawal KYC (including 18+ identity verification) before requesting a payout.");
      }
      const age = calculateAgeFromDateOfBirth(kycSnap.get("dateOfBirth"));
      if (age === null || age < 18) {
        fail("permission-denied", "Withdrawal is available only after verified identity confirms age 18 or above.");
      }
      const currentDiamonds = walletSnap.exists ? walletSnap.get("diamondBalance") : 0;
      if (!Number.isSafeInteger(currentDiamonds) || currentDiamonds < quote.diamonds) {
        fail("failed-precondition", "Insufficient available Diamonds for this withdrawal.");
      }
      const nextDiamonds = currentDiamonds - quote.diamonds;
      tx.set(wallet, { uid, diamondBalance: nextDiamonds, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(requestRef, {
        uid,
        diamonds: quote.diamonds,
        amountPaise: quote.amountPaise,
        paisePerDiamond: quote.paisePerDiamond,
        slabMin: quote.slabMin,
        slabMax: quote.slabMax,
        feePaise: 0,
        payoutMethod: destination.payoutMethod,
        payoutDetails: destination.payoutDetails,
        kycCaseUid: uid,
        status: "pending",
        balanceBefore: currentDiamonds,
        balanceAfterHold: nextDiamonds,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
      tx.create(ledgerRef, {
        uid,
        currency: "diamond",
        delta: -quote.diamonds,
        balanceAfter: nextDiamonds,
        type: "withdrawal_hold",
        referenceId: requestRef.id,
        withdrawalRequestId: requestRef.id,
        createdAt: FieldValue.serverTimestamp()
      });
    });
    return {
      success: true,
      requestId: requestRef.id,
      status: "pending",
      diamonds: quote.diamonds,
      amountPaise: quote.amountPaise,
      feePaise: 0
    };
  });

  const startLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    const profile = await requireLiveUser(uid);
    await consumeRateLimit("live-arena-start-room", uid, 5, 60 * 60 * 1000);
    const data = request.data || {};
    const title = typeof data.title === "string" ? data.title.trim().slice(0, 100) : "";
    const visibility = data.visibility;
    const entryCoins = data.entryCoins === undefined ? 0 : data.entryCoins;
    if (!title) fail("invalid-argument", "Enter a Live title.");
    if (!["public", "private"].includes(visibility)) fail("invalid-argument", "Choose public or private Live.");
    if (!Number.isSafeInteger(entryCoins) || entryCoins < 0 || entryCoins > 100000) fail("invalid-argument", "Entry fee must be 0 to 100000 coins.");
    if (visibility === "public" && entryCoins !== 0) fail("invalid-argument", "Public Live rooms must be free.");
    if (visibility === "private" && entryCoins < 1) fail("invalid-argument", "Private Live rooms require a paid entry fee of at least 1 coin.");
    const existing = await db.collection("liveArenaRooms").where("hostUid", "==", uid).where("status", "in", ["offline", "live"]).limit(1).get();
    if (!existing.empty) fail("already-exists", "You already have a room. Open or delete your existing room first.");
    const ref = db.collection("liveArenaRooms").doc();
    await ref.create({ hostUid: uid, hostName: profile.name, hostPhotoUrl: profile.profilePhotoUrl,
      title, visibility, entryCoins, status: "offline", viewerCount: 0,
      createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
    return { roomId: ref.id, status: "offline", visibility, entryCoins };
  });

  const activateLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists || snap.get("hostUid") !== uid) fail("permission-denied", "Only the room creator can start this Live.");
      if (snap.get("status") === "live") return;
      if (snap.get("status") !== "offline") fail("failed-precondition", "This room is not available to start.");
      const active = await db.collection("liveArenaRooms").where("hostUid", "==", uid).where("status", "==", "live").limit(1).get();
      if (!active.empty) fail("already-exists", "You already have an active Live.");
      tx.update(ref, { status: "live", viewerCount: 0, liveStartedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
    });
    return { roomId, status: "live" };
  });

  const deleteLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const snap = await ref.get();
    if (!snap.exists || snap.get("hostUid") !== uid) fail("permission-denied", "Only the creator can delete this room.");
    if (snap.get("status") !== "offline") fail("failed-precondition", "End the Live before deleting this room.");
    await ref.delete();
    return { roomId, deleted: true };
  });

  const updateLiveArenaRoomSettings = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10, secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL] }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-update-settings", uid, 20, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const visibility = request.data && request.data.visibility;
    const entryCoins = request.data && request.data.entryCoins;
    const title = typeof (request.data && request.data.title) === "string"
      ? request.data.title.trim().replace(/\\s+/g, " ").slice(0, 100) : "";
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    if (!title) fail("invalid-argument", "Live room name is required.");
    if (title.length < 3) fail("invalid-argument", "Live room name must be at least 3 characters.");
    if (!["public", "private"].includes(visibility)) fail("invalid-argument", "Choose public or private Live.");
    if (!Number.isSafeInteger(entryCoins) || entryCoins < 0 || entryCoins > 100000) fail("invalid-argument", "Entry fee must be 0 to 100000 coins.");
    if (visibility === "public" && entryCoins !== 0) fail("invalid-argument", "Public Live rooms must be free.");
    if (visibility === "private" && entryCoins < 1) fail("invalid-argument", "Private Live rooms require at least 1 coin.");
    const ref = roomRef(roomId);
    const roomSnapshot = await ref.get();
    if (!roomSnapshot.exists || roomSnapshot.get("status") !== "live") fail("not-found", "Live room is no longer active.");
    if (roomSnapshot.get("hostUid") !== uid) fail("permission-denied", "Only the creator can change Live settings.");
    await ref.update({ title, visibility, entryCoins, settingsUpdatedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
    let revokedFreeSessions = 0;
    if (visibility === "private" && roomSnapshot.get("visibility") !== "private") {
      const access = await db.collection("liveArenaRoomAccess").where("roomId", "==", roomId).get();
      const freeActive = access.docs.filter((doc) => {
        const d = doc.data();
        return d.activeInRoom !== false && !(Number.isSafeInteger(d.paidCoins) && d.paidCoins > 0);
      });
      for (let offset = 0; offset < freeActive.length; offset += 400) {
        const batch = db.batch();
        freeActive.slice(offset, offset + 400).forEach((doc) => batch.update(doc.ref, {
          activeInRoom: false, revokedReason: "room_became_private", leftAt: FieldValue.serverTimestamp()
        }));
        await batch.commit();
      }
      revokedFreeSessions = freeActive.length;
      if (revokedFreeSessions) {
        await ref.update({ viewerCount: FieldValue.increment(-Math.min(revokedFreeSessions, Number(roomSnapshot.get("viewerCount") || 0))),
          updatedAt: FieldValue.serverTimestamp() });
      }
    }
    let liveKitDisconnected = 0;
    let liveKitDisconnectFailures = 0;
    if (visibility === "private" && roomSnapshot.get("visibility") !== "private" && revokedFreeSessions) {
      const apiKey = LIVEKIT_API_KEY.value();
      const apiSecret = LIVEKIT_API_SECRET.value();
      const serverUrl = LIVEKIT_URL.value();
      if (apiKey && apiSecret && serverUrl && serverUrl.startsWith("wss://")) {
        const roomService = new RoomServiceClient("https://" + serverUrl.slice("wss://".length), apiKey, apiSecret);
        for (let offset = 0; offset < freeActive.length; offset += 25) {
          const results = await Promise.allSettled(freeActive.slice(offset, offset + 25).map(async (doc) => {
            const viewerUid = doc.get("uid");
            if (typeof viewerUid !== "string" || !viewerUid) throw new Error("Missing viewer identity");
            await roomService.removeParticipant("live_arena_" + roomId, viewerUid);
          }));
          results.forEach((result) => {
            if (result.status === "fulfilled") liveKitDisconnected += 1;
            else liveKitDisconnectFailures += 1;
          });
        }
      } else {
        liveKitDisconnectFailures = revokedFreeSessions;
      }
    }
    return { success: true, roomId, visibility, entryCoins, revokedFreeSessions, liveKitDisconnected, liveKitDisconnectFailures };
  });

  const getLiveArenaRoomSettings = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-room-settings-read", uid, 120, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const snap = await roomRef(roomId).get();
    if (!snap.exists || snap.get("status") !== "live") fail("not-found", "Live room is no longer active.");
    if (snap.get("hostUid") !== uid) fail("permission-denied", "Only the creator can view Live settings.");
    const visibility = snap.get("visibility") === "private" ? "private" : "public";
    const entryCoins = Number.isSafeInteger(snap.get("entryCoins")) ? snap.get("entryCoins") : 0;
    const title = typeof snap.get("title") === "string" ? snap.get("title") : "";
    return { roomId, title, visibility, entryCoins };
  });

  const getLiveArenaRoomAudience = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-audience-read", uid, 1200, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) {
      fail("invalid-argument", "Invalid Live room.");
    }
    const ref = roomRef(roomId);
    const [roomSnap, accessSnap] = await Promise.all([
      ref.get(),
      db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get()
    ]);
    if (!roomSnap.exists || roomSnap.get("status") !== "live") {
      fail("not-found", "Live room is no longer active.");
    }
    const isHost = roomSnap.get("hostUid") === uid;
    const hasActiveAccess = accessSnap.exists && isLiveArenaViewerSessionActive(accessSnap.data());
    if (!isHost && !hasActiveAccess) {
      fail("permission-denied", "Join this Live to view its audience.");
    }
    const count = Number.isSafeInteger(roomSnap.get("viewerCount")) ? Math.max(0, roomSnap.get("viewerCount")) : 0;
    return { roomId, viewerCount: count, status: "live" };
  });

  const getLiveArenaRoomStatus = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-room-status", uid, 1200, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const snap = await roomRef(roomId).get();
    if (!snap.exists) fail("not-found", "Live room not found.");
    const room = snap.data();
    const isHost = room.hostUid === uid;
    if (!isHost) {
      const access = await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
      const guest = await roomRef(roomId).collection("guests").doc(uid).get();
      if (!access.exists && !guest.exists) fail("permission-denied", "You did not join this Live room.");
    }
    const endedAt = room.endedAt && typeof room.endedAt.toMillis === "function" ? room.endedAt.toMillis() : null;
    return { roomId, status: String(room.status || "unknown"), endedAt, title: String(room.title || "Live") };
  });

  const listLiveArenaRooms = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-room-discovery", uid, 600, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const [liveSnap, ownSnap] = await Promise.all([
      db.collection("liveArenaRooms").where("status", "==", "live").limit(100).get(),
      db.collection("liveArenaRooms").where("hostUid", "==", uid).where("status", "==", "offline").limit(20).get()
    ]);
    const roomDocs = [...liveSnap.docs, ...ownSnap.docs.filter((doc) => !liveSnap.docs.some((live) => live.id === doc.id))];
    return { rooms: roomDocs.map((doc) => {
      const d = doc.data();
      return { roomId: doc.id, hostUid: d.hostUid, hostName: d.hostName, hostPhotoUrl: d.hostPhotoUrl,
        title: d.title, visibility: d.visibility, entryCoins: d.entryCoins || 0, status: d.status || "live",
        viewerCount: d.viewerCount || 0, locked: d.visibility === "private" && d.hostUid !== uid,
        battleId: typeof d.battleId === "string" ? d.battleId : "",
        isBattleRoom: d.isBattleRoom === true,
        battleMode: d.battleMode === "debate" ? "debate" : "battle",
        battleHostAUid: typeof d.battleHostAUid === "string" ? d.battleHostAUid : "",
        battleHostBUid: typeof d.battleHostBUid === "string" ? d.battleHostBUid : "" };
    }) };
  });

  const joinLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-join-room", uid, 30, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const idemKey = request.data && request.data.idempotencyKey;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    if (typeof idemKey !== "string" || !/^[A-Za-z0-9_-]{12,100}$/.test(idemKey)) fail("invalid-argument", "A unique idempotency key is required.");
    const ref = roomRef(roomId);
    const accessRef = db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId));
    const viewerLedgerRef = ledgerCollection.doc();
    const hostLedgerRef = ledgerCollection.doc();
    const platformRef = db.collection("liveArenaPlatformRevenue").doc();
    return db.runTransaction(async (tx) => {
      const roomSnap = await tx.get(ref);
      if (!roomSnap.exists || roomSnap.get("status") !== "live") fail("not-found", "Live room is no longer available.");
      const room = roomSnap.data();
      if (room.hostUid === uid) return { joined: true, roomId, charged: 0, role: "host" };
      const moderationRef = db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(uid);
      const guestRef = ref.collection("guests").doc(uid);
      const [moderationSnap, guestSnap] = await Promise.all([tx.get(moderationRef), tx.get(guestRef)]);
      const moderationStatus = moderationSnap.exists ? moderationSnap.get("status") : "active";
      const isAcceptedGuest = guestSnap.exists && guestSnap.get("status") === "accepted";
      if (["blocked", "removed"].includes(moderationStatus)) {
        fail("permission-denied", moderationStatus === "blocked"
          ? "You are blocked from this Live by the creator."
          : "You were removed from this Live by the creator.");
      }
      const accessSnap = await tx.get(accessRef);
      if (accessSnap.exists) {
        const previousAccess = accessSnap.data();
        if (isAcceptedGuest) {
          if (!isLiveArenaViewerSessionActive(previousAccess)) {
            tx.update(accessRef, { activeInRoom: true, role: "guest", rejoinedAt: FieldValue.serverTimestamp() });
            tx.update(ref, { viewerCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
          }
          return { joined: true, roomId, charged: 0, role: "guest", alreadyPaid: true };
        }
        if (room.visibility === "private" && !(Number.isSafeInteger(previousAccess.paidCoins) && previousAccess.paidCoins > 0)) {
          fail("permission-denied", "This room is now Private. A paid session entry is required.");
        }
        if (!isLiveArenaViewerSessionActive(previousAccess)) {
          tx.update(accessRef, { activeInRoom: true, rejoinedAt: FieldValue.serverTimestamp() });
          tx.update(ref, { viewerCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
          return { joined: true, roomId, charged: 0, role: "viewer", alreadyPaid: true, rejoined: true };
        }
        return { joined: true, roomId, charged: 0, role: "viewer", alreadyPaid: Number(previousAccess.paidCoins || 0) > 0, alreadyJoined: true };
      }
      if (isAcceptedGuest) {
        tx.create(accessRef, { roomId, uid, hostUid: room.hostUid, paidCoins: 0, role: "guest",
          activeInRoom: true, createdAt: FieldValue.serverTimestamp() });
        tx.update(ref, { viewerCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
        return { joined: true, roomId, charged: 0, role: "guest" };
      }
      if (room.visibility === "private") {
        const fee = safePositiveInt(room.entryCoins, "Private Live entry fee", 100000);
        const viewerRef = walletRef(uid);
        const hostRef = walletRef(room.hostUid);
        const viewerSnap = await tx.get(viewerRef);
        const hostSnap = await tx.get(hostRef);
        const viewer = viewerSnap.exists ? viewerSnap.data() : {};
        const host = hostSnap.exists ? hostSnap.data() : {};
        const coinsBefore = Number.isSafeInteger(viewer.coinBalance) && viewer.coinBalance >= 0 ? viewer.coinBalance : 0;
        const diamondsBefore = Number.isSafeInteger(host.diamondBalance) && host.diamondBalance >= 0 ? host.diamondBalance : 0;
        if (coinsBefore < fee) fail("failed-precondition", "Not enough coins to enter this Private Live.");
        const creatorDiamonds = Math.floor((fee * CREATOR_SHARE_BPS) / 10000);
        const platformCoins = fee - creatorDiamonds;
        const coinsAfter = coinsBefore - fee;
        const diamondsAfter = diamondsBefore + creatorDiamonds;
        if (!Number.isSafeInteger(diamondsAfter) || diamondsAfter > MAX_BALANCE) fail("resource-exhausted", "Creator wallet limit reached.");
        tx.set(viewerRef, { coinBalance: coinsAfter, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        tx.set(hostRef, { diamondBalance: diamondsAfter, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        tx.create(viewerLedgerRef, { uid, currency: "coin", delta: -fee, balanceAfter: coinsAfter,
          type: "private_live_entry_paid", referenceId: roomId, createdAt: FieldValue.serverTimestamp() });
        tx.create(hostLedgerRef, { uid: room.hostUid, currency: "diamond", delta: creatorDiamonds,
          balanceAfter: diamondsAfter, type: "private_live_entry_earned", referenceId: roomId,
          createdAt: FieldValue.serverTimestamp() });
        tx.create(platformRef, { roomId, viewerUid: uid, hostUid: room.hostUid, entryCoins: fee,
          platformCoins, creatorDiamonds, creatorShareBps: CREATOR_SHARE_BPS,
          createdAt: FieldValue.serverTimestamp() });
        tx.create(accessRef, { roomId, uid, hostUid: room.hostUid, paidCoins: fee,
          creatorDiamonds, platformCoins, createdAt: FieldValue.serverTimestamp() });
        tx.update(ref, { viewerCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
        return { joined: true, roomId, charged: fee, creatorDiamonds, platformCoins,
          creatorSharePercent: 70, platformSharePercent: 30, role: "viewer" };
      }
      tx.create(accessRef, { roomId, uid, hostUid: room.hostUid, paidCoins: 0,
        createdAt: FieldValue.serverTimestamp() });
      tx.update(ref, { viewerCount: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() });
      return { joined: true, roomId, charged: 0, role: "viewer" };
    });
  });

  const leaveLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const accessRef = db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId));
    return db.runTransaction(async (tx) => {
      const roomSnap = await tx.get(ref);
      if (!roomSnap.exists) return { roomId, left: true, alreadyEnded: true };
      if (roomSnap.get("hostUid") === uid) fail("failed-precondition", "The creator must end the Live room instead.");
      if (roomSnap.get("status") !== "live") return { roomId, left: true, alreadyEnded: true };
      const accessSnap = await tx.get(accessRef);
      if (!accessSnap.exists) return { roomId, left: true, alreadyLeft: true };
      const accessData = accessSnap.data();
      if (!isLiveArenaViewerSessionActive(accessData)) return { roomId, left: true, alreadyLeft: true };
      const viewerCount = Number.isSafeInteger(roomSnap.get("viewerCount")) ? roomSnap.get("viewerCount") : 0;
      tx.update(accessRef, { activeInRoom: false, leftAt: FieldValue.serverTimestamp() });
      tx.update(ref, { viewerCount: Math.max(0, viewerCount - 1), updatedAt: FieldValue.serverTimestamp() });
      return { roomId, left: true };
    });
  });

  const endLiveArenaRoom = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10, secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL] }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const finalState = await db.runTransaction(async (tx) => {
      const roomSnapshot = await tx.get(ref);
      if (!roomSnapshot.exists) fail("not-found", "Live room not found.");
      if (roomSnapshot.get("hostUid") !== uid) fail("permission-denied", "Only the host can end this Live.");
      if (roomSnapshot.get("status") !== "live") fail("failed-precondition", "Live room is already ended.");
      const endedAt = FieldValue.serverTimestamp();
      const archivedTask = buildLiveArenaTaskArchive(roomSnapshot.get("activeTask"), endedAt, "live_ended");
      if (archivedTask) {
        const taskId = archivedTask.taskId || db.collection("liveArenaTaskIds").doc().id;
        tx.set(ref.collection("taskHistory").doc(taskId), archivedTask, { merge: true });
      }
      tx.update(ref, { status: "offline", viewerCount: 0, endedAt, activeTask: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp() });
      return { linkedBattleId: roomSnapshot.get("battleId") || null };
    });
    const linkedBattleId = finalState.linkedBattleId;
    if (typeof linkedBattleId === "string" && linkedBattleId) {
      const battleRef = db.collection("liveArenaBattles").doc(linkedBattleId);
      const battleSnap = await battleRef.get();
      if (battleSnap.exists && battleSnap.get("status") === "live") {
        const scoreA = Number.isSafeInteger(battleSnap.get("scoreA")) ? battleSnap.get("scoreA") : 0;
        const scoreB = Number.isSafeInteger(battleSnap.get("scoreB")) ? battleSnap.get("scoreB") : 0;
        const winnerUid = scoreA > scoreB ? battleSnap.get("hostAUid") : scoreB > scoreA ? battleSnap.get("hostBUid") : null;
        await battleRef.update({ status: "ended", winnerUid, endedAt: FieldValue.serverTimestamp(),
          endedByRoomHost: uid, updatedAt: FieldValue.serverTimestamp() });
      }
    }
    const access = await db.collection("liveArenaRoomAccess").where("roomId", "==", roomId).get();
    const activeSessions = access.docs.filter((doc) => doc.get("activeInRoom") !== false);
    for (let offset = 0; offset < activeSessions.length; offset += 400) {
      const batch = db.batch();
      activeSessions.slice(offset, offset + 400).forEach((doc) => batch.update(doc.ref, {
        activeInRoom: false, revokedReason: "room_ended", leftAt: FieldValue.serverTimestamp()
      }));
      await batch.commit();
    }
    let liveKitDisconnected = 0;
    let liveKitDisconnectFailures = 0;
    const apiKey = LIVEKIT_API_KEY.value();
    const apiSecret = LIVEKIT_API_SECRET.value();
    const serverUrl = LIVEKIT_URL.value();
    if (activeSessions.length && apiKey && apiSecret && serverUrl && serverUrl.startsWith("wss://")) {
      const roomService = new RoomServiceClient("https://" + serverUrl.slice("wss://".length), apiKey, apiSecret);
      for (let offset = 0; offset < activeSessions.length; offset += 25) {
        const results = await Promise.allSettled(activeSessions.slice(offset, offset + 25).map(async (doc) => {
          const viewerUid = doc.get("uid");
          if (typeof viewerUid !== "string" || !viewerUid || viewerUid === uid) throw new Error("Invalid viewer identity");
          await roomService.removeParticipant("live_arena_" + roomId, viewerUid);
        }));
        results.forEach((result) => {
          if (result.status === "fulfilled") liveKitDisconnected += 1;
          else liveKitDisconnectFailures += 1;
        });
      }
    } else {
      liveKitDisconnectFailures = activeSessions.length;
    }
    return { roomId, status: "ended", closedViewerSessions: activeSessions.length, liveKitDisconnected, liveKitDisconnectFailures };
  });


  const normalizeLiveChatText = (value) => String(value || "")
    .normalize("NFKD").toLocaleLowerCase("en")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[0134578@$]/g, (c) => ({ "0":"o", "1":"i", "3":"e", "4":"u", "5":"s", "7":"t", "8":"b", "@":"a", "$":"s" }[c] || c))
    .replace(/[^\p{L}\p{M}]/gu, "");
  const LIVE_CHAT_BLOCKED_WORDS = ["fuck", "shit", "bitch", "asshole", "motherfucker", "भोसड़ी", "भोसड़ीके", "चूतिया", "मादरचोद", "बहनचोद", "गांड", "हरामी", "mierda", "puta", "puto", " coño ", "joder", "merde", "connard", "scheisse", "arschloch"];
  const isLiveChatTextAllowed = (value) => {
    const normalized = normalizeLiveChatText(value);
    return !LIVE_CHAT_BLOCKED_WORDS.some((word) => normalized.includes(word));
  };

  const sendLiveArenaChatMessage = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-chat", uid, 30, 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const text = typeof (request.data && request.data.text) === "string" ? request.data.text.trim() : "";
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    if (!text || text.length > 500) fail("invalid-argument", "Chat message must be 1 to 500 characters.");
    if (!isLiveChatTextAllowed(text)) fail("failed-precondition", "Please keep the Live chat respectful. This message was not sent.");
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "This Live has ended.");
    if (room.get("hostUid") !== uid) {
      const access = await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
      if (!access.exists || access.get("activeInRoom") === false) fail("permission-denied", "Join or rejoin this Live before chatting.");
    }
    const moderation = await db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(uid).get();
    if (moderation.exists && ["muted", "removed", "blocked"].includes(moderation.get("status"))) {
      fail("permission-denied", moderation.get("status") === "muted" ? "You are muted in this Live." : "You can no longer chat in this Live.");
    }
    const profile = await liveUserRef(uid).get();
    const messageRef = roomRef(roomId).collection("chatMessages").doc();
    await messageRef.create({ uid, displayName: String(profile.get("name") || "Viewer").slice(0, 60),
      text, createdAt: FieldValue.serverTimestamp(), status: "visible" });
    return { sent: true, messageId: messageRef.id };
  });

  const listLiveArenaChatMessages = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await consumeRateLimit("live-arena-chat-history", uid, 1200, 60 * 60 * 1000);
    await requireLiveUser(uid);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const room = await roomRef(roomId).get();
    if (!room.exists) fail("not-found", "Live room not found.");
    const access = room.get("hostUid") === uid ? null :
      await db.collection("liveArenaRoomAccess").doc(requestId(uid, roomId)).get();
    if (room.get("hostUid") !== uid && (!access.exists || access.get("activeInRoom") === false)) fail("permission-denied", "Join or rejoin this Live before viewing chat.");
    if (room.get("hostUid") !== uid) {
      const moderation = await db.collection("liveArenaRoomModeration").doc(roomId)
        .collection("members").doc(uid).get();
      if (moderation.exists && ["removed", "blocked"].includes(moderation.get("status"))) {
        fail("permission-denied", "You can no longer view this Live chat.");
      }
    }
    const snap = await roomRef(roomId).collection("chatMessages").orderBy("createdAt", "desc").limit(100).get();
    return { messages: snap.docs.reverse().map((doc) => ({ messageId: doc.id, ...doc.data(),
      createdAt: doc.get("createdAt") && doc.get("createdAt").toMillis ? doc.get("createdAt").toMillis() : null })) };
  });

  const reportLiveArenaContent = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const reporterUid = requireUid(request);
    await requireLiveUser(reporterUid);
    await consumeRateLimit("live-arena-report", reporterUid, 10, 60 * 60 * 1000);
    const data = request.data || {};
    const roomId = data.roomId;
    const targetUid = data.targetUid;
    const messageId = data.messageId || null;
    const reason = data.reason;
    const details = typeof data.details === "string" ? data.details.trim() : "";
    const allowedReasons = ["Spam", "Harassment or bullying", "Hate speech", "Inappropriate content", "Threats or violence", "Other"];
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof targetUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(targetUid) ||
        targetUid === reporterUid || (messageId !== null &&
        (typeof messageId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(messageId))) ||
        !allowedReasons.includes(reason) || details.length > 500) {
      fail("invalid-argument", "Invalid Live Arena report.");
    }
    const room = await roomRef(roomId).get();
    if (!room.exists) fail("not-found", "Live room not found.");
    const isHost = room.get("hostUid") === reporterUid;
    if (!isHost) {
      const access = await db.collection("liveArenaRoomAccess").doc(requestId(reporterUid, roomId)).get();
      if (!access.exists) fail("permission-denied", "You must have joined this Live to report content.");
    }
    if (targetUid !== room.get("hostUid")) {
      const targetAccess = await db.collection("liveArenaRoomAccess").doc(requestId(targetUid, roomId)).get();
      if (!targetAccess.exists) fail("not-found", "Reported user was not part of this Live.");
    }
    let reportedMessage = null;
    if (messageId) {
      const message = await roomRef(roomId).collection("chatMessages").doc(messageId).get();
      if (!message.exists) fail("not-found", "Reported chat message was not found.");
      if (message.get("uid") !== targetUid) fail("invalid-argument", "Reported user does not match the chat message.");
      reportedMessage = { messageId, messageText: String(message.get("text") || "").slice(0, 500) };
    }
    const reportRef = db.collection("liveArenaReports").doc();
    await reportRef.create({
      roomId, reporterUid, targetUid, ...(reportedMessage || {}),
      reason, details, status: "open", createdAt: FieldValue.serverTimestamp()
    });
    return { submitted: true, reportId: reportRef.id, status: "open" };
  });

  const requireLiveArenaAdmin = (request) => {
    const uid = requireUid(request);
    if (!request.auth.token || request.auth.token.admin !== true) {
      fail("permission-denied", "Only an authorized PPA administrator can review Live Arena reports.");
    }
    return uid;
  };

  const listLiveArenaReports = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const adminUid = requireLiveArenaAdmin(request);
    await consumeRateLimit("live-arena-admin-reports", adminUid, 60, 60 * 60 * 1000);
    const requestedStatus = request.data && request.data.status;
    if (requestedStatus !== undefined && !["open", "resolved", "dismissed", "all"].includes(requestedStatus)) {
      fail("invalid-argument", "Choose a valid report status.");
    }
    const snap = await db.collection("liveArenaReports").orderBy("createdAt", "desc").limit(100).get();
    const reports = snap.docs.map((doc) => {
      const data = doc.data();
      return {
        reportId: doc.id, roomId: data.roomId || null, reporterUid: data.reporterUid || null,
        targetUid: data.targetUid || null, messageId: data.messageId || null,
        messageText: String(data.messageText || "").slice(0, 500),
        reason: String(data.reason || "Other"), details: String(data.details || "").slice(0, 500),
        status: String(data.status || "open"),
        createdAt: data.createdAt && typeof data.createdAt.toMillis === "function" ? data.createdAt.toMillis() : null,
        reviewedBy: data.reviewedBy || null, reviewNote: String(data.reviewNote || "").slice(0, 500),
        reviewedAt: data.reviewedAt && typeof data.reviewedAt.toMillis === "function" ? data.reviewedAt.toMillis() : null
      };
    }).filter((report) => !requestedStatus || requestedStatus === "all" || report.status === requestedStatus);
    return { reports, limit: 100 };
  });

  const reviewLiveArenaReport = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const adminUid = requireLiveArenaAdmin(request);
    await consumeRateLimit("live-arena-admin-review-report", adminUid, 60, 60 * 60 * 1000);
    const data = request.data || {};
    const reportId = data.reportId;
    const status = data.status;
    const reviewNote = typeof data.reviewNote === "string" ? data.reviewNote.trim() : "";
    if (typeof reportId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(reportId) ||
        !["resolved", "dismissed"].includes(status) || reviewNote.length > 500) {
      fail("invalid-argument", "Invalid Live Arena report review.");
    }
    const ref = db.collection("liveArenaReports").doc(reportId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) fail("not-found", "Live Arena report not found.");
      if (snap.get("status") !== "open") fail("failed-precondition", "This report has already been reviewed.");
      tx.update(ref, { status, reviewedBy: adminUid, reviewNote,
        reviewedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      return { reportId, status, reviewed: true };
    });
  });

  const setLiveArenaModerator = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-set-moderator", uid, 30, 60 * 60 * 1000);
    const data = request.data || {};
    const roomId = data.roomId;
    const targetUid = data.targetUid;
    const action = data.action;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof targetUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(targetUid) ||
        !["grant", "update", "revoke"].includes(action)) {
      fail("invalid-argument", "Invalid moderator request.");
    }
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    if (room.get("hostUid") !== uid) fail("permission-denied", "Only the creator can manage moderators.");
    if (targetUid === uid || targetUid === room.get("hostUid")) fail("invalid-argument", "The creator cannot be added as a moderator.");
    const target = await liveUserRef(targetUid).get();
    if (!target.exists || target.get("status") !== "active") fail("failed-precondition", "The selected user must have an active Live Arena profile.");
    const moderatorRef = roomRef(roomId).collection("moderators").doc(targetUid);
    if (action === "revoke") {
      await moderatorRef.delete();
      return { success: true, action, targetUid };
    }
    const permissions = data.permissions || {};
    const chatModeration = permissions.chatModeration === true;
    const manageViewers = permissions.manageViewers === true;
    if (!chatModeration && !manageViewers) fail("invalid-argument", "Select at least one moderator permission.");
    await moderatorRef.set({
      uid: targetUid, role: "moderator", permissions: { chatModeration, manageViewers },
      grantedBy: uid, updatedAt: FieldValue.serverTimestamp(),
      ...(action === "grant" ? { createdAt: FieldValue.serverTimestamp() } : {})
    }, { merge: true });
    return { success: true, action, targetUid, permissions: { chatModeration, manageViewers } };
  });

  const moderateLiveArenaViewer = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10, secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL] }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-moderate-viewer", uid, 120, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const targetUid = request.data && request.data.targetUid;
    const action = request.data && request.data.action;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof targetUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(targetUid) ||
        !["mute", "unmute", "remove", "block", "unblock"].includes(action)) fail("invalid-argument", "Invalid moderation request.");
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    const isHost = room.get("hostUid") === uid;
    const moderatorSnap = isHost ? null : await ref.collection("moderators").doc(uid).get();
    const moderatorPermissions = moderatorSnap && moderatorSnap.exists ? (moderatorSnap.get("permissions") || {}) : {};
    if (!isHost && !moderatorSnap.exists) fail("permission-denied", "Only the creator or an assigned moderator can moderate this Live.");
    const needsViewerManagement = ["remove", "block", "unblock"].includes(action);
    const permitted = isHost || (needsViewerManagement ? moderatorPermissions.manageViewers === true :
      moderatorPermissions.chatModeration === true);
    if (!permitted) fail("permission-denied", "Your moderator role does not include this permission.");
    if (targetUid === uid || targetUid === room.get("hostUid")) fail("invalid-argument", "You cannot moderate the creator or yourself.");
    const memberRef = db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(targetUid);
    const status = action === "mute" ? "muted" : action === "remove" ? "removed" :
      action === "block" ? "blocked" : action === "unblock" ? "unblocked" : "active";
    let liveKitDisconnected = false;
    if (["remove", "block"].includes(action)) {
      const accessRef = db.collection("liveArenaRoomAccess").doc(requestId(targetUid, roomId));
      const accessBefore = await accessRef.get();
      const viewerIsInRoom = accessBefore.exists && accessBefore.get("activeInRoom") !== false;
      if (viewerIsInRoom) {
        const apiKey = LIVEKIT_API_KEY.value();
        const apiSecret = LIVEKIT_API_SECRET.value();
        const serverUrl = LIVEKIT_URL.value();
        if (!apiKey || !apiSecret || !serverUrl || !serverUrl.startsWith("wss://")) {
          fail("failed-precondition", "LiveKit server configuration is incomplete; viewer status was not changed.");
        }
        try {
          const serviceUrl = "https://" + serverUrl.slice("wss://".length);
          const roomService = new RoomServiceClient(serviceUrl, apiKey, apiSecret);
          await roomService.removeParticipant("live_arena_" + roomId, targetUid);
          liveKitDisconnected = true;
        } catch (error) {
          console.warn("LiveKit participant disconnect did not complete", {
            roomId, targetUid, code: error && error.code ? String(error.code) : "unknown"
          });
          fail("unavailable", "Could not disconnect viewer from LiveKit; moderation status was not changed. Please retry.");
        }
      }
      await db.runTransaction(async (tx) => {
        const [roomSnap, accessSnap, memberSnap] = await Promise.all([
          tx.get(ref), tx.get(accessRef), tx.get(memberRef)
        ]);
        const previousStatus = memberSnap.exists ? memberSnap.get("status") : "active";
        tx.set(memberRef, { uid: targetUid, status, updatedBy: uid, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        if (roomSnap.exists && roomSnap.get("status") === "live" && accessSnap.exists &&
            accessSnap.get("activeInRoom") !== false &&
            !["removed", "blocked"].includes(previousStatus)) {
          tx.update(accessRef, { activeInRoom: false, leftAt: FieldValue.serverTimestamp() });
          tx.update(ref, { viewerCount: Math.max(0, Number(roomSnap.get("viewerCount") || 0) - 1),
            updatedAt: FieldValue.serverTimestamp() });
        }
        const auditRef = ref.collection("moderationAudit").doc();
        tx.create(auditRef, { actorUid: uid, targetUid, action, status,
          actorRole: isHost ? "creator" : "moderator",
          createdAt: FieldValue.serverTimestamp() });
      });
    } else {
      const auditRef = ref.collection("moderationAudit").doc();
      await db.runTransaction(async (tx) => {
        tx.set(memberRef, { uid: targetUid, status, updatedBy: uid, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        tx.create(auditRef, { actorUid: uid, targetUid, action, status,
          actorRole: isHost ? "creator" : "moderator",
          createdAt: FieldValue.serverTimestamp() });
      });
    }
    return { success: true, action, targetUid, liveKitDisconnected };
  });


  const listLiveArenaModerationAudit = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-moderation-audit", uid, 30, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists) fail("not-found", "Live room not found.");
    if (room.get("hostUid") !== uid) fail("permission-denied", "Only the creator can view the moderation audit history.");
    const snap = await ref.collection("moderationAudit").orderBy("createdAt", "desc").limit(100).get();
    return { events: snap.docs.map((doc) => ({ eventId: doc.id, ...doc.data(),
      createdAt: doc.get("createdAt") && typeof doc.get("createdAt").toMillis === "function"
        ? doc.get("createdAt").toMillis() : null })) };
  });

  const listLiveArenaModeration = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-list-moderation", uid, 1200, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    const isHost = room.get("hostUid") === uid;
    const moderator = isHost ? null : await ref.collection("moderators").doc(uid).get();
    if (!isHost && !moderator.exists) fail("permission-denied", "Only the creator or an assigned moderator can view moderation state.");
    const [members, moderators] = await Promise.all([
      db.collection("liveArenaRoomModeration").doc(roomId).collection("members").limit(200).get(),
      ref.collection("moderators").limit(100).get()
    ]);
    return {
      members: members.docs.map((doc) => ({ uid: doc.id, status: doc.get("status") || "active" })),
      moderators: moderators.docs.map((doc) => ({ uid: doc.id, role: "moderator", permissions: doc.get("permissions") || {} }))
    };
  });

  const createLiveArenaPoll = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-create-poll", uid, 10, 60 * 60 * 1000);
    const data = request.data || {};
    const roomId = data.roomId;
    const question = typeof data.question === "string" ? data.question.trim() : "";
    const options = Array.isArray(data.options) ? data.options.map((v) => typeof v === "string" ? v.trim() : "") : [];
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    if (question.length < 5 || question.length > 180) fail("invalid-argument", "Poll question must be 5 to 180 characters.");
    if (options.length < 2 || options.length > 4 || options.some((v) => v.length < 1 || v.length > 60) ||
        new Set(options.map((v) => v.toLocaleLowerCase("en"))).size !== options.length) {
      fail("invalid-argument", "Add 2 to 4 unique options, each up to 60 characters.");
    }
    const ref = roomRef(roomId);
    const pollRef = ref.collection("polls").doc();
    await db.runTransaction(async (tx) => {
      const room = await tx.get(ref);
      if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
      if (room.get("hostUid") !== uid) fail("permission-denied", "Only the Live creator can create a poll.");
      tx.create(pollRef, { question, options, counts: options.map(() => 0), totalVotes: 0,
        status: "open", createdBy: uid, createdAt: FieldValue.serverTimestamp() });
    });
    return { pollId: pollRef.id, success: true };
  });

  const listLiveArenaPolls = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-list-polls", uid, 1200, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) fail("invalid-argument", "Invalid Live room.");
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    const isHost = room.get("hostUid") === uid;
    if (!isHost) {
      const access = await db.collection("liveArenaRoomAccess").where("roomId", "==", roomId)
        .where("uid", "==", uid).limit(5).get();
      if (!access.docs.some((doc) => doc.get("activeInRoom") !== false)) fail("permission-denied", "Join this Live before viewing polls.");
      const moderation = await db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(uid).get();
      if (moderation.exists && ["blocked", "removed"].includes(moderation.get("status"))) fail("permission-denied", "You cannot access polls in this Live.");
    }
    const snap = await ref.collection("polls").orderBy("createdAt", "desc").limit(10).get();
    const polls = await Promise.all(snap.docs.map(async (doc) => {
      const d = doc.data();
      const vote = await doc.ref.collection("votes").doc(uid).get();
      return { pollId: doc.id, question: String(d.question || "").slice(0, 180),
        options: Array.isArray(d.options) ? d.options : [], counts: Array.isArray(d.counts) ? d.counts : [],
        totalVotes: Number.isSafeInteger(d.totalVotes) ? d.totalVotes : 0,
        status: d.status === "closed" ? "closed" : "open",
        myVote: vote.exists && Number.isSafeInteger(vote.get("optionIndex")) ? vote.get("optionIndex") : null };
    }));
    return { polls };
  });

  const closeLiveArenaPoll = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-close-poll", uid, 30, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const pollId = request.data && request.data.pollId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof pollId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(pollId)) fail("invalid-argument", "Invalid poll.");
    const ref = roomRef(roomId);
    const pollRef = ref.collection("polls").doc(pollId);
    return db.runTransaction(async (tx) => {
      const [room, poll] = await Promise.all([tx.get(ref), tx.get(pollRef)]);
      if (!room.exists || room.get("status") !== "live" || !poll.exists) fail("not-found", "Live poll is unavailable.");
      if (room.get("hostUid") !== uid) fail("permission-denied", "Only the Live creator can close a poll.");
      if (poll.get("status") === "closed") return { success: true, status: "closed" };
      tx.update(pollRef, { status: "closed", closedAt: FieldValue.serverTimestamp(), closedBy: uid });
      return { success: true, status: "closed" };
    });
  });

  const voteLiveArenaPoll = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-vote-poll", uid, 60, 60 * 60 * 1000);
    const data = request.data || {};
    const roomId = data.roomId, pollId = data.pollId, optionIndex = data.optionIndex;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof pollId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(pollId) ||
        !Number.isSafeInteger(optionIndex) || optionIndex < 0 || optionIndex > 3) fail("invalid-argument", "Invalid poll vote.");
    const ref = roomRef(roomId);
    const pollRef = ref.collection("polls").doc(pollId);
    const voteRef = pollRef.collection("votes").doc(uid);
    return db.runTransaction(async (tx) => {
      const room = await tx.get(ref);
      const poll = await tx.get(pollRef);
      const previousVote = await tx.get(voteRef);
      if (!room.exists || room.get("status") !== "live" || !poll.exists) fail("not-found", "Live poll is unavailable.");
      const isHost = room.get("hostUid") === uid;
      if (!isHost) {
        const access = await tx.get(db.collection("liveArenaRoomAccess").where("roomId", "==", roomId).where("uid", "==", uid).limit(5));
        if (!access.docs.some((doc) => doc.get("activeInRoom") !== false)) fail("permission-denied", "Join this Live before voting.");
        const moderation = await tx.get(db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(uid));
        if (moderation.exists && ["blocked", "removed"].includes(moderation.get("status"))) fail("permission-denied", "You cannot vote in this Live.");
      }
      const p = poll.data();
      if (p.status !== "open") fail("failed-precondition", "This poll is closed.");
      if (!Array.isArray(p.options) || optionIndex >= p.options.length) fail("invalid-argument", "Choose a valid poll option.");
      if (previousVote.exists) fail("already-exists", "You have already voted in this poll.");
      const counts = Array.isArray(p.counts) ? p.counts.slice() : p.options.map(() => 0);
      counts[optionIndex] = (Number.isSafeInteger(counts[optionIndex]) ? counts[optionIndex] : 0) + 1;
      const totalVotes = (Number.isSafeInteger(p.totalVotes) ? p.totalVotes : 0) + 1;
      tx.create(voteRef, { uid, optionIndex, createdAt: FieldValue.serverTimestamp() });
      tx.update(pollRef, { counts, totalVotes, updatedAt: FieldValue.serverTimestamp() });
      return { success: true, counts, totalVotes };
    });
  });

  const getLiveArenaViewerProfile = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-viewer-profile", uid, 60, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const targetUid = request.data && request.data.targetUid;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof targetUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(targetUid)) {
      fail("invalid-argument", "Invalid viewer profile request.");
    }
    const ref = roomRef(roomId);
    const room = await ref.get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    const isHost = room.get("hostUid") === uid;
    const moderator = isHost ? null : await ref.collection("moderators").doc(uid).get();
    const permissions = moderator && moderator.exists ? (moderator.get("permissions") || {}) : {};
    if (!isHost && !moderator?.exists) {
      fail("permission-denied", "Only the creator or an assigned moderator can view viewer profiles.");
    }
    if (targetUid === uid || targetUid === room.get("hostUid")) fail("invalid-argument", "Invalid viewer.");
    const profile = await requireLiveUser(targetUid);
    const [accessSnap, moderationSnap] = await Promise.all([
      db.collection("liveArenaRoomAccess").doc(requestId(targetUid, roomId)).get(),
      db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(targetUid).get()
    ]);
    const access = accessSnap.exists ? accessSnap.data() : null;
    const moderationStatus = moderationSnap.exists ? String(moderationSnap.get("status") || "active") : "active";
    const profilePhotoUrl = typeof profile.profilePhotoUrl === "string" &&
      /^https:\/\//i.test(profile.profilePhotoUrl) ? profile.profilePhotoUrl.slice(0, 4096) : "";
    return {
      uid: targetUid,
      name: String(profile.name || "Viewer").slice(0, 60),
      gender: ["male", "female", "other"].includes(profile.gender) ? profile.gender : "",
      liveId: String(profile.liveId || ""),
      profilePhotoUrl,
      activeInRoom: !!accessSnap.exists && isLiveArenaViewerSessionActive(access),
      moderationStatus,
      isHost,
      canManageViewers: isHost || permissions.manageViewers === true,
      canModerateChat: isHost || permissions.chatModeration === true
    };
  });

  const inviteLiveArenaGuest = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-guest-invite", uid, 10, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const guestLiveId = typeof (request.data && request.data.guestLiveId) === "string"
      ? request.data.guestLiveId.trim().toUpperCase() : "";
    const requestedGuestUid = typeof (request.data && request.data.targetUid) === "string" ? request.data.targetUid : "";
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        (!requestedGuestUid && !/^PPA[0-9A-F]{8}$/.test(guestLiveId)) ||
        (requestedGuestUid && !/^[A-Za-z0-9:_-]{1,128}$/.test(requestedGuestUid))) {
      fail("invalid-argument", "Enter a valid viewer or PPA Live ID.");
    }
    const matchingGuest = requestedGuestUid ? null : await db.collection("liveArenaUsers").where("liveId", "==", guestLiveId).limit(1).get();
    if (matchingGuest && matchingGuest.empty) fail("not-found", "No active creator was found for this Live ID.");
    const guestUid = requestedGuestUid || matchingGuest.docs[0].id;
    if (guestUid === uid) fail("invalid-argument", "You cannot invite yourself.");
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    if (room.get("hostUid") !== uid) fail("permission-denied", "Only the Live host can invite guests.");
    if (requestedGuestUid) {
      const [viewerAccess, viewerModeration] = await Promise.all([
        db.collection("liveArenaRoomAccess").doc(requestId(guestUid, roomId)).get(),
        db.collection("liveArenaRoomModeration").doc(roomId).collection("members").doc(guestUid).get()
      ]);
      if (!viewerAccess.exists || viewerAccess.get("activeInRoom") === false) {
        fail("failed-precondition", "This viewer is no longer in your Live room.");
      }
      if (viewerModeration.exists && ["blocked", "removed"].includes(viewerModeration.get("status"))) {
        fail("permission-denied", "This viewer is blocked or removed from your Live room.");
      }
    }
    const guestProfile = await requireLiveUser(guestUid);
    const invitationRef = db.collection("liveArenaGuestInvitations").doc();
    const guestRef = roomRef(roomId).collection("guests").doc(guestUid);
    await db.runTransaction(async (tx) => {
      const [freshRoom, freshGuest, activeGuests] = await Promise.all([
        tx.get(roomRef(roomId)),
        tx.get(guestRef),
        tx.get(roomRef(roomId).collection("guests").where("status", "in", ["invited", "accepted"]))
      ]);
      if (!freshRoom.exists || freshRoom.get("status") !== "live" || freshRoom.get("hostUid") !== uid) {
        fail("failed-precondition", "The Live room changed. Refresh and try again.");
      }
      if (freshGuest.exists && ["invited", "accepted"].includes(freshGuest.get("status"))) {
        fail("already-exists", "This creator already has an active guest invitation.");
      }
      if (activeGuests.size >= 3) fail("resource-exhausted", "A Live room can have up to three invited guests.");
      tx.set(guestRef, { uid: guestUid, displayName: String(guestProfile.name || "Live Creator").slice(0, 60),
        status: "invited", invitedBy: uid, invitationId: invitationRef.id,
        createdAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      tx.create(invitationRef, { roomId, hostUid: uid, invitedUid: guestUid, status: "invited",
        createdAt: FieldValue.serverTimestamp(), expiresAt: new Date(Date.now() + 5 * 60 * 1000) });
    });
    return { success: true, invitationId: invitationRef.id, guestName: String(guestProfile.name || "Live Creator"), guestLiveId };
  });

  const listLiveArenaGuestInvitations = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-guest-invitations", uid, 90, 60 * 60 * 1000);
    const snap = await db.collection("liveArenaGuestInvitations").where("invitedUid", "==", uid).limit(50).get();
    const pendingDocs = snap.docs.filter((doc) => doc.get("status") === "invited")
      .sort((a, b) => {
        const at = a.get("createdAt") && typeof a.get("createdAt").toMillis === "function" ? a.get("createdAt").toMillis() : 0;
        const bt = b.get("createdAt") && typeof b.get("createdAt").toMillis === "function" ? b.get("createdAt").toMillis() : 0;
        return bt - at;
      }).slice(0, 20);
    const invitations = await Promise.all(pendingDocs.map(async (doc) => {
      const d = doc.data();
      const [room, host] = await Promise.all([roomRef(d.roomId).get(), liveUserRef(d.hostUid).get()]);
      if (!room.exists || room.get("status") !== "live" ||
          (d.expiresAt && typeof d.expiresAt.toMillis === "function" && d.expiresAt.toMillis() <= Date.now())) return null;
      return { invitationId: doc.id, roomId: d.roomId, roomTitle: String(room.get("title") || "Live").slice(0, 100),
        hostUid: d.hostUid, hostName: String(host.get("name") || "Live Creator").slice(0, 60) };
    }));
    return { invitations: invitations.filter(Boolean) };
  });

  const respondToLiveArenaGuestInvite = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-guest-response", uid, 30, 60 * 60 * 1000);
    const invitationId = request.data && request.data.invitationId;
    const decision = request.data && request.data.decision;
    if (typeof invitationId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(invitationId) ||
        !["accept", "decline"].includes(decision)) fail("invalid-argument", "Invalid guest invitation response.");
    const invitationRef = db.collection("liveArenaGuestInvitations").doc(invitationId);
    return db.runTransaction(async (tx) => {
      const invitation = await tx.get(invitationRef);
      if (!invitation.exists || invitation.get("invitedUid") !== uid) fail("permission-denied", "This invitation is not for you.");
      if (invitation.get("status") !== "invited") fail("failed-precondition", "This invitation has already been answered.");
      const roomId = invitation.get("roomId");
      const room = await tx.get(roomRef(roomId));
      const guestRef = roomRef(roomId).collection("guests").doc(uid);
      const guest = await tx.get(guestRef);
      const expiresAt = invitation.get("expiresAt");
      if (!room.exists || room.get("status") !== "live" ||
          (expiresAt && typeof expiresAt.toMillis === "function" && expiresAt.toMillis() <= Date.now())) {
        tx.update(invitationRef, { status: "expired", updatedAt: FieldValue.serverTimestamp() });
        if (guest.exists) tx.update(guestRef, { status: "expired", updatedAt: FieldValue.serverTimestamp() });
        return { success: false, status: "expired" };
      }
      if (!guest.exists || guest.get("invitationId") !== invitationId || guest.get("status") !== "invited") {
        fail("failed-precondition", "The guest invitation is no longer active.");
      }
      if (decision === "accept") {
        const activeGuests = await tx.get(roomRef(roomId).collection("guests").where("status", "==", "accepted"));
        if (activeGuests.size >= 3) fail("resource-exhausted", "This Live already has three guests.");
      }
      const status = decision === "accept" ? "accepted" : "declined";
      tx.update(invitationRef, { status, respondedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      tx.update(guestRef, { status, respondedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      return { success: true, status, roomId };
    });
  });

  const removeLiveArenaGuest = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10, secrets: [LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL] }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-remove-guest", uid, 30, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    const guestUid = request.data && request.data.guestUid;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId) ||
        typeof guestUid !== "string" || !/^[A-Za-z0-9:_-]{1,128}$/.test(guestUid)) fail("invalid-argument", "Invalid guest removal request.");
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    if (room.get("hostUid") !== uid) fail("permission-denied", "Only the Live host can remove guests.");
    const guestRef = roomRef(roomId).collection("guests").doc(guestUid);
    const guest = await guestRef.get();
    if (!guest.exists || !["invited", "accepted"].includes(guest.get("status"))) fail("not-found", "Active guest not found.");
    if (guest.get("status") === "accepted") {
      const apiKey = LIVEKIT_API_KEY.value();
      const apiSecret = LIVEKIT_API_SECRET.value();
      const serverUrl = LIVEKIT_URL.value();
      if (!apiKey || !apiSecret || !serverUrl || !/^wss:\/\//.test(serverUrl)) {
        fail("failed-precondition", "LiveKit server configuration is incomplete.");
      }
      try {
        const { RoomServiceClient } = require("livekit-server-sdk");
        const roomService = new RoomServiceClient(serverUrl, apiKey, apiSecret);
        await roomService.removeParticipant("live_arena_" + roomId, guestUid);
      } catch (error) {
        console.error("Live Arena guest disconnect failed", { roomId, guestUid, message: error && error.message });
        fail("internal", "Could not disconnect this guest from LiveKit. Please try again.");
      }
    }
    await guestRef.update({ status: "removed", removedBy: uid, updatedAt: FieldValue.serverTimestamp() });
    return { success: true, guestUid };
  });

  const listLiveArenaGuests = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-list-guests", uid, 300, 60 * 60 * 1000);
    const roomId = request.data && request.data.roomId;
    if (typeof roomId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(roomId)) {
      fail("invalid-argument", "Invalid Live room.");
    }
    const room = await roomRef(roomId).get();
    if (!room.exists || room.get("status") !== "live") fail("not-found", "Live room is not active.");
    if (room.get("hostUid") !== uid) fail("permission-denied", "Only the Live host can view the guest roster.");
    const snap = await roomRef(roomId).collection("guests").limit(20).get();
    const guests = snap.docs
      .filter((doc) => ["invited", "accepted"].includes(doc.get("status")))
      .map((doc) => ({
        uid: doc.id,
        name: String(doc.get("displayName") || "Live Creator").slice(0, 60),
        status: doc.get("status")
      }));
    return { guests };
  });

  const getLiveArenaCreatorAnalytics = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-creator-analytics", uid, 20, 60 * 60 * 1000);
    const snap = await ledgerCollection.where("uid", "==", uid).where("currency", "==", "diamond").limit(500).get();
    const roomsSnap = await db.collection("liveArenaRooms").where("hostUid", "==", uid).limit(200).get();
    const roomAnalytics = calculateCreatorRoomAnalytics(roomsSnap.docs.map((doc) => doc.data()));
    const cutoff = Date.now() - 7 * 24 * 60 * 60 * 1000;
    let diamondsAllTime = 0;
    let diamonds7d = 0;
    let giftsReceivedAllTime = 0;
    let giftsReceived7d = 0;
    for (const doc of snap.docs) {
      const row = doc.data();
      const delta = Number.isSafeInteger(row.delta) && row.delta > 0 ? row.delta : 0;
      const createdAt = row.createdAt && typeof row.createdAt.toMillis === "function" ? row.createdAt.toMillis() : 0;
      if (delta > 0) {
        diamondsAllTime += delta;
        giftsReceivedAllTime += 1;
        if (createdAt >= cutoff) {
          diamonds7d += delta;
          giftsReceived7d += 1;
        }
      }
    }
    return {
      periodDays: 7, diamondsAllTime, diamonds7d,
      giftsReceivedAllTime, giftsReceived7d,
      transactionsScanned: snap.size, mayBePartial: snap.size === 500,
      ...roomAnalytics, roomsScanned: roomsSnap.size, roomsMayBePartial: roomsSnap.size === 200
    };
  });

  const getLiveArenaLeaderboard = onCall({ region: REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
    const uid = requireUid(request);
    await requireLiveUser(uid);
    await consumeRateLimit("live-arena-leaderboard", uid, 30, 60 * 60 * 1000);
    const wallets = await db.collection("liveArenaWallets")
      .orderBy("diamondBalance", "desc").limit(25).get();
    const entries = await Promise.all(wallets.docs.map(async (walletDoc) => {
      const diamonds = walletDoc.get("diamondBalance");
      if (!Number.isSafeInteger(diamonds) || diamonds <= 0) return null;
      const profile = await liveUserRef(walletDoc.id).get();
      if (!profile.exists || profile.get("status") !== "active") return null;
      return {
        uid: walletDoc.id,
        name: String(profile.get("name") || "Live Creator").slice(0, 60),
        profilePhotoUrl: typeof profile.get("profilePhotoUrl") === "string" ? profile.get("profilePhotoUrl") : "",
        diamonds
      };
    }));
    return {
      period: "all_time",
      leaderboard: entries.filter(Boolean).sort((a, b) => b.diamonds - a.diamonds)
        .slice(0, 25).map((entry, index) => ({ rank: index + 1, ...entry }))
    };
  });

  return { registerLiveArenaUser, submitCreatorKyc, getLiveArenaUserProfile, getLiveArenaViewerProfile, getLiveArenaWallet, listLiveArenaWalletTransactions, listLiveArenaRoomGiftActivity, getLiveArenaGiftCatalog, getLiveArenaCreatorAnalytics, getLiveArenaLeaderboard, inviteLiveArenaGuest, listLiveArenaGuestInvitations, respondToLiveArenaGuestInvite, removeLiveArenaGuest, listLiveArenaGuests, setLiveArenaModerator,
    createLiveArenaBattle, listLiveArenaBattles, respondToLiveArenaBattle, startLiveArenaBattle, passLiveArenaDebateTurn, endLiveArenaBattle, sendLiveArenaGift,
    startLiveArenaRoom, activateLiveArenaRoom, deleteLiveArenaRoom, updateLiveArenaRoomSettings, getLiveArenaRoomSettings, getLiveArenaRoomStatus, getLiveArenaRoomAudience, listLiveArenaRooms, joinLiveArenaRoom, leaveLiveArenaRoom, endLiveArenaRoom, sendLiveArenaChatMessage, listLiveArenaChatMessages, reportLiveArenaContent, listLiveArenaReports, reviewLiveArenaReport, moderateLiveArenaViewer, listLiveArenaModeration, listLiveArenaModerationAudit, updateLiveArenaTask, getLiveArenaTask, listLiveArenaTaskHistory, endLiveArenaTask, createLiveArenaPoll, listLiveArenaPolls, voteLiveArenaPoll, closeLiveArenaPoll, requestCreatorRedeem };
};

module.exports.isLiveArenaViewerSessionActive = isLiveArenaViewerSessionActive;
module.exports.isLiveArenaGiftSenderAuthorized = isLiveArenaGiftSenderAuthorized;
module.exports.normalizeLiveChatText = normalizeLiveChatText;
module.exports.isLiveChatTextAllowed = isLiveChatTextAllowed;
module.exports.isValidLiveArenaProfileAge = isValidLiveArenaProfileAge;
module.exports.calculateGiftEconomics = calculateGiftEconomics;
module.exports.isValidLiveArenaGiftQuantity = isValidLiveArenaGiftQuantity;
module.exports.calculateWinner = calculateWinner;
module.exports.calculateCreatorRoomAnalytics = calculateCreatorRoomAnalytics;
module.exports.buildLiveArenaTaskArchive = buildLiveArenaTaskArchive;
module.exports.calculateLiveEntryEconomics = (coins) => {
  safePositiveInt(coins, "Private Live entry fee", 100000);
  const creatorDiamonds = Math.floor((coins * CREATOR_SHARE_BPS) / 10000);
  return { coins, creatorDiamonds, platformCoins: coins - creatorDiamonds };
};
