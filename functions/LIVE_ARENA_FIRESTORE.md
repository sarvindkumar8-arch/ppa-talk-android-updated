# PPA CONNECT Live Arena — Firebase/Firestore backend

This module is designed for the existing Firebase Functions (Node.js 22) project.
It deliberately does not use PostgreSQL or a second user identity table.

## Eligibility and earnings rules
- Live Arena registration accepts the age entered by the user in their profile (valid numeric profile age only); no 18+ check or identity verification is performed at onboarding. Age 18+ is verified only when a creator submits withdrawal KYC documents. The legal name on KYC documents may differ from the Live Arena display name; identity verification and payout ownership checks use the legal documents, without requiring a display-name match.
- All eligible Live Arena earnings use a 70% creator / 30% PPA CONNECT split. No additional withdrawal percentage is deducted; payout remains subject to KYC, minimum withdrawal and admin approval.

## Callable functions
- `registerLiveArenaUser`, `getLiveArenaUserProfile`: one-time Live Arena profile (name, age, gender, profilePhotoUrl) linked to the existing Firebase UID. No second login/account.
- `startLiveArenaRoom`, `listLiveArenaRooms`, `joinLiveArenaRoom`, `endLiveArenaRoom`: public/free and private/paid room lifecycle. The room list returns active public and private rooms; private rooms are marked locked in the client.
- \`getLiveArenaWallet\`: signed-in user's balances; reports that top-ups/payouts are disabled.
- \`getLiveArenaGiftCatalog\`: reads active \`liveArenaGifts/{giftId}\` documents.
- \`createLiveArenaBattle\`, \`startLiveArenaBattle\`, \`endLiveArenaBattle\`: host-authorized battle lifecycle.
- \`sendLiveArenaGift\`: atomic coin debit, diamond credit, ledger entries, battle score and idempotency.
- \`requestCreatorRedeem\`: intentionally disabled until KYC/compliance/payout onboarding.

## Firestore documents
- \`liveArenaWallets/{uid}\`: \`coinBalance\`, \`diamondBalance\` (safe integer values).
- \`liveArenaGifts/{giftId}\`: admin-managed \`name\`, \`coinPrice\`, \`active\`, optional \`iconUrl\`.
- \`liveArenaBattles/{battleId}\`: host UIDs, topic, status, scores and winner.
- \`liveArenaGiftTransactions/{id}\`, \`liveArenaGiftRequests/{sha256(uid:idempotencyKey)}\`.
- \`liveArenaWalletLedger/{id}\`: append-only balance movement record.

## Required security posture
Keep all Live Arena wallet, gift, battle, ledger and idempotency collections inaccessible to client writes.
Only Admin SDK callable functions may mutate these records. Do not seed user coin balances from the client.
No coin purchase endpoint is enabled. After Razorpay account onboarding, implement a separate test-mode purchase order + signature + raw-body webhook flow before enabling top-ups. Live payments and creator payouts remain disabled.

## Gift catalog example (create using trusted Admin tooling)
\`\`\`json
{ "name": "Rose", "coinPrice": 10, "active": true, "iconUrl": "" }
\`\`\`

## Private Live paid-entry economics
Private rooms require an entry fee from 1 to 100,000 coins. Public rooms must be free. Joining a private room debits the viewer's coins atomically; 70% (floored to whole units) is credited to the host as creator earnings and the remaining 30% is recorded as platform revenue. No additional withdrawal fee applies. The per-user/per-room access document prevents repeat charges when a viewer rejoins. Room listing includes private room cards but never exposes a join credential. All payment and access writes are Admin-SDK-only.

The room callable currently controls discovery, authorization and wallet settlement. It does not yet mint LiveKit access tokens or connect the Android LiveKit player/publisher; media-room integration is a separate remaining task.
