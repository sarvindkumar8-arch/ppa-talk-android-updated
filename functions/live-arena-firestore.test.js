"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { isLiveArenaViewerSessionActive, isLiveArenaGiftSenderAuthorized, isValidLiveArenaProfileAge, calculateGiftEconomics, isValidLiveArenaGiftQuantity, calculateWinner, calculateLiveEntryEconomics, calculateCreatorRoomAnalytics, buildLiveArenaTaskArchive, normalizeLiveChatText, isLiveChatTextAllowed } = require("./live-arena-firestore");

test("Live Arena profile accepts self-declared ages without an 18+ onboarding gate", () => {
  assert.equal(isValidLiveArenaProfileAge(1), true);
  assert.equal(isValidLiveArenaProfileAge(17), true);
  assert.equal(isValidLiveArenaProfileAge(18), true);
  assert.equal(isValidLiveArenaProfileAge(120), true);
  assert.equal(isValidLiveArenaProfileAge(0), false);
  assert.equal(isValidLiveArenaProfileAge(121), false);
  assert.equal(isValidLiveArenaProfileAge("18"), false);
});

test("gift economics applies 70 percent creator share using integer arithmetic", () => {
  assert.deepEqual(calculateGiftEconomics(10, 3), { coins: 30, diamonds: 21 });
});
test("gift quantity supports quick and custom quantities up to 1000 in the callable validator", () => {
  for (const quantity of [1, 3, 5, 10, 15, 20, 25, 30, 50, 100, 500, 1000]) {
    assert.equal(isValidLiveArenaGiftQuantity(quantity), true);
  }
  assert.equal(isValidLiveArenaGiftQuantity(0), false);
  assert.equal(isValidLiveArenaGiftQuantity(1001), false);
  assert.equal(isValidLiveArenaGiftQuantity(100), true);
  assert.equal(isValidLiveArenaGiftQuantity(1000), true);
  assert.deepEqual(calculateGiftEconomics(10, 100), { coins: 1000, diamonds: 700 });
  assert.deepEqual(calculateGiftEconomics(10, 1000), { coins: 10000, diamonds: 7000 });
  assert.throws(() => calculateGiftEconomics(10, 1001));
});
test("battle winner is calculated from server scores; tie has no winner", () => {
  assert.equal(calculateWinner(10, 8), "hostA");
  assert.equal(calculateWinner(8, 10), "hostB");
  assert.equal(calculateWinner(10, 10), null);
});

test("private live entry splits 70 percent to creator and 30 percent to platform", () => {
  assert.deepEqual(calculateLiveEntryEconomics(100), {
    coins: 100, creatorDiamonds: 70, platformCoins: 30
  });
});
test("private live entry uses integer-safe remainder for odd amounts", () => {
  assert.deepEqual(calculateLiveEntryEconomics(3), {
    coins: 3, creatorDiamonds: 2, platformCoins: 1
  });
});
test("private live entry rejects zero and oversized fees", () => {
  assert.throws(() => calculateLiveEntryEconomics(0));
  assert.throws(() => calculateLiveEntryEconomics(100001));
});

test("Live Arena chat filter normalizes spacing and common leetspeak", () => {
  assert.equal(normalizeLiveChatText("f.u.c.k"), "fuck");
  assert.equal(isLiveChatTextAllowed("f u c k"), false);
  assert.equal(isLiveChatTextAllowed("f4ck"), false);
  assert.equal(isLiveChatTextAllowed("Nice live!"), true);
});

test("Live Arena chat filter preserves Unicode letters and blocks Hindi abusive terms", () => {
  assert.equal(normalizeLiveChatText("चूतिया"), "चूतिया");
  assert.equal(isLiveChatTextAllowed("चूतिया"), false);
  assert.equal(isLiveChatTextAllowed("बहनचोद"), false);
  assert.equal(isLiveChatTextAllowed("यह लाइव बहुत अच्छा है"), true);
});
test("Live Arena chat filter includes additional language coverage", () => {
  assert.equal(isLiveChatTextAllowed("mierda"), false);
  assert.equal(isLiveChatTextAllowed("joder"), false);
  assert.equal(isLiveChatTextAllowed("Great stream"), true);
});

