"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { isLiveArenaAdult, calculateGiftEconomics, calculateWinner, calculateLiveEntryEconomics } = require("./live-arena-firestore");\n\ntest("Live Arena age gate requires an adult age", () => {\n  assert.equal(isLiveArenaAdult(17), false);\n  assert.equal(isLiveArenaAdult(18), true);\n  assert.equal(isLiveArenaAdult(120), true);\n  assert.equal(isLiveArenaAdult(121), false);\n  assert.equal(isLiveArenaAdult("18"), false);\n});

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
