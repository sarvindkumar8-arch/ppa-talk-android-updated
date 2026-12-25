"use strict";

const MIN_WITHDRAWAL_DIAMONDS = 1000;
const WITHDRAWAL_SLABS = Object.freeze([
  { min: 1, max: 10000, paisePerDiamond: 30 },
  { min: 10001, max: 100000, paisePerDiamond: 35 },
  { min: 100001, max: Number.MAX_SAFE_INTEGER, paisePerDiamond: 40 }
]);

function calculateWithdrawalQuote(diamonds) {
  if (!Number.isSafeInteger(diamonds) || diamonds < MIN_WITHDRAWAL_DIAMONDS) {
    throw new TypeError("Minimum withdrawal is 1,000 Diamonds.");
  }
  const slab = WITHDRAWAL_SLABS.find((item) => diamonds >= item.min && diamonds <= item.max);
  if (!slab) throw new RangeError("Withdrawal quantity is outside the supported range.");
  const amountPaise = diamonds * slab.paisePerDiamond;
  if (!Number.isSafeInteger(amountPaise)) throw new RangeError("Withdrawal amount is too large.");
  return {
    diamonds,
    slabMin: slab.min,
    slabMax: slab.max,
    paisePerDiamond: slab.paisePerDiamond,
    amountPaise,
    feePaise: 0
  };
}

function calculateAgeFromDateOfBirth(dateOfBirth, today = new Date()) {
  if (typeof dateOfBirth !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(dateOfBirth)) return null;
  const [year, month, day] = dateOfBirth.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) return null;
  const now = new Date(Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate()));
  if (date.getTime() > now.getTime()) return null;
  let age = now.getUTCFullYear() - year;
  if (now.getUTCMonth() < month - 1 || (now.getUTCMonth() === month - 1 && now.getUTCDate() < day)) age -= 1;
  return age;
}

function validateKycSubmission({ legalName, dateOfBirth, documents, uid }) {
  if (typeof legalName !== "string" || legalName.trim().length < 2 || legalName.trim().length > 120) {
    throw new TypeError("Enter the legal name shown on the identity document.");
  }
  if (!calculateAgeFromDateOfBirth(dateOfBirth)) {
    throw new TypeError("Enter a valid date of birth from the identity document.");
  }
  if (!Array.isArray(documents) || documents.length < 1 || documents.length > 5) {
    throw new TypeError("Attach 1 to 5 identity/KYC documents.");
  }
  const normalized = documents.map((doc) => {
    if (!doc || typeof doc.label !== "string" || doc.label.trim().length < 2 || doc.label.trim().length > 60 ||
        typeof doc.storagePath !== "string" ||
        !doc.storagePath.startsWith("creator-kyc/" + uid + "/") ||
        !/^creator-kyc\/[A-Za-z0-9_-]{1,128}\/[A-Za-z0-9_-]{1,100}\.(pdf|jpg|jpeg|png|webp)$/i.test(doc.storagePath)) {
      throw new TypeError("A KYC document reference is invalid.");
    }
    return { label: doc.label.trim(), storagePath: doc.storagePath };
  });
  if (new Set(normalized.map((doc) => doc.storagePath)).size !== normalized.length) {
    throw new TypeError("The same KYC document cannot be attached more than once.");
  }
  return { legalName: legalName.trim(), dateOfBirth, documents: normalized };
}

function validatePayoutDestination({ payoutMethod, upiId, bankAccount }) {
  if (payoutMethod === "upi") {
    if (typeof upiId !== "string" || !/^[A-Za-z0-9._-]{2,100}@[A-Za-z]{2,64}$/.test(upiId.trim())) {
      throw new TypeError("Enter a valid UPI ID.");
    }
    return { payoutMethod: "upi", payoutDetails: { upiId: upiId.trim() } };
  }
  if (payoutMethod === "bank") {
    const holder = typeof bankAccount?.accountHolderName === "string" ? bankAccount.accountHolderName.trim() : "";
    const accountNumber = typeof bankAccount?.accountNumber === "string" ? bankAccount.accountNumber.replace(/\s/g, "") : "";
    const ifsc = typeof bankAccount?.ifsc === "string" ? bankAccount.ifsc.trim().toUpperCase() : "";
    const bankName = typeof bankAccount?.bankName === "string" ? bankAccount.bankName.trim() : "";
    if (holder.length < 2 || holder.length > 120 || bankName.length < 2 || bankName.length > 100 ||
        !/^\d{6,18}$/.test(accountNumber) || !/^[A-Z]{4}0[A-Z0-9]{6}$/.test(ifsc)) {
      throw new TypeError("Enter a valid bank holder name, bank name, account number and IFSC.");
    }
    return {
      payoutMethod: "bank",
      payoutDetails: { accountHolderName: holder, bankName, accountNumber, ifsc }
    };
  }
  throw new TypeError("Choose UPI or bank transfer as the payout method.");
}

module.exports = {
  MIN_WITHDRAWAL_DIAMONDS,
  WITHDRAWAL_SLABS,
  calculateWithdrawalQuote,
  calculateAgeFromDateOfBirth,
  validateKycSubmission,
  validatePayoutDestination
};
