"use strict";

const {
  calculateWithdrawalQuote,
  calculateAgeFromDateOfBirth,
  validateKycSubmission,
  validatePayoutDestination
} = require("./admin-payout-workflows");

function registerCreatorPayoutSubmissions({ onCall, HttpsError, db, FieldValue, consumeRateLimit, getStorage }) {
  const submitCreatorKyc = onCall({ region: "asia-south1", maxInstances: 10 }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in before submitting creator KYC.");
    await consumeRateLimit("creator-kyc-submit", uid, 5, 24 * 60 * 60 * 1000);

    let submission;
    try {
      submission = validateKycSubmission({
        uid,
        legalName: request.data?.legalName,
        dateOfBirth: request.data?.dateOfBirth,
        documents: request.data?.documents
      });
    } catch (error) {
      throw new HttpsError("invalid-argument", error.message || "KYC details are invalid.");
    }

    const bucket = getStorage().bucket();
    const metadata = await Promise.all(submission.documents.map(async (document) => {
      const file = bucket.file(document.storagePath);
      const [exists] = await file.exists();
      if (!exists) return null;
      const [details] = await file.getMetadata();
      const allowedTypes = ["application/pdf", "image/jpeg", "image/png", "image/webp"];
      const size = Number(details.size);
      if (!allowedTypes.includes(details.contentType) || !Number.isSafeInteger(size) || size <= 0 || size >= 10 * 1024 * 1024) {
        return null;
      }
      return document;
    }));
    if (metadata.some((item) => item === null)) {
      throw new HttpsError("failed-precondition", "One or more uploaded KYC files are missing or invalid. Upload a PDF/JPG/PNG/WebP file under 10 MB.");
    }

    const caseRef = db.collection("creatorKycCases").doc(uid);
    await db.runTransaction(async (tx) => {
      const current = await tx.get(caseRef);
      if (current.exists && !["rejected", "more_info"].includes(current.get("status"))) {
        throw new HttpsError("failed-precondition", "Your KYC is already submitted or approved. Wait for review or a request for more information.");
      }
      tx.set(caseRef, {
        uid,
        legalName: submission.legalName,
        dateOfBirth: submission.dateOfBirth,
        documents: submission.documents,
        status: "pending",
        identityVerified: false,
        ageVerified: false,
        submittedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
        reviewerUid: FieldValue.delete(),
        reviewerEmail: FieldValue.delete(),
        reviewerRole: FieldValue.delete(),
        reviewedAt: FieldValue.delete(),
        reviewReason: FieldValue.delete()
      });
    });
    return { success: true, status: "pending" };
  });

  const createCreatorWithdrawalRequest = onCall({ region: "asia-south1", maxInstances: 10 }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in before requesting a withdrawal.");
    await consumeRateLimit("creator-withdrawal-submit", uid, 5, 24 * 60 * 60 * 1000);

    const diamonds = request.data?.diamonds;
    let quote, destination;
    try {
      quote = calculateWithdrawalQuote(diamonds);
      destination = validatePayoutDestination({
        payoutMethod: request.data?.payoutMethod,
        upiId: request.data?.upiId,
        bankAccount: request.data?.bankAccount
      });
    } catch (error) {
      throw new HttpsError("invalid-argument", error.message || "Withdrawal details are invalid.");
    }

    const walletRef = db.collection("liveArenaWallets").doc(uid);
    const kycRef = db.collection("creatorKycCases").doc(uid);
    const requestRef = db.collection("creatorWithdrawalRequests").doc();
    const ledgerRef = db.collection("liveArenaWalletLedger").doc();

    await db.runTransaction(async (tx) => {
      const [kyc, wallet] = await Promise.all([tx.get(kycRef), tx.get(walletRef)]);
      if (!kyc.exists || kyc.get("status") !== "approved" ||
          kyc.get("identityVerified") !== true || kyc.get("ageVerified") !== true ||
          calculateAgeFromDateOfBirth(kyc.get("dateOfBirth")) < 18) {
        throw new HttpsError("failed-precondition", "Complete approved 18+ creator KYC before requesting a withdrawal.");
      }
      const balance = wallet.exists ? wallet.get("diamondBalance") : 0;
      if (!Number.isSafeInteger(balance) || balance < 0) {
        throw new HttpsError("failed-precondition", "Your Diamond wallet balance is invalid. Contact support.");
      }
      if (balance < diamonds) {
        throw new HttpsError("failed-precondition", "Insufficient Diamonds for this withdrawal.");
      }
      const nextBalance = balance - diamonds;
      tx.update(walletRef, { diamondBalance: nextBalance, updatedAt: FieldValue.serverTimestamp() });
      tx.create(requestRef, {
        uid,
        diamonds: quote.diamonds,
        amountPaise: quote.amountPaise,
        paisePerDiamond: quote.paisePerDiamond,
        feePaise: quote.feePaise,
        payoutMethod: destination.payoutMethod,
        payoutDetails: destination.payoutDetails,
        status: "pending",
        walletBalanceAfterHold: nextBalance,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
      tx.create(ledgerRef, {
        uid,
        currency: "diamond",
        delta: -diamonds,
        balanceAfter: nextBalance,
        type: "withdrawal_hold",
        referenceId: requestRef.id,
        withdrawalRequestId: requestRef.id,
        reason: "Creator withdrawal request",
        createdAt: FieldValue.serverTimestamp()
      });
    });

    return {
      success: true,
      requestId: requestRef.id,
      status: "pending",
      diamonds: quote.diamonds,
      amountPaise: quote.amountPaise,
      paisePerDiamond: quote.paisePerDiamond,
      feePaise: quote.feePaise
    };
  });


  const getOwnCreatorPayoutStatus = onCall({ region: "asia-south1", maxInstances: 10 }, async (request) => {
    const uid = request.auth?.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in to view your creator payout status.");
    await consumeRateLimit("creator-payout-status", uid, 60, 60 * 60 * 1000);
    const [kycSnap, withdrawalSnap] = await Promise.all([
      db.collection("creatorKycCases").doc(uid).get(),
      db.collection("creatorWithdrawalRequests").where("uid", "==", uid).limit(50).get()
    ]);
    const kyc = kycSnap.exists ? kycSnap.data() : null;
    return {
      kyc: kyc ? {
        status: kyc.status || "unknown",
        legalName: kyc.legalName || "",
        dateOfBirth: kyc.dateOfBirth || "",
        reviewReason: kyc.reviewReason || null,
        submittedAt: kyc.submittedAt?.toMillis?.() || null,
        reviewedAt: kyc.reviewedAt?.toMillis?.() || null
      } : null,
      withdrawals: withdrawalSnap.docs.map((doc) => {
        const item = doc.data();
        return {
          id: doc.id,
          diamonds: Number.isSafeInteger(item.diamonds) ? item.diamonds : 0,
          amountPaise: Number.isSafeInteger(item.amountPaise) ? item.amountPaise : 0,
          status: item.status || "unknown",
          payoutMethod: item.payoutMethod || "",
          reviewReason: item.reviewReason || null,
          createdAt: item.createdAt?.toMillis?.() || null,
          paidAt: item.paidAt?.toMillis?.() || null
        };
      }).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)).slice(0, 20)
    };
  });

  return { submitCreatorKyc, createCreatorWithdrawalRequest, getOwnCreatorPayoutStatus };
}

module.exports = { registerCreatorPayoutSubmissions };