test("Live Arena viewer session tracking makes leave idempotent and allows reconnect without losing paid access", () => {
  assert.equal(isLiveArenaViewerSessionActive({ paidCoins: 50 }), true);
  assert.equal(isLiveArenaViewerSessionActive({ paidCoins: 50, activeInRoom: true }), true);
  assert.equal(isLiveArenaViewerSessionActive({ paidCoins: 50, activeInRoom: false }), false);
  assert.equal(isLiveArenaViewerSessionActive({ paidCoins: 0, activeInRoom: false }), false);
});

test("Live Arena gifts require an active room viewer or a battle participant", () => {
  assert.equal(isLiveArenaGiftSenderAuthorized({
    senderUid: "viewer-1", senderHasActiveAccess: true, isBattleRoom: false
  }), true);
  assert.equal(isLiveArenaGiftSenderAuthorized({
    senderUid: "host-a", senderHasActiveAccess: false, isBattleRoom: true,
    battleHostAUid: "host-a", battleHostBUid: "host-b"
  }), true);
  assert.equal(isLiveArenaGiftSenderAuthorized({
    senderUid: "host-b", senderHasActiveAccess: false, isBattleRoom: true,
    battleHostAUid: "host-a", battleHostBUid: "host-b"
  }), true);
  assert.equal(isLiveArenaGiftSenderAuthorized({
    senderUid: "outsider", senderHasActiveAccess: false, isBattleRoom: true,
    battleHostAUid: "host-a", battleHostBUid: "host-b"
  }), false);
  assert.equal(isLiveArenaGiftSenderAuthorized({
    senderUid: "viewer-1", senderHasActiveAccess: false, isBattleRoom: false
  }), false);
});

test("creator analytics calculates real Live session counts and durations for all-time and seven days", () => {
  const now = Date.UTC(2026, 11, 22, 12, 0, 0);
  const stats = calculateCreatorRoomAnalytics([
    { createdAt: new Date(now - 2 * 60 * 60 * 1000), endedAt: new Date(now - 60 * 60 * 1000) },
    { createdAt: new Date(now - 3 * 24 * 60 * 60 * 1000), endedAt: new Date(now - 3 * 24 * 60 * 60 * 1000 + 30 * 60 * 1000) },
    { createdAt: new Date(now - 10 * 24 * 60 * 60 * 1000), endedAt: new Date(now - 10 * 24 * 60 * 60 * 1000 + 45 * 60 * 1000) }
  ], now);
  assert.deepEqual(stats, {
    liveSessionsAllTime: 3, liveSessions7d: 2,
    liveMinutesAllTime: 135, liveMinutes7d: 90
  });
});

test("creator analytics counts an active Live session up to now and ignores invalid negative durations", () => {
  const now = Date.UTC(2026, 11, 22, 12, 0, 0);
  const stats = calculateCreatorRoomAnalytics([
    { createdAt: new Date(now - 25 * 60 * 1000) },
    { createdAt: new Date(now + 10 * 60 * 1000), endedAt: new Date(now) }
  ], now);
  assert.deepEqual(stats, {
    liveSessionsAllTime: 2, liveSessions7d: 1,
    liveMinutesAllTime: 25, liveMinutes7d: 25
  });
});

test("ending a Battle archives its active Live task with a battle-ended reason", () => {
  const endedAt = new Date("2026-12-22T12:00:00Z");
  const archived = buildLiveArenaTaskArchive({
    taskId: "task-1", title: "Gift goal", status: "active", progressCoins: 40, targetCoins: 100
  }, endedAt, "battle_ended");
  assert.deepEqual(archived, {
    taskId: "task-1", title: "Gift goal", status: "ended", progressCoins: 40,
    targetCoins: 100, endedAt, endedReason: "battle_ended"
  });
});

test("ending a Battle preserves a completed Live task and its completion timestamp", () => {
  const completedAt = new Date("2026-12-22T11:55:00Z");
  const archived = buildLiveArenaTaskArchive({
    taskId: "task-2", status: "completed", completedAt, progressCoins: 100, targetCoins: 100
  }, new Date("2026-12-22T12:00:00Z"), "battle_ended");
  assert.equal(archived.status, "completed");
  assert.equal(archived.endedAt, completedAt);
  assert.equal(archived.endedReason, undefined);
});

test("ending a Battle does not create a task history entry when no task is active or completed", () => {
  assert.equal(buildLiveArenaTaskArchive(null, new Date(), "battle_ended"), null);
  assert.equal(buildLiveArenaTaskArchive({ status: "ended" }, new Date(), "battle_ended"), null);
});
