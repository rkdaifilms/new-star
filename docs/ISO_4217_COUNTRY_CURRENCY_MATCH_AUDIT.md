# ISO 4217 country-currency matching audit

**Audit date:** 2026-12-02  
**SIX List One snapshot date:** 2026-09-17  
**Purpose:** identify safe country-name matches before creating any reference-only country/currency rows.

## Sources and provenance

- SIX identifies itself as the official ISO 4217 currency-code Maintenance Agency and publishes List One (current currencies and funds): https://www.six-group.com/en/products-services/financial-information/market-reference-data/data-standards.html
- The machine-readable snapshot inspected for this audit is `raw/list-one.xml` from https://github.com/unitsml/iso4217 (a repository describing its raw files as snapshots of SIX lists). The XML header says `Pblshd="2026-09-17"`.
- The app-side country/territory comparison set was read from the live `public.country_catalog` table using only a SELECT query.

## Results

- Country catalog: **249** rows.
- SIX List One XML: **280** entity entries.
- Entries with an alphabetic currency/fund code: **277**.
- Of those coded entries, **10** are explicitly marked by SIX as fund codes; they must not be treated as ordinary circulating country currencies by an automatic import.
- A strict Unicode-normalized country-name comparison matched **218 of 249** catalog names.
- **31** catalog names did not match a List One entity name exactly after normalization. These are unresolved name-crosswalk cases, not proof that those countries lack a currency.
- Three List One entities explicitly say “No universal currency” and have no currency code: Antarctica, Palestine (State of), and South Georgia and the South Sandwich Islands. Do not create currency rows for these from this source.
- Several entities have multiple List One rows. Some are fund codes; others represent more than one listed currency. A naïve “one country = one code” import would be incorrect.

## Unmatched country-catalog names requiring an explicit reviewed crosswalk

| ISO2 | Country catalog name |
|---|---|
| AE | United Arab Emirates |
| BS | Bahamas |
| CC | Cocos (Keeling) Islands |
| CD | Congo, Democratic Republic of the |
| CF | Central African Republic |
| CG | Congo |
| CK | Cook Islands |
| DO | Dominican Republic |
| FK | Falkland Islands (Malvinas) |
| FO | Faroe Islands |
| GB | United Kingdom |
| GM | Gambia |
| IO | British Indian Ocean Territory |
| KM | Comoros |
| KP | Korea, Democratic People's Republic of |
| KR | Korea, Republic of |
| KY | Cayman Islands |
| LA | Lao People's Democratic Republic |
| MD | Moldova, Republic of |
| MH | Marshall Islands |
| MP | Northern Mariana Islands |
| NE | Niger |
| NL | Netherlands |
| PH | Philippines |
| RU | Russian Federation |
| SD | Sudan |
| TC | Turks and Caicos Islands |
| TF | French Southern Territories |
| UM | United States Minor Outlying Islands |
| US | United States |
| VA | Holy See |

## Multi-row examples requiring policy review

The List One rows include both ordinary currency codes and fund codes. Examples observed in the exact-name matches:

- Bhutan: INR and BTN (two non-fund rows).
- Haiti: HTG and USD (two non-fund rows).
- Lesotho: LSL and ZAR (two non-fund rows).
- Namibia: NAD and ZAR (two non-fund rows).
- Panama: PAB and USD (two non-fund rows).
- El Salvador: SVC and USD (two non-fund rows).
- Venezuela: VES and VED (two non-fund rows).
- Bolivia, Switzerland, Chile, Colombia, Mexico, and Uruguay also have fund-code rows; do not treat those fund codes as ordinary local payout currencies.

This is an ISO-reference audit, not a recommendation that every listed currency is legal tender for every local use or suitable for a payout route. Product-specific provider support must be verified independently.

## Decision

The 31 strict-name mismatches now have an explicit alpha-2-to-SIX-entity crosswalk in `docs/ISO_4217_REVIEWED_COUNTRY_CROSSWALK.md` (31/31 documented). This resolves the name-matching gap, but it does not complete the full 249-country currency audit.

**Do not seed the currency table yet.** The 31 name mismatches are now documented in `docs/ISO_4217_REVIEWED_COUNTRY_CROSSWALK.md`. Before seeding, still reconcile the complete 249-row catalog, confirm ordinary currency rows versus fund codes, and review multiple-currency and no-universal-currency cases. Preserve the ISO numeric code as three characters (including leading zeros) and preserve the SIX minor-unit value exactly; “N.A.” must not be silently converted to zero.

No database writes were made. No payout route was enabled. No payment provider, checkout, withdrawal, or transfer behavior was changed.
