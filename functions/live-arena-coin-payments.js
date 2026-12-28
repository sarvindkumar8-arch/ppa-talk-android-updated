// Live Arena Coin Razorpay functions are intentionally kept out of the default
// Firebase Functions entry point until the Razorpay merchant account is active.
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp, getApps } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { createHash } = require("node:crypto");
const { verifyPaymentSignature } = require("./marketplace-payments");
if (getApps().length === 0) initializeApp();
const db = getFirestore();
const REGION = "asia-south1";
const RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
const RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");
async function consumeRateLimit(scope, identity, limit, windowMs) {
  const bucket = Math.floor(Date.now() / windowMs);
  const id = createHash("sha256").update(scope + ":" + identity).digest("hex");
  const ref = db.collection("serverRateLimits").doc(id);
  const now = Date.now();
  await db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const previous = snapshot.exists ? snapshot.data() : {};
    const count = Number(previous.windowStart || 0) === bucket ? Number(previous.count || 0) + 1 : 1;
    if (count > limit) throw new HttpsError("resource-exhausted", "Too many requests. Please wait and try again.");
    tx.set(ref, { scope, windowStart: bucket, count, updatedAt: FieldValue.serverTimestamp(), expiresAt: new Date(now + Math.max(windowMs * 2, 60 * 60 * 1000)) });
  });
}
// Live Arena Coin purchases remain TEST-MODE ONLY until Razorpay onboarding is active.
  
  function requireRazorpayTestCredentials() {
    const keyId = RAZORPAY_KEY_ID.value();
    const keySecret = RAZORPAY_KEY_SECRET.value();
    if (!keyId || !keySecret || !keyId.startsWith("rzp_test_")) {
      throw new HttpsError(
        "failed-precondition",
        "Razorpay Test Mode is not configured. Add RAZORPAY_KEY_ID (rzp_test_...) and RAZORPAY_KEY_SECRET in Firebase Secret Manager."
      );
    }
    return { keyId, keySecret };
  }
  
  async function razorpayApi(path, method, body, credentials) {
    const response = await fetch("https://api.razorpay.com/v1/" + path, {
      method,
      headers: {
        "Authorization": "Basic " + Buffer.from(credentials.keyId + ":" + credentials.keySecret).toString("base64"),
        "Content-Type": "application/json"
      },
      ...(body ? { body: JSON.stringify(body) } : {})
    });
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
      console.error("Razorpay API request failed", { path, status: response.status, code: payload.error?.code });
      throw new HttpsError("unavailable", "Razorpay test service could not process this request.");
    }
    return payload;
  }
  
  const LIVE_ARENA_COIN_PACKAGES = Object.freeze({49:49, 99:100, 479:500, 949:1000, 4599:5000});
  exports.getLiveArenaCoinOfferStatus = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to view Coin offers.");
    const offer = await db.collection("liveArenaCoinOfferStatus").doc(uid).get();
    return { starterOfferAvailable: offer.get("starterOfferUsed") !== true };
  });

  exports.createLiveArenaCoinOrder = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in before buying Coins.");
    await consumeRateLimit("live-arena-coin-order", uid, 8, 60 * 60 * 1000);
    const amountRupees = Number(request.data?.amountRupees);
    const coins = LIVE_ARENA_COIN_PACKAGES[amountRupees];
    if (!coins) throw new HttpsError("invalid-argument", "Choose a valid Coin package.");
    if (amountRupees === 49) {
      const starterOffer = await db.collection("liveArenaCoinOfferStatus").doc(uid).get();
      if (starterOffer.get("starterOfferUsed") === true) {
        throw new HttpsError("failed-precondition", "The ₹49 New Users Only Starter Offer has already been used.");
      }
    }
    const credentials = requireRazorpayTestCredentials();
    const orderRef = db.collection("liveArenaCoinOrders").doc();
    const amountPaise = amountRupees * 100;
    const providerOrder = await razorpayApi("orders", "POST", {
      amount: amountPaise, currency: "INR",
      receipt: "ppa_coin_" + orderRef.id.slice(0, 24),
      notes: { purchaseType: "live_arena_coins", uid, coinOrderId: orderRef.id, coins: String(coins) }
    }, credentials);
    await orderRef.set({
      uid, coins, amountRupees, amountPaise, currency: "INR",
      provider: "razorpay", providerMode: "test", providerOrderId: providerOrder.id,
      paymentStatus: "created", createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    return { coinOrderId: orderRef.id, keyId: credentials.keyId,
      razorpayOrderId: providerOrder.id, amount: amountPaise, currency: "INR",
      coins, amountRupees, mode: "test" };
  });

  exports.verifyLiveArenaCoinPayment = onCall({
    region: REGION, enforceAppCheck: true, maxInstances: 10,
    secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET]
  }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to verify this Coin purchase.");
    const orderId = request.data?.razorpay_order_id;
    const paymentId = request.data?.razorpay_payment_id;
    const signature = request.data?.razorpay_signature;
    if (typeof orderId !== "string" || typeof paymentId !== "string" || typeof signature !== "string") {
      throw new HttpsError("invalid-argument", "Payment verification data is incomplete.");
    }
    const credentials = requireRazorpayTestCredentials();
    const matches = await db.collection("liveArenaCoinOrders")
      .where("providerOrderId", "==", orderId).limit(1).get();
    if (matches.empty) throw new HttpsError("not-found", "Coin purchase order not found.");
    const orderDoc = matches.docs[0];
    const order = orderDoc.data();
    if (order.uid !== uid) throw new HttpsError("permission-denied", "This purchase belongs to another account.");
    if (order.paymentStatus === "captured") return { verified: true, status: "captured", coins: order.coins };
    if (!verifyPaymentSignature(orderId, paymentId, signature, credentials.keySecret)) {
      throw new HttpsError("permission-denied", "Payment signature verification failed.");
    }
    let payment = await razorpayApi("payments/" + encodeURIComponent(paymentId), "GET", null, credentials);
    if (payment.order_id !== orderId || Number(payment.amount) !== Number(order.amountPaise) || payment.currency !== "INR") {
      throw new HttpsError("failed-precondition", "Payment details do not match this Coin package.");
    }
    if (payment.status === "authorized") {
      payment = await razorpayApi("payments/" + encodeURIComponent(paymentId) + "/capture",
        "POST", { amount: Number(order.amountPaise), currency: "INR" }, credentials);
    }
    if (payment.status !== "captured") {
      await orderDoc.ref.update({ paymentStatus: payment.status || "failed",
        providerPaymentId: paymentId, updatedAt: FieldValue.serverTimestamp() });
      return { verified: false, status: payment.status || "failed", coins: 0 };
    }
    const walletRef = db.collection("liveArenaWallets").doc(uid);
    const ledgerRef = db.collection("liveArenaWalletLedger").doc("coin_purchase_" + orderDoc.id);
    const result = await db.runTransaction(async (tx) => {
      const freshOrder = await tx.get(orderDoc.ref);
      const ledger = await tx.get(ledgerRef);
      if (freshOrder.get("paymentStatus") === "captured" || ledger.exists) {
        return { alreadyCredited: true, coins: Number(freshOrder.get("coins") || order.coins) };
      }
      const wallet = await tx.get(walletRef);
      const starterOfferRef = db.collection("liveArenaCoinOfferStatus").doc(uid);
      const starterOffer = order.amountRupees === 49 ? await tx.get(starterOfferRef) : null;
      if (order.amountRupees === 49 && starterOffer?.get("starterOfferUsed") === true) {
        tx.update(orderDoc.ref, { paymentStatus: "captured_refund_required",
          providerPaymentId: payment.id, paidAt: FieldValue.serverTimestamp(),
          updatedAt: FieldValue.serverTimestamp() });
        return { alreadyCredited: false, refundRequired: true, coins: 0 };
      }
      const previous = Number(wallet.get("coinBalance") || 0);
      const next = previous + Number(order.coins);
      if (!Number.isSafeInteger(next)) throw new HttpsError("failed-precondition", "Coin wallet balance limit reached.");
      tx.set(walletRef, { uid, coinBalance: next, diamondBalance: Number(wallet.get("diamondBalance") || 0),
        updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(ledgerRef, { uid, type: "coin_purchase", currency: "coins",
        delta: Number(order.coins), balanceAfter: next, amountRupees: order.amountRupees,
        provider: "razorpay", providerPaymentId: payment.id, createdAt: FieldValue.serverTimestamp() });
      tx.update(orderDoc.ref, { paymentStatus: "captured", providerPaymentId: payment.id,
        paidAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() });
      if (order.amountRupees === 49) {
        tx.set(starterOfferRef, { uid, starterOfferUsed: true, usedAt: FieldValue.serverTimestamp(),
          coinOrderId: orderDoc.id }, { merge: true });
      }
      return { alreadyCredited: false, coins: Number(order.coins), balance: next };
    });
    return { verified: true, status: "captured", ...result };
  });
