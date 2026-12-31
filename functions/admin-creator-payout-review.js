"use strict";

const { calculateAgeFromDateOfBirth } = require("./admin-payout-workflows");

function registerCreatorPayoutAdminReview({ onCall, HttpsError, db, FieldValue, consumeRateLimit, getStorage, REGION }) {


function requireKycAdmin(request) {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["kyc", "super_admin"].includes(claims.adminRole)) {
    throw new HttpsError("permission-denied", "Only KYC or Super Admin can access identity documents and KYC cases.");
  }
  return { uid, claims, role: claims.adminRole };
}

function requirePayoutAdmin(request) {
  const uid = request.auth?.uid;
  const claims = request.auth?.token || {};
  if (!uid) throw new HttpsError("unauthenticated", "Sign in with an administrator account.");
  if (claims.admin !== true || !["finance", "super_admin"].includes(claims.adminRole)) {
    throw new HttpsError("permission-denied", "Only Finance or Super Admin can access creator withdrawals.");
  }
  return { uid, claims, role: claims.adminRole };
}

function timestampMillis(value) {
  return value && typeof value.toMillis === "function" ? value.toMillis() : null;
}

const adminListCreatorKycCases = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-list", actor.uid, 60, 60 * 60 * 1000);
  const snap = await db.collection("creatorKycCases").orderBy("submittedAt", "desc").limit(100).get();
  return {
    cases: snap.docs.map((doc) => {
      const data = doc.data();
      const age = calculateAgeFromDateOfBirth(data.dateOfBirth);
      return {
        uid: doc.id,
        legalName: data.legalName || "",
        dateOfBirth: data.dateOfBirth || "",
        age,
        documents: Array.isArray(data.documents) ? data.documents.map((item) => ({
          label: item.label || "Identity document",
          storagePath: item.storagePath || ""
        })) : [],
        status: data.status || "unknown",
        identityVerified: data.identityVerified === true,
        ageVerified: data.ageVerified === true,
        submittedAt: timestampMillis(data.submittedAt),
        reviewerUid: data.reviewerUid || null,
        reviewerEmail: data.reviewerEmail || null,
        reviewedAt: timestampMillis(data.reviewedAt),
        reviewReason: data.reviewReason || null
      };
    })
  };
});

const adminGetCreatorKycDocumentUrl = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-document-url", actor.uid, 60, 60 * 60 * 1000);
  const uid = request.data?.uid;
  const storagePath = request.data?.storagePath;
  if (typeof uid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(uid) ||
      typeof storagePath !== "string" || !storagePath.startsWith("creator-kyc/" + uid + "/")) {
    throw new HttpsError("invalid-argument", "Invalid KYC document reference.");
  }
  const caseSnap = await db.collection("creatorKycCases").doc(uid).get();
  const docs = caseSnap.exists && Array.isArray(caseSnap.get("documents")) ? caseSnap.get("documents") : [];
  if (!docs.some((item) => item?.storagePath === storagePath)) {
    throw new HttpsError("permission-denied", "This document is not attached to the selected KYC case.");
  }
  const file = getStorage().bucket().file(storagePath);
  const [exists] = await file.exists();
  if (!exists) throw new HttpsError("not-found", "KYC document file was not found.");
  const [url] = await file.getSignedUrl({ action: "read", expires: Date.now() + 5 * 60 * 1000 });
  return { url, expiresInSeconds: 300 };
});

