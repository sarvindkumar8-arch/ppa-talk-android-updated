"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  calculateWithdrawalQuote,
  calculateAgeFromDateOfBirth,
  validateKycSubmission,
  validatePayoutDestination
} = require("./admin-payout-workflows");

test("withdrawal slabs apply one rate to the full request quantity with no extra fee", () => {
  assert.deepEqual(calculateWithdrawalQuote(1000), {
    diamonds: 1000, slabMin: 1, slabMax: 10000,
    paisePerDiamond: 30, amountPaise: 30000, feePaise: 0
  });
  assert.equal(calculateWithdrawalQuote(10000).amountPaise, 300000);
  assert.equal(calculateWithdrawalQuote(10001).amountPaise, 350035);
  assert.equal(calculateWithdrawalQuote(100000).amountPaise, 3500000);
  assert.equal(calculateWithdrawalQuote(100001).amountPaise, 4000040);
  assert.equal(calculateWithdrawalQuote(100001).paisePerDiamond, 40);
  assert.throws(() => calculateWithdrawalQuote(999), /1,000/);
  assert.throws(() => calculateWithdrawalQuote(1000.5), /1,000/);
});

test("age calculation uses exact birthday and rejects invalid or future dates", () => {
  const today = new Date("2026-12-25T00:00:00.000Z");
  assert.equal(calculateAgeFromDateOfBirth("2008-12-25", today), 18);
  assert.equal(calculateAgeFromDateOfBirth("2008-12-26", today), 17);
  assert.equal(calculateAgeFromDateOfBirth("2000-02-29", new Date("2026-02-28T00:00:00.000Z")), 25);
  assert.equal(calculateAgeFromDateOfBirth("2027-01-01", today), null);
  assert.equal(calculateAgeFromDateOfBirth("2001-02-30", today), null);
});

test("KYC requires a legal name, valid DOB and owned private document paths", () => {
  const valid = validateKycSubmission({
    uid: "user_123",
    legalName: "Legal Name",
    dateOfBirth: "1990-01-01",
    documents: [{ label: "Government identity document", storagePath: "creator-kyc/user_123/id-front.pdf" }]
  });
  assert.equal(valid.legalName, "Legal Name");
  assert.throws(() => validateKycSubmission({
    uid: "user_123", legalName: "Legal Name", dateOfBirth: "1990-01-01",
    documents: [{ label: "ID", storagePath: "creator-kyc/other-user/id.pdf" }]
  }), /invalid/);
});

test("payout destination validates UPI or Indian bank transfer details", () => {
  assert.equal(validatePayoutDestination({ payoutMethod: "upi", upiId: "creator@upi" }).payoutDetails.upiId, "creator@upi");
  const bank = validatePayoutDestination({
    payoutMethod: "bank",
    bankAccount: { accountHolderName: "Legal Name", bankName: "Example Bank", accountNumber: "123456789012", ifsc: "HDFC0001234" }
  });
  assert.equal(bank.payoutDetails.accountNumber, "123456789012");
  assert.throws(() => validatePayoutDestination({ payoutMethod: "upi", upiId: "invalid" }), /UPI/);
  assert.throws(() => validatePayoutDestination({ payoutMethod: "bank", bankAccount: {} }), /bank holder/);
});
