# PPA CONNECT Live Arena — Firebase/Firestore backend

This module is designed for the existing Firebase Functions (Node.js 22) project.
It deliberately does not use PostgreSQL or a second user identity table.

## Callable functions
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