const adminReviewCreatorKyc = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requireKycAdmin(request);
  await consumeRateLimit("admin-kyc-review", actor.uid, 40, 60 * 60 * 1000);
  const data = request.data || {};
  const uid = data.uid;
  const decision = data.decision;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  if (typeof uid !== "string" || !/^[A-Za-z0-9_-]{1,128}$/.test(uid) ||
      !["approve", "reject", "more_info"].includes(decision) || reason.length < 10 || reason.length > 500) {
    throw new HttpsError("invalid-argument", "Provide a valid KYC case, decision and reason (10–500 characters).");
  }
  const identityVerified = data.identityVerified === true;
  const caseRef = db.collection("creatorKycCases").doc(uid);
  const auditRef = db.collection("adminAuditLogs").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  let finalStatus = decision === "approve" ? "approved" : decision === "reject" ? "rejected" : "more_info";
  if (decision === "approve") {
    const evidence = await caseRef.get();
    const docs = evidence.exists && Array.isArray(evidence.get("documents")) ? evidence.get("documents") : [];
    if (!docs.length) {
      throw new HttpsError("failed-precondition", "At least one uploaded identity document is required before approval.");
    }
    const checks = await Promise.all(docs.map((item) =>
      typeof item?.storagePath === "string" ? getStorage().bucket().file(item.storagePath).exists() : Promise.resolve([false])
    ));
    if (checks.some((result) => result[0] !== true)) {
      throw new HttpsError("failed-precondition", "One or more KYC evidence files are missing. Ask the creator to resubmit them.");
    }
  }
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(caseRef);
    if (!snap.exists) throw new HttpsError("not-found", "KYC case was not found.");
    const current = snap.data();
    if (!["pending", "more_info"].includes(current.status)) {
      throw new HttpsError("failed-precondition", "This KYC case is not awaiting review.");
    }
    const age = calculateAgeFromDateOfBirth(current.dateOfBirth);
    if (decision === "approve" && (!identityVerified || age === null || age < 18)) {
      throw new HttpsError("failed-precondition", "Approval requires a verified government identity document confirming age 18 or above.");
    }
    tx.update(caseRef, {
      status: finalStatus,
      identityVerified: decision === "approve" ? true : false,
      ageVerified: decision === "approve" ? true : false,
      reviewerUid: actor.uid,
      reviewerEmail: actorEmail,
      reviewerRole: actor.role,
      reviewReason: reason,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp()
    });
    tx.create(auditRef, {
      actorUid: actor.uid, actorEmail, actorRole: actor.role,
      action: "kyc.case." + finalStatus, target: uid, reason,
      outcome: "success", createdAt: FieldValue.serverTimestamp()
    });
  });
  return { success: true, uid, status: finalStatus };
});

const adminListCreatorWithdrawals = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requirePayoutAdmin(request);
  await consumeRateLimit("admin-withdrawal-list", actor.uid, 60, 60 * 60 * 1000);
  const snap = await db.collection("creatorWithdrawalRequests").orderBy("createdAt", "desc").limit(100).get();
  return {
    requests: snap.docs.map((doc) => {
      const data = doc.data();
      return {
        id: doc.id,
        uid: data.uid || "",
        diamonds: Number.isSafeInteger(data.diamonds) ? data.diamonds : 0,
        amountPaise: Number.isSafeInteger(data.amountPaise) ? data.amountPaise : 0,
        paisePerDiamond: Number.isSafeInteger(data.paisePerDiamond) ? data.paisePerDiamond : 0,
        feePaise: Number.isSafeInteger(data.feePaise) ? data.feePaise : 0,
        payoutMethod: data.payoutMethod || "",
        payoutDetails: data.payoutDetails || {},
        status: data.status || "unknown",
        transferReference: data.transferReference || null,
        reviewReason: data.reviewReason || null,
        createdAt: timestampMillis(data.createdAt),
        reviewedAt: timestampMillis(data.reviewedAt),
        paidAt: timestampMillis(data.paidAt)
      };
    })
  };
});

