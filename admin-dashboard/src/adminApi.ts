import { getFunctions, httpsCallable } from "firebase/functions";
import { sendPasswordResetEmail } from "firebase/auth";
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


export type CreatorKycCase = {
  uid: string;
  legalName: string;
  dateOfBirth: string;
  age: number | null;
  documents: { label: string; storagePath: string }[];
  status: string;
  identityVerified: boolean;
  ageVerified: boolean;
  submittedAt: number | null;
  reviewerUid: string | null;
  reviewerEmail: string | null;
  reviewedAt: number | null;
  reviewReason: string | null;
};

export async function loadCreatorKycCases(): Promise<CreatorKycCase[]> {
  const response = await adminCallable<void, { cases: CreatorKycCase[] }>("adminListCreatorKycCases")();
  return response.data.cases;
}

export async function getCreatorKycDocumentUrl(input: { uid: string; storagePath: string }): Promise<string> {
  const response = await adminCallable<typeof input, { url: string }>("adminGetCreatorKycDocumentUrl")(input);
  return response.data.url;
}

export async function reviewCreatorKyc(input: {
  uid: string;
  decision: "approve" | "reject" | "more_info";
  identityVerified: boolean;
  reason: string;
}): Promise<{ success: boolean; uid: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; uid: string; status: string }>("adminReviewCreatorKyc")(input);
  return response.data;
}

export type CreatorWithdrawal = {
  id: string;
  uid: string;
  diamonds: number;
  amountPaise: number;
  paisePerDiamond: number;
  feePaise: number;
  payoutMethod: "upi" | "bank" | string;
  payoutDetails: {
    upiId?: string;
    accountHolderName?: string;
    bankName?: string;
    accountNumber?: string;
    ifsc?: string;
  };
  status: string;
  transferReference: string | null;
  reviewReason: string | null;
  createdAt: number | null;
  reviewedAt: number | null;
  paidAt: number | null;
};

export async function loadCreatorWithdrawals(): Promise<CreatorWithdrawal[]> {
  const response = await adminCallable<void, { requests: CreatorWithdrawal[] }>("adminListCreatorWithdrawals")();
  return response.data.requests;
}

export async function reviewCreatorWithdrawal(input: {
  requestId: string;
  decision: "approve" | "reject" | "mark_paid";
  reason: string;
  transferReference?: string;
}): Promise<{ success: boolean; requestId: string; status: string; refundedBalance: number | null }> {
  const response = await adminCallable<typeof input, { success: boolean; requestId: string; status: string; refundedBalance: number | null }>("adminReviewCreatorWithdrawal")(input);
  return response.data;
}


export type AdminInvitationResult = {
  success: boolean;
  uid: string;
  email: string;
  role: "super_admin" | "finance" | "kyc" | "moderation";
};

export async function createAdminInvitation(input: {
  email: string;
  role: AdminInvitationResult["role"];
  reason: string;
}): Promise<AdminInvitationResult> {
  const response = await adminCallable<typeof input, AdminInvitationResult>("adminCreateAdminInvitation")(input);
  return response.data;
}

export async function activateInvitedAdminAccess(): Promise<{ success: boolean; role: AdminInvitationResult["role"] }> {
  const response = await adminCallable<void, { success: boolean; role: AdminInvitationResult["role"] }>("adminActivateInvitedAccess")();
  return response.data;
}


export async function sendAdminInvitationSetupEmail(email: string): Promise<void> {
  if (!auth) throw new Error("Firebase is not configured.");
  await sendPasswordResetEmail(auth, email.trim());
}

export type PlatformUser = {
  uid: string;
  displayName: string;
  username: string;
  photoUrl: string | null;
  profileVisibility: "public" | "private";
  status: "active" | "suspended" | "disabled" | "auth_missing" | string;
  createdAt: number | null;
  email?: string | null;
  phoneNumber?: string | null;
};

export async function loadPlatformUsers(): Promise<PlatformUser[]> {
  const response = await adminCallable<void, { users: PlatformUser[] }>("adminListPlatformUsers")();
  return response.data.users;
}

export async function setPlatformUserStatus(input: {
  targetUid: string;
  operation: "suspend" | "reactivate";
  reason: string;
}): Promise<{ success: boolean; targetUid: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; targetUid: string; status: string }>(
    "adminSetPlatformUserStatus"
  )(input);
  return response.data;
}

export type FeedModerationPost = {
  id: string;
  uid: string;
  authorName: string;
  username: string;
  text: string;
  postType: string;
  mediaType: string;
  audience: string;
  moderationHidden: boolean;
  moderationReason: string;
  createdAt: number | null;
  likes: number;
  comments: number;
};

export async function loadFeedModerationPosts(): Promise<FeedModerationPost[]> {
  const response = await adminCallable<void, { posts: FeedModerationPost[] }>("adminListFeedPosts")();
  return response.data.posts;
}

export async function moderateFeedPost(input: {
  postId: string;
  operation: "hide" | "restore";
  reason: string;
}): Promise<{ success: boolean; postId: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; postId: string; status: string }>(
    "adminModerateFeedPost"
  )(input);
  return response.data;
}

