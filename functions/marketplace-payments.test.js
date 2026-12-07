"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  hmacSha256Hex,
  verifyPaymentSignature,
  verifyWebhookSignature,
  toAmountPaise
} = require("./marketplace-payments");

const secret = "test_secret_only_for_unit_tests";

test("payment signature accepts the exact server order and payment pair", () => {
  const signature = hmacSha256Hex("order_test_123|pay_test_456", secret);
  assert.equal(verifyPaymentSignature("order_test_123", "pay_test_456", signature, secret), true);
});

test("payment signature rejects tampered order, payment, and malformed signature", () => {
  const signature = hmacSha256Hex("order_test_123|pay_test_456", secret);
  assert.equal(verifyPaymentSignature("order_other", "pay_test_456", signature, secret), false);
  assert.equal(verifyPaymentSignature("order_test_123", "pay_other", signature, secret), false);
  assert.equal(verifyPaymentSignature("order_test_123", "pay_test_456", "not-a-signature", secret), false);
});

test("webhook signature validates exact raw bytes", () => {
  const raw = Buffer.from('{"event":"payment.captured"}');
  const signature = hmacSha256Hex(raw.toString("utf8"), secret);
  assert.equal(verifyWebhookSignature(raw, signature, secret), true);
  assert.equal(verifyWebhookSignature(Buffer.from('{"event":"payment.failed"}'), signature, secret), false);
});

test("amount conversion uses INR paise and rejects invalid values", () => {
  assert.equal(toAmountPaise(10), 1000);
  assert.equal(toAmountPaise(10.25), 1025);
  assert.equal(toAmountPaise(0), null);
  assert.equal(toAmountPaise(-1), null);
  assert.equal(toAmountPaise("not-a-price"), null);
});

