"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { isValidLiveArenaProfileAge, calculateGiftEconomics, calculateWinner, calculateLiveEntryEconomics, normalizeLiveChatText, isLiveChatTextAllowed } = require("./live-arena-firestore");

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
test("gift quantity is bounded", () => {
  assert.throws(() => calculateGiftEconomics(10, 100));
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