export type ModerationStory = {
  id: string; uid: string; authorName: string; username: string; mediaType: string;
  createdAt: number | null; expiresAt: number | null; hidden: boolean; expired: boolean; reason: string;
};
export async function loadModerationStories(): Promise<ModerationStory[]> {
  const response = await adminCallable<void, { stories: ModerationStory[] }>("adminListStories")();
  return response.data.stories;
}
export async function moderateStory(input: {
  storyId: string; operation: "hide" | "restore"; reason: string;
}): Promise<{ success: boolean; storyId: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; storyId: string; status: string }>("adminModerateStory")(input);
  return response.data;
}


export type FriendRequestRecord = {
  id: string; fromUid: string; toUid: string; status: string;
};
export type GroupDirectoryRecord = {
  id: string; name: string; description: string; ownerUid: string;
  memberCount: number; adminCount: number; visibility: string; createdAt: number | null;
};
export type GroupInvitationRecord = {
  id: string; groupId: string; groupName: string; inviterUid: string;
  invitedUid: string; status: string; createdAt: number | null;
};
export type FriendEdgeRecord = {
  ownerUid: string; friendUid: string; ownerName: string; friendName: string;
  ownerUsername: string; friendUsername: string;
};
export type FriendsGroupsData = {
  requests: FriendRequestRecord[]; groups: GroupDirectoryRecord[];
  invitations: GroupInvitationRecord[]; friendEdges: FriendEdgeRecord[];
};
export async function loadFriendsAndGroups(): Promise<FriendsGroupsData> {
  const response = await adminCallable<void, FriendsGroupsData>("adminListFriendsAndGroups")();
  return response.data;
}


export type AdminLiveArenaRoom = {
  roomId: string; hostUid: string; hostName: string; liveId: string; title: string;
  visibility: string; entryCoins: number; viewerCount: number; acceptedGuests: number;
  moderatedMembers: number; battleId: string; isBattleRoom: boolean; battleMode: string;
  liveStartedAt: number | null; createdAt: number | null;
};
export type AdminLiveArenaReport = {
  id: string; roomId: string; reporterUid: string; targetUid: string;
  reason: string; details: string; messageText: string; status: string;
  createdAt: number | null; reviewNote: string;
};
export type AdminLiveArenaData = { rooms: AdminLiveArenaRoom[]; reports: AdminLiveArenaReport[] };
export async function loadLiveArenaOperations(): Promise<AdminLiveArenaData> {
  const response = await adminCallable<void, AdminLiveArenaData>("adminListLiveArenaOperations")();
  return response.data;
}
export async function reviewLiveArenaReport(input: {
  reportId: string; status: "resolved" | "dismissed"; reviewNote: string;
}): Promise<{ success: boolean; reportId: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; reportId: string; status: string }>(
    "adminReviewLiveArenaReport"
  )(input);
  return response.data;
}


export type AdminSafetyReport = {
  id: string; type: "user" | "post"; reporterUid: string; targetUid: string;
  postId?: string; reason: string; details: string; status: string;
  createdAt: number | null; reviewNote: string;
};
export type AdminSafetyReportsData = { reports: AdminSafetyReport[] };
export async function loadSafetyReports(): Promise<AdminSafetyReportsData> {
  const response = await adminCallable<void, AdminSafetyReportsData>("adminListSafetyReports")();
  return response.data;
}
export async function reviewSafetyReport(input: {
  type: "user" | "post"; reportId: string;
  status: "resolved" | "dismissed"; reviewNote: string;
}): Promise<{ success: boolean; reportId: string; type: string; status: string }> {
  const response = await adminCallable<typeof input, { success: boolean; reportId: string; type: string; status: string }>(
    "adminReviewSafetyReport"
  )(input);
  return response.data;
}

export type AdminBattleRecord = {
  id: string; mode: "battle" | "debate"; topic: string; status: string;
  hostAUid: string; hostBUid: string; hostAName: string; hostBName: string;
  hostALiveId: string; hostBLiveId: string; scoreA: number; scoreB: number;
  currentTurnUid: string; turnNumber: number; createdAt: number | null;
  startedAt: number | null; endedAt: number | null; expiresAt: number | null;
  winnerUid: string; roomId: string; roomStatus: string;
};
export async function loadLiveArenaBattles(): Promise<AdminBattleRecord[]> {
  const response = await adminCallable<void, { battles: AdminBattleRecord[] }>("adminListLiveArenaBattles")();
  return response.data.battles;
}

export type AdminGiftCatalogItem = { id: string; name: string; coinPrice: number; active: boolean };
export type AdminGiftTransaction = {
  id: string; giftName: string; giftId: string; quantity: number; coins: number; diamonds: number;
  senderUid: string; receiverUid: string; roomId: string; battleId: string; createdAt: number | null;
};
export type AdminDiamondWallet = { uid: string; name: string; coins: number; diamonds: number };
export type GiftsAndDiamondsData = {
  gifts: AdminGiftCatalogItem[]; transactions: AdminGiftTransaction[];
  wallets: AdminDiamondWallet[]; walletCount: number; transactionCountReturned: number;
  transactionsMayBePartial: boolean; walletsMayBePartial: boolean;
};
export async function loadGiftsAndDiamonds(): Promise<GiftsAndDiamondsData> {
  const response = await adminCallable<void, GiftsAndDiamondsData>("adminListGiftsAndDiamonds")();
  return response.data;
}


