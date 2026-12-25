# PPA CONNECT Admin Dashboard

Separate responsive web control center for the complete PPA CONNECT platform. This project lives in its own `admin-dashboard/` folder and is developed on the `admin-dashboard` branch so Android Phase 1 work remains isolated.

## Modules
- Overview and platform analytics
- Users and account management
- Feed, posts, comments and reactions
- Friends and groups
- Stories and Reels
- Live Arena, viewers, guests, polls and moderation
- Battles and debates
- Coins, wallet and ledger
- Gifts, Diamonds and creator earnings
- Withdrawals and KYC
- Payments and refunds
- Notifications and announcements
- Ads and campaigns
- Reports, safety and appeals
- System health, audit logs and admin management

## Admin roles
- **Super Admin:** all modules, platform settings, create/manage admin accounts, assign permissions, suspend/reactivate admins, and review audit history.
- **Finance:** coins, payments, refunds, commissions, earnings and withdrawals.
- **KYC:** identity, bank and UPI document review.
- **Moderation:** reports, complaints, content actions, suspensions and bans.

Permissions must be enforced by trusted server-side Firebase callable functions / custom claims. Hiding a menu item in the browser is not authorization.

## Mandatory controls
- Every privileged operation is checked server-side against the actor's role and permission.
- Append-only audit records include actor UID/role, action, target, reason, timestamp and outcome.
- Coin or gift balance corrections/reversals require a separate requester and approver; the same admin cannot approve their own request.
- KYC documents and financial data are not exposed to roles that do not need them.
- Sensitive actions require confirmation and a reason.
- Admin login does **not** require mandatory 2FA, per the product decision; use secure sessions, role checks and audit monitoring.

## Development status
The current screen is a UI foundation only. KPI values are intentionally shown as unavailable until secured server-side dashboard summary APIs are implemented. No fake production data is displayed.

## Local development
```sh
cd admin-dashboard
npm install
npm run dev
```

Build check:
```sh
npm run build
```

## Integration sequence
1. Complete responsive shell and navigation.
2. Add admin identity/role bootstrap and protected routing.
3. Implement server-side admin claims and callable APIs.
4. Connect read-only overview and module data.
5. Add guarded workflows, dual approval and audit logging.
6. Add deployment configuration only after security and emulator tests pass.
