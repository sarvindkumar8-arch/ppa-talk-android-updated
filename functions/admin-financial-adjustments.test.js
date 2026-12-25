"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  canManageFinancialAdjustments,
  validateFinancialAdjustment,
  calculateAdjustedBalance,
  canReviewFinancialAdjustment
} = require("./admin-financial-adjustments");

test("only active Finance and Super Admin claims can manage financial adjustments", () => {
  assert.equal(canManageFinancialAdjustments({ admin: true, adminRole: "finance" }), true);
  assert.equal(canManageFinancialAdjustments({ admin: true, adminRole: "super_admin" }), true);
  assert.equal(canManageFinancialAdjustments({ admin: true, adminRole: "kyc" }), false);
  assert.equal(canManageFinancialAdjustments({ admin: false, adminRole: "finance" }), false);
  assert.equal(canManageFinancialAdjustments({ adminRole: "super_admin" }), false);
});

test("financial adjustment input accepts only a valid target, coin/diamond currency, signed integer and reason", () => {
  assert.deepEqual(validateFinancialAdjustment({
    targetUid: "user_123", currency: "coin", delta: -25, reason: "Correct duplicate coin credit"
  }), {
    targetUid: "user_123", currency: "coin", delta: -25, reason: "Correct duplicate coin credit"
  });
  assert.throws(() => validateFinancialAdjustment({
    targetUid: "user_123", currency: "rupee", delta: 25, reason: "Valid reason for correction"
  }), /Currency/);
  assert.throws(() => validateFinancialAdjustment({
    targetUid: "user_123", currency: "diamond", delta: 0, reason: "Valid reason for correction"
  }), /non-zero/);
  assert.throws(() => validateFinancialAdjustment({
    targetUid: "user_123", currency: "coin", delta: 1.5, reason: "Valid reason for correction"
  }), /non-zero/);
  assert.throws(() => validateFinancialAdjustment({
    targetUid: "user_123", currency: "coin", delta: 5, reason: "short"
  }), /Reason/);
});

test("wallet adjustment arithmetic never allows negative or unsafe balances", () => {
  assert.equal(calculateAdjustedBalance(100, -25), 75);
  assert.equal(calculateAdjustedBalance(100, 25), 125);
  assert.equal(calculateAdjustedBalance(undefined, 25), 25);
  assert.throws(() => calculateAdjustedBalance(10, -11), /negative/);
  assert.throws(() => calculateAdjustedBalance(Number.MAX_SAFE_INTEGER, 1), /invalid or negative/);
  assert.throws(() => calculateAdjustedBalance(-1, 1), /invalid/);
});

test("the requester cannot approve or reject their own adjustment", () => {
  assert.equal(canReviewFinancialAdjustment("admin-a", "admin-b"), true);
  assert.equal(canReviewFinancialAdjustment("admin-a", "admin-a"), false);
  assert.equal(canReviewFinancialAdjustment("", "admin-b"), false);
});