export type AdminCoinPayment = {
  id: string; uid: string; coins: number; amountRupees: number; currency: string;
  provider: string; providerMode: string; paymentStatus: string;
  providerOrderId: string; providerPaymentId: string; createdAt: number | null; paidAt: number | null;
};
export type AdminMarketplacePayment = {
  id: string; buyerId: string; sellerId: string; listingId: string; listingTitle: string;
  totalAmountPaise: number; currency: string; fulfillmentMethod: string; provider: string;
  providerMode: string; paymentStatus: string; orderStatus: string;
  providerOrderId: string; providerPaymentId: string; createdAt: number | null; paidAt: number | null;
};
export type AdminPaymentsData = {
  coinOrders: AdminCoinPayment[]; marketplaceOrders: AdminMarketplacePayment[];
  coinOrderCount: number; marketplaceOrderCount: number;
  coinOrdersMayBePartial: boolean; marketplaceOrdersMayBePartial: boolean;
};
export async function loadAdminPayments(): Promise<AdminPaymentsData> {
  const response = await adminCallable<void, AdminPaymentsData>("adminListPayments")();
  return response.data;
}


export type AdminAnnouncement = {
  id: string; title: string; body: string; audience: string; status: string;
  registeredTokensFound: number; successCount: number; failureCount: number;
  recipientLimitReached: boolean; createdAt: number | null; deliveryCompletedAt: number | null;
};
export async function loadAdminAnnouncements(): Promise<AdminAnnouncement[]> {
  const response = await adminCallable<void, { announcements: AdminAnnouncement[] }>("adminListAnnouncements")();
  return response.data.announcements;
}
export async function sendAdminAnnouncement(input: { title: string; body: string; requestId: string }): Promise<{
  announcementId: string; status: string; registeredTokensFound: number;
  successCount: number; failureCount: number; recipientLimitReached: boolean;
}> {
  const response = await adminCallable<typeof input, {
    announcementId: string; status: string; registeredTokensFound: number;
    successCount: number; failureCount: number; recipientLimitReached: boolean;
  }>("adminSendAnnouncement")(input);
  return response.data;
}


export type AdminAdCampaign = {
  id: string; name: string; advertiser: string; placement: string; destinationUrl: string;
  budgetRupees: number; startDate: string; endDate: string; status: string;
  createdAt: number | null; updatedAt: number | null; createdByUid: string;
};
export async function loadAdminAdCampaigns(): Promise<AdminAdCampaign[]> {
  const response = await adminCallable<void, { campaigns: AdminAdCampaign[] }>("adminListAdCampaigns")();
  return response.data.campaigns;
}
export async function createAdminAdCampaign(input: {
  name: string; advertiser: string; placement: "feed" | "reels" | "live";
  destinationUrl: string; budgetRupees: number; startDate: string; endDate: string;
}): Promise<{ campaignId: string; status: string }> {
  const response = await adminCallable<typeof input, { campaignId: string; status: string }>("adminCreateAdCampaign")(input);
  return response.data;
}
export async function setAdminAdCampaignStatus(input: {
  campaignId: string; status: "approved" | "paused"; reason: string;
}): Promise<{ campaignId: string; status: string }> {
  const response = await adminCallable<typeof input, { campaignId: string; status: string }>("adminSetAdCampaignStatus")(input);
  return response.data;
}


export type AdminPlatformAnalytics = {
  role: "super_admin" | "finance" | "kyc" | "moderation";
  generatedAt: number;
  totalUsers: number | null; totalPosts: number | null; totalStories: number | null;
  liveRooms: number | null; openReports: number | null;
  giftTransactions: number | null; coinOrders: number | null; marketplaceOrders: number | null;
  withdrawalRequests: number | null; pendingKyc: number | null;
  dailyGrowth?: { date: string; users: number; posts: number; stories: number }[];
};
export async function loadPlatformAnalytics(): Promise<AdminPlatformAnalytics> {
  const response = await adminCallable<void, AdminPlatformAnalytics>("adminGetPlatformAnalytics")();
  return response.data;
}

export type AdminSystemHealth = {
  generatedAt: number;
  checks: { name: string; status: "ok" | "error" | "unknown"; latencyMs: number; detail: string; lastRunAt?: number | null; deletedCount?: number | null; sentCount?: number; partialCount?: number; failedCount?: number; deviceSuccessCount?: number; deviceFailureCount?: number }[];
};
export async function loadAdminSystemHealth(): Promise<AdminSystemHealth> {
  const response = await adminCallable<void, AdminSystemHealth>("adminGetSystemHealth")();
  return response.data;
}
