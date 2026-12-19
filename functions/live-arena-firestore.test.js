"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { calculateGiftEconomics, calculateWinner } = require("./live-arena-firestore");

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
