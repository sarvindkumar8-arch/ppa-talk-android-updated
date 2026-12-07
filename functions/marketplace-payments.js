"use strict";

const { createHmac, timingSafeEqual } = require("node:crypto");

function hmacSha256Hex(message, secret) {
  if (typeof message !== "string" || typeof secret !== "string" || !secret) {
    throw new TypeError("Message and secret are required.");
  }
  return createHmac("sha256", secret).update(message, "utf8").digest("hex");
}

function safeHexEqual(expectedHex, suppliedHex) {
  if (typeof expectedHex !== "string" || typeof suppliedHex !== "string" ||
      !/^[a-f0-9]{64}$/i.test(expectedHex) || !/^[a-f0-9]{64}$/i.test(suppliedHex)) {
    return false;
  }
  const expected = Buffer.from(expectedHex, "hex");
  const supplied = Buffer.from(suppliedHex, "hex");
  return expected.length === supplied.length && timingSafeEqual(expected, supplied);
}

function verifyPaymentSignature(orderId, paymentId, signature, secret) {
  if (!orderId || !paymentId || !signature || !secret) return false;
  return safeHexEqual(hmacSha256Hex(orderId + "|" + paymentId, secret), signature);
}

function verifyWebhookSignature(rawBody, signature, secret) {
  if (!Buffer.isBuffer(rawBody) || !signature || !secret) return false;
  const expected = createHmac("sha256", secret).update(rawBody).digest();
  if (!/^[a-f0-9]{64}$/i.test(signature)) return false;
  const supplied = Buffer.from(signature, "hex");
  return supplied.length === expected.length && timingSafeEqual(expected, supplied);
}

function toAmountPaise(value) {
  const amount = Number(value);
  if (!Number.isFinite(amount) || amount <= 0) return null;
  const paise = Math.round((amount + Number.EPSILON) * 100);
  return Number.isSafeInteger(paise) && paise > 0 ? paise : null;
}

module.exports = {
  hmacSha256Hex,
  safeHexEqual,
  verifyPaymentSignature,
  verifyWebhookSignature,
  toAmountPaise
};