const adminReviewCreatorWithdrawal = onCall({ region: REGION, maxInstances: 5 }, async (request) => {
  const actor = requirePayoutAdmin(request);
  await consumeRateLimit("admin-withdrawal-review", actor.uid, 40, 60 * 60 * 1000);
  const data = request.data || {};
  const requestId = data.requestId;
  const decision = data.decision;
  const reason = typeof data.reason === "string" ? data.reason.trim() : "";
  const transferReference = typeof data.transferReference === "string" ? data.transferReference.trim() : "";
  if (typeof requestId !== "string" || !/^[A-Za-z0-9_-]{1,150}$/.test(requestId) ||
      !["approve", "reject", "mark_paid"].includes(decision) || reason.length < 10 || reason.length > 500 ||
      (decision === "mark_paid" && (transferReference.length < 4 || transferReference.length > 100))) {
    throw new HttpsError("invalid-argument", "Provide a valid withdrawal action and reason. Marking paid also requires a transfer reference.");
  }
  const requestRef = db.collection("creatorWithdrawalRequests").doc(requestId);
  const auditRef = db.collection("adminAuditLogs").doc();
  const actorEmail = typeof actor.claims.email === "string" ? actor.claims.email.slice(0, 254) : null;
  let nextStatus = decision === "approve" ? "approved" : decision === "reject" ? "rejected" : "paid";
  let refundedBalance = null;
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(requestRef);
    if (!snap.exists) throw new HttpsError("not-found", "Withdrawal request was not found.");
    const item = snap.data();
    if (decision === "approve" || decision === "reject") {
      if (item.status !== "pending") throw new HttpsError("failed-precondition", "Only pending withdrawals can be approved or rejected.");
    } else if (item.status !== "approved") {
      throw new HttpsError("failed-precondition", "Only an approved withdrawal can be marked paid.");
    }

    if (decision === "approve") {
      const kycSnap = await tx.get(db.collection("creatorKycCases").doc(item.uid));
      if (!kycSnap.exists || kycSnap.get("status") !== "approved" ||
          kycSnap.get("identityVerified") !== true || kycSnap.get("ageVerified") !== true) {
        throw new HttpsError("failed-precondition", "The creator's approved 18+ KYC must remain valid before payout approval.");
      }
      tx.update(requestRef, {
        status: "approved", reviewerUid: actor.uid, reviewerEmail: actorEmail,
        reviewerRole: actor.role, reviewReason: reason,
        reviewedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp()
      });
    } else if (decision === "reject") {
      const walletRef = db.collection("liveArenaWallets").doc(item.uid);
      const walletSnap = await tx.get(walletRef);
      const diamonds = item.diamonds;
      if (!Number.isSafeInteger(diamonds) || diamonds <= 0) throw new HttpsError("failed-precondition", "Withdrawal Diamond quantity is invalid.");
      const current = walletSnap.exists ? walletSnap.get("diamondBalance") : 0;
      if (!Number.isSafeInteger(current) || current < 0 || !Number.isSafeInteger(current + diamonds)) {
        throw new HttpsError("failed-precondition", "Wallet balance cannot safely accept the withdrawal refund.");
      }
      refundedBalance = current + diamonds;
      const ledgerRef = db.collection("liveArenaWalletLedger").doc();
      tx.set(walletRef, { uid: item.uid, diamondBalance: refundedBalance, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.create(ledgerRef, {
        uid: item.uid, currency: "diamond", delta: diamonds, balanceAfter: refundedBalance,
        type: "withdrawal_refund", referenceId: requestId, withdrawalRequestId: requestId,
        reason, createdAt: FieldValue.serverTimestamp()
      });
      tx.update(requestRef, {
        status: "rejected", reviewerUid: actor.uid, reviewerEmail: actorEmail,
        reviewerRole: actor.role, reviewReason: reason, refundedDiamonds: diamonds,
        refundBalanceAfter: refundedBalance, reviewedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    } else {
      tx.update(requestRef, {
        status: "paid", transferReference, paidByUid: actor.uid, paidByEmail: actorEmail,
        paidByRole: actor.role, reviewReason: reason, paidAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp()
      });
    }
    tx.create(auditRef, {
      actorUid: actor.uid, actorEmail, actorRole: actor.role,
      action: "withdrawal." + nextStatus, target: item.uid, reason,
      outcome: "success", withdrawalRequestId: requestId,
      amountPaise: item.amountPaise || null, diamonds: item.diamonds || null,
      createdAt: FieldValue.serverTimestamp()
    });
  });
  return { success: true, requestId, status: nextStatus, refundedBalance };
});

  return {
    adminListCreatorKycCases,
    adminGetCreatorKycDocumentUrl,
    adminReviewCreatorKyc,
    adminListCreatorWithdrawals,
    adminReviewCreatorWithdrawal
  };
}

module.exports = { registerCreatorPayoutAdminReview };
