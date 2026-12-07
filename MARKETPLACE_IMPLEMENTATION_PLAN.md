# PPA CONNECT Marketplace Implementation Plan

## Approved product model

- Fulfilment is arranged by the seller and buyer; PPA CONNECT does not operate couriers, delivery staff, warehouses, or a delivery fleet.
- Supported handover methods: Seller Delivery, Self Pickup, and Local Meet-up.
- Sellers choose which methods are available on each listing.
- Buyers choose one of the seller's available methods for each cart item.
- Buyer and seller coordinate delivery charges, address/collection details, and handover timing before the order is committed.

## Existing code changes

- Marketplace listing model now reads `fulfillmentOptions`.
- New listings let sellers select one or more of the three supported handover methods.
- Listing details show the available handover methods.
- Buyers can select a method before adding an item to the cart; the cart retains that choice.
- Legacy listings without the new field remain visible and tell buyers to contact the seller.
- Firestore listing rules validate the allowed fulfilment values.
- Marketplace order/payment documents are server-managed; clients cannot create or mark orders as paid.

## Secure online payment architecture

Proposed India-first provider: **Razorpay Standard Checkout**, with **Razorpay Route** for seller linked accounts and split settlements once the marketplace account is approved for Route.

1. Android asks a callable Cloud Function to start checkout using only listing IDs, quantities, and selected fulfilment methods.
2. The server re-reads listing price, seller, status, stock, and allowed fulfilment methods from Firestore. Never trust a client-supplied amount or seller identity.
3. The server creates the provider order using Firebase Secret Manager credentials and creates a private, server-managed Marketplace order.
4. Android launches the official provider checkout with the server-created provider order ID.
5. A second callable verifies the provider signature using the order ID stored by the server and verifies the provider payment status server-to-server.
6. A signed webhook provides the durable payment event. Webhook signatures and event IDs are verified; duplicate events are idempotent.
7. Only verified captured payments can move an order to paid/confirmed. Client-side callbacks alone never mark an order paid.
8. Refunds, cancellations, seller transfers, and reconciliation are server-controlled and auditable.

### Secrets and account prerequisites

Store credentials only in Firebase Functions Secret Manager, never in Android resources, source files, Firestore client-readable documents, or GitHub Actions logs.

Required before real payments:
- Razorpay account and test API keys.
- Razorpay webhook secret and configured payment events.
- For marketplace seller payouts, Razorpay Route activation and seller linked-account onboarding/KYC.
- Approved seller settlement, refund, cancellation, and dispute policies.

Do not collect live money or promise seller payouts until the provider account, Route capability, business/KYC requirements, and settlement flow are approved. If Route is not enabled, keep checkout disabled rather than holding seller funds in an informal platform wallet.

## Order data model

`marketplaceOrders/{orderId}` is written by Cloud Functions only and readable only by the buyer and seller.

- buyerId, sellerId, listingId, listingTitle, quantity
- unitPricePaise, totalAmountPaise, currency
- fulfillmentMethod, agreedDeliveryFeePaise, delivery/collection details
- orderStatus: awaiting_payment, paid, accepted, ready_for_pickup, dispatched, completed, cancelled, refund_pending, refunded
- paymentStatus: created, authorized, captured, failed, refund_pending, refunded
- provider, providerOrderId, providerPaymentId
- createdAt, updatedAt, paidAt, completedAt

Payment event records are private to server functions. Do not store card numbers, CVV, UPI PIN, or provider secrets.

## Delivery and order states

- Seller Delivery: seller arranges shipping; delivery fee and destination are confirmed before checkout.
- Self Pickup: buyer collects from seller's stated pickup location.
- Local Meet-up: buyer and seller agree a safe public handover place and time.
- Seller marks handover milestones; buyer confirmation completes the order. Any disputed or failed handover goes to a support/refund workflow.

## Test and release checklist

- Listing creation rejects empty or unsupported fulfilment methods.
- Buyers cannot choose a method not offered by the seller.
- Buyers cannot edit listing price, stock, seller identity, order status, or payment status.
- Server rejects self-purchase, inactive listings, insufficient stock, invalid quantities, and mismatched amounts.
- Invalid signatures, failed payments, wrong provider order IDs, and duplicate webhooks do not mark an order paid.
- Successful captured payment is recorded once; stock reservation/decrement and payment updates are transactional.
- Refund and seller transfer events are reconciled and auditable.
- Run Functions tests, Firestore emulator security tests, and Android CI before deployment.
