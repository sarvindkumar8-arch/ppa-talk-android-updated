"use strict";

const ALLOWED_CURRENCIES = Object.freeze(["coin", "diamond"]);
const VALID_ADMIN_ROLES = Object.freeze(["finance", "super_admin"]);

function canManageFinancialAdjustments(claims = {}) {
  return claims.admin === true && VALID_ADMIN_ROLES.includes(claims.adminRole);
}

function validateFinancialAdjustment({ targetUid, currency, delta, reason }) {
  if (typeof targetUid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(targetUid)) {
    throw new TypeError("Target user ID is invalid.");
  }
  if (!ALLOWED_CURRENCIES.includes(currency)) {
    throw new TypeError("Currency must be coin or diamond.");
  }
  if (!Number.isSafeInteger(delta) || delta === 0) {
    throw new TypeError("Adjustment must be a non-zero safe integer.");
  }
  if (typeof reason !== "string" || reason.trim().length < 10 || reason.trim().length > 500) {
    throw new TypeError("Reason must be 10 to 500 characters.");
  }
  return { targetUid, currency, delta, reason: reason.trim() };
}

function calculateAdjustedBalance(currentBalance, delta) {
  const current = currentBalance === undefined || currentBalance === null ? 0 : currentBalance;
  if (!Number.isSafeInteger(current) || current < 0) {
    throw new RangeError("Current wallet balance is invalid.");
  }
  if (!Number.isSafeInteger(delta) || delta === 0) {
    throw new RangeError("Adjustment must be a non-zero safe integer.");
  }
  const next = current + delta;
  if (!Number.isSafeInteger(next) || next < 0) {
    throw new RangeError("Adjustment would make the wallet balance invalid or negative.");
  }
  return next;
}

function canReviewFinancialAdjustment(requesterUid, reviewerUid) {
  return typeof requesterUid === "string" &&
    typeof reviewerUid === "string" &&
    requesterUid.length > 0 &&
    reviewerUid.length > 0 &&
    requesterUid !== reviewerUid;
}

module.exports = {
  ALLOWED_CURRENCIES,
  VALID_ADMIN_ROLES,
  canManageFinancialAdjustments,
  validateFinancialAdjustment,
  calculateAdjustedBalance,
  canReviewFinancialAdjustment
};
