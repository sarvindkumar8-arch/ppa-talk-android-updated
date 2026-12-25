# PPA CONNECT Admin Dashboard

Separate responsive web control center for the complete PPA CONNECT platform. It is developed on the `admin-dashboard` branch so Android Phase 1 work remains isolated.

## Modules
Overview, Users, Feed & Posts, Friends & Groups, Stories & Reels, Live Arena, Battles & Debates, Coins & Wallet, Gifts & Diamonds, Withdrawals, KYC Review, Payments, Ads & Campaigns, Notifications, Reports & Safety, Analytics, System Health, Admin Management and Settings.

## Admin roles
- **Super Admin:** all modules; create/manage admins, assign permissions, suspend/reactivate admins and review audit history.
- **Finance:** coins, payments, refunds, commissions, earnings and withdrawal payouts; no KYC document access.
- **KYC:** legal identity, age, bank and UPI document review; no coin or payout adjustment access.
- **Moderation:** reports, complaints, content actions, suspensions and bans.

## Current integration status
- Firebase Web SDK email/password sign-in gate is implemented.
- A signed-in user is admitted only when the refreshed Firebase ID token contains `admin: true` and `adminRole` is one of `super_admin`, `finance`, `kyc` or `moderation`.
- Sidebar navigation is filtered by role. This is only a UI convenience; it is not a security boundary.
- The overview calls the server-authorized adminGetDashboardSummary callable. Community counts are role-scoped; KYC and withdrawal counts remain unavailable until those workflows are provisioned.
- adminUpdateAdminAccess lets a Super Admin assign/change roles and suspend/reactivate existing Firebase Auth accounts. Every successful action writes an audit record. It blocks self-changes and Super Admin suspension.
- New administrator account invitations are not implemented because a verified email-delivery workflow is not configured. Production hosting is not configured.

## Firebase Web setup
1. In Firebase Console → Project settings → Your apps, create/select the Web App for project `ppa-talk`.
2. Copy its Web configuration into `admin-dashboard/.env`, using `.env.example` as the template.
3. Enable Email/Password under Firebase Authentication → Sign-in method.
4. Add the eventual dashboard hostname to Authentication → Settings → Authorized domains.
5. Have a trusted server/Admin SDK operator provision the first Super Admin with custom claims `{ admin: true, adminRole: "super_admin" }`. Never let a browser client assign its own admin claims.

Do not commit `.env`. Never put service-account credentials in Vite variables or browser code. Mandatory admin-login 2FA is intentionally not included.

## Security requirements before live data
Every callable API must independently verify the authenticated UID and custom claims/permissions on the server. KYC and financial records must be role-scoped. Append-only audit records must include actor, action, target, reason, timestamp and outcome. Coin/gift balance corrections or reversals must require a different requester and approver; the requester cannot approve their own request.

## Local development
```sh
cd admin-dashboard
cp .env.example .env
npm install
npm run dev
```

Build check: `npm run build`.

Production deployment must wait until the server-side authorization, audit, dual-approval and emulator/security tests are complete.


## Two-person Coin / Diamond balance corrections
- Finance and Super Admin can submit a signed Coin or Diamond adjustment request with a target UID and a reason. Submission does not change any balance.
- A different Finance or Super Admin must approve or reject the request with a separate review reason. The requester is blocked from reviewing their own request on the server.
- Approval applies the signed delta to `liveArenaWallets/{uid}` and creates a `liveArenaWalletLedger` entry in the same Firestore transaction. Negative balances and unsafe integer values are rejected.
- Rejected requests never change a wallet. Requests, decisions and audit records are stored server-side; the browser does not write wallet documents or ledger entries.
- The Coins & Wallet module displays the latest 100 requests and provides the request/review interface.
