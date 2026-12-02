# Payoneer product-scope review for New Star

Review date: 2026-12-02

This is a product-capability note based on publicly available Payoneer pages and terms. It is not approval, legal advice, a country-by-country eligibility decision, or evidence that the New Star business account is eligible.

## Keep collection and payouts separate

### Creator payouts (outbound)

Payoneer advertises its Mass Payouts program for eligible businesses/platforms, with coverage described as 190+ countries and territories and 70+ payout currencies. It also describes recipient payout options such as Payoneer accounts, local bank accounts, and eligible cards where supported.

That headline coverage is not a guarantee that every country + recipient + method + currency combination is available to every customer. New Star must confirm the exact program, country corridor, recipient type, currency, local method, business eligibility, limits, and fees with Payoneer before recording a route as available.

Official sources:
- https://www.payoneer.com/mass-payouts/
- https://www.payoneer.com/marketplace/

### Coin purchases (inbound customer collection)

Mass Payouts is an outbound disbursement product. It is not a coin-purchase checkout integration.

Payoneer Checkout is a separate product. Payoneer's published US Checkout terms say the service is currently provided only to US customers/entities, subject to KYC, underwriting, and approval. Payoneer's general Checkout page also describes additional Hong Kong-entity eligibility conditions. Product availability can vary by integration and market.

Therefore New Star must not assume that a Payoneer Mass Payout relationship also grants Payoneer Checkout, or that Checkout is available to a Nepal-based merchant. Confirm the exact merchant legal entity and product eligibility directly with Payoneer before designing an inbound payment integration around it.

Official sources:
- https://pubs.payoneer.com/legal/PayoneerCheckout2TermsAndConditionsUS_Sep2026.htm
- https://www.payoneer.com/checkout/

## Implementation decision

- Keep Payoneer Mass Payout as a candidate payout provider only, pending business onboarding and exact corridor verification.
- Do not use Payoneer Mass Payout as the customer coin-purchase provider.
- Do not add a Payoneer Checkout option to New Star until the merchant entity and Checkout product have been explicitly approved.
- Do not store Payoneer secrets in Android, source control, or chat. A legal business representative should manage provider onboarding and secret storage.
- Keep all country routes disabled and `not_verified` until exact route evidence and approved onboarding exist.

This note does not activate payment collection or payouts and does not change the live Supabase database.
