import { getFunctions, httpsCallable } from "firebase/functions";
import { auth } from "./firebase";

export type AdminSummary = {
  role: "super_admin" | "finance" | "kyc" | "moderation";
  totalUsers: number | null;
  liveRooms: number | null;
  openReports: number | null;
  pendingKyc: number | null;
  pendingWithdrawals: number | null;
  generatedAt: number;
};

export async function loadAdminSummary(): Promise<AdminSummary> {
  if (!auth) throw new Error("Firebase is not configured.");
  const callable = httpsCallable<void, AdminSummary>(
    getFunctions(auth.app, "asia-south1"),
    "adminGetDashboardSummary"
  );
  const response = await callable();
  return response.data;
}


export type AdminAuditEntry = {
  id: string;
  actorUid: string;
  actorEmail: string | null;
  actorRole: string;
  action: string;
  target: string;
  targetEmail: string | null;
  targetRole: string | null;
  reason: string;
  outcome: string;
  createdAt: number | null;
};

export async function loadAdminAuditLogs(): Promise<AdminAuditEntry[]> {
  if (!auth) throw new Error("Firebase is not configured.");
  const callable = httpsCallable<void, { entries: AdminAuditEntry[] }>(
    getFunctions(auth.app, "asia-south1"),
    "adminListAuditLogs"
  );
  const response = await callable();
  return response.data.entries;
}


export type AdminDirectoryEntry = {
  uid: string;
  email: string | null;
  role: string | null;
  status: string;
  updatedAt: number | null;
};

export async function loadAdministrators(): Promise<AdminDirectoryEntry[]> {
  if (!auth) throw new Error("Firebase is not configured.");
  const callable = httpsCallable<void, { administrators: AdminDirectoryEntry[] }>(
    getFunctions(auth.app, "asia-south1"),
    "adminListAdministrators"
  );
  const response = await callable();
  return response.data.administrators;
}


export type FinancialAdjustmentRequest = {
  id: string;
  targetUid: string;
  targetEmail: string | null;
  currency: "coin" | "diamond";
  delta: number;
  reason: string;
  status: "pending" | "approved" | "rejected" | string;
  requestedByUid: string;
  requestedByEmail: string | null;
  requestedByRole: string;
  reviewerUid: string | null;
  reviewerEmail: string | null;
  reviewReason: string | null;
  balanceBefore: number | null;
  balanceAfter: number | null;
  createdAt: number | null;
  reviewedAt: number | null;
};

function adminCallable<TInput, TOutput>(name: string) {
  if (!auth) throw new Error("Firebase is not configured.");
  return httpsCallable<TInput, TOutput>(getFunctions(auth.app, "asia-south1"), name);
}

export async function createFinancialAdjustmentRequest(input: {
  targetUid: string;
  currency: "coin" | "diamond";
  delta: number;
  reason: string;
}): Promise<{ success: boolean; requestId: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; requestId: string; status: string }>(
    "adminCreateFinancialAdjustmentRequest"
  )(input);
  return response.data;
}

export async function loadFinancialAdjustmentRequests(): Promise<FinancialAdjustmentRequest[]> {
  const response = await adminCallable<void, { requests: FinancialAdjustmentRequest[] }>(
    "adminListFinancialAdjustmentRequests"
  )();
  return response.data.requests;
}

export async function reviewFinancialAdjustmentRequest(input: {
  requestId: string;
  decision: "approve" | "reject";
  reviewReason: string;
}): Promise<{ success: boolean; requestId: string; status: string; balanceAfter: number | null }> {
  const response = await adminCallable<typeof input, { success: boolean; requestId: string; status: string; balanceAfter: number | null }>(
    "adminReviewFinancialAdjustmentRequest"
  )(input);
  return response.data;
}
