# Reviewed ISO 4217 country-name crosswalk

**Review date:** 2026-12-02  
**Currency source snapshot:** SIX List One, published 2026-09-17, inspected via the SIX-derived `unitsml/iso4217` XML snapshot.  
**Purpose:** resolve the 31 strict-name mismatches found between `public.country_catalog` and SIX List One without guessing from country names alone.

## Method and limits

- The app's existing ISO 3166-1 alpha-2 country/territory code is the stable crosswalk key.
- Each alpha-2 key below is explicitly paired with the matching SIX List One entity name and its ordinary (non-fund) currency row.
- Currency codes, numeric codes, and minor-unit values are transcribed from the snapshot; numeric codes remain three-character strings.
- Entries marked as fund codes are excluded. For example, the United States' additional `USN` row is a fund code and is not included.
- This is a reference-data crosswalk only. It does **not** establish payment-provider support, local legal-tender status for every use case, or payout eligibility.

## Crosswalk

| Catalog ISO2 | Country catalog name | SIX List One entity name | Currency | ISO numeric | Minor unit | Fund row? |
|---|---|---|---|---:|---:|---|
| AE | United Arab Emirates | UNITED ARAB EMIRATES (THE) | AED — UAE Dirham | 784 | 2 | No |
| BS | Bahamas | BAHAMAS (THE) | BSD — Bahamian Dollar | 044 | 2 | No |
| CC | Cocos (Keeling) Islands | COCOS (KEELING) ISLANDS (THE) | AUD — Australian Dollar | 036 | 2 | No |
| CD | Congo, Democratic Republic of the | CONGO (THE DEMOCRATIC REPUBLIC OF THE) | CDF — Congolese Franc | 976 | 2 | No |
| CF | Central African Republic | CENTRAL AFRICAN REPUBLIC (THE) | XAF — CFA Franc BEAC | 950 | 0 | No |
| CG | Congo | CONGO (THE) | XAF — CFA Franc BEAC | 950 | 0 | No |
| CK | Cook Islands | COOK ISLANDS (THE) | NZD — New Zealand Dollar | 554 | 2 | No |
| DO | Dominican Republic | DOMINICAN REPUBLIC (THE) | DOP — Dominican Peso | 214 | 2 | No |
| FK | Falkland Islands (Malvinas) | FALKLAND ISLANDS (THE) [MALVINAS] | FKP — Falkland Islands Pound | 238 | 2 | No |
| FO | Faroe Islands | FAROE ISLANDS (THE) | DKK — Danish Krone | 208 | 2 | No |
| GB | United Kingdom | UNITED KINGDOM OF GREAT BRITAIN AND NORTHERN IRELAND (THE) | GBP — Pound Sterling | 826 | 2 | No |
| GM | Gambia | GAMBIA (THE) | GMD — Dalasi | 270 | 2 | No |
| IO | British Indian Ocean Territory | BRITISH INDIAN OCEAN TERRITORY (THE) | USD — US Dollar | 840 | 2 | No |
| KM | Comoros | COMOROS (THE) | KMF — Comorian Franc | 174 | 0 | No |
| KP | Korea, Democratic People's Republic of | KOREA (THE DEMOCRATIC PEOPLE’S REPUBLIC OF) | KPW — North Korean Won | 408 | 2 | No |
| KR | Korea, Republic of | KOREA (THE REPUBLIC OF) | KRW — Won | 410 | 0 | No |
| KY | Cayman Islands | CAYMAN ISLANDS (THE) | KYD — Cayman Islands Dollar | 136 | 2 | No |
| LA | Lao People's Democratic Republic | LAO PEOPLE’S DEMOCRATIC REPUBLIC (THE) | LAK — Lao Kip | 418 | 2 | No |
| MD | Moldova, Republic of | MOLDOVA (THE REPUBLIC OF) | MDL — Moldovan Leu | 498 | 2 | No |
| MH | Marshall Islands | MARSHALL ISLANDS (THE) | USD — US Dollar | 840 | 2 | No |
| MP | Northern Mariana Islands | NORTHERN MARIANA ISLANDS (THE) | USD — US Dollar | 840 | 2 | No |
| NE | Niger | NIGER (THE) | XOF — CFA Franc BCEAO | 952 | 0 | No |
| NL | Netherlands | NETHERLANDS (THE) | EUR — Euro | 978 | 2 | No |
| PH | Philippines | PHILIPPINES (THE) | PHP — Philippine Peso | 608 | 2 | No |
| RU | Russian Federation | RUSSIAN FEDERATION (THE) | RUB — Russian Ruble | 643 | 2 | No |
| SD | Sudan | SUDAN (THE) | SDG — Sudanese Pound | 938 | 2 | No |
| TC | Turks and Caicos Islands | TURKS AND CAICOS ISLANDS (THE) | USD — US Dollar | 840 | 2 | No |
| TF | French Southern Territories | FRENCH SOUTHERN TERRITORIES (THE) | EUR — Euro | 978 | 2 | No |
| UM | United States Minor Outlying Islands | UNITED STATES MINOR OUTLYING ISLANDS (THE) | USD — US Dollar | 840 | 2 | No |
| US | United States | UNITED STATES OF AMERICA (THE) | USD — US Dollar | 840 | 2 | No |
| VA | Holy See | HOLY SEE (THE) | EUR — Euro | 978 | 2 | No |

## Additional aliases confirmed during the full 249-row reconciliation

The full catalog pass identified seven further country-name variants that also require an explicit ISO alpha-2 crosswalk. They are included here to make this a complete audit artifact.

| Catalog ISO2 | Country catalog name | SIX List One entity name | Currency |
|---|---|---|---|
| BO | Bolivia, Plurinational State of | BOLIVIA (PLURINATIONAL STATE OF) | BOB — Boliviano |
| FM | Micronesia, Federated States of | MICRONESIA (FEDERATED STATES OF) | USD — US Dollar |
| IR | Iran, Islamic Republic of | IRAN (ISLAMIC REPUBLIC OF) | IRR — Iranian Rial |
| TW | Taiwan, Province of China | TAIWAN (PROVINCE OF CHINA) | TWD — New Taiwan Dollar |
| VE | Venezuela, Bolivarian Republic of | VENEZUELA (BOLIVARIAN REPUBLIC OF) | VES and VED — listed ordinary rows |
| VG | Virgin Islands, British | VIRGIN ISLANDS (BRITISH) | USD — US Dollar |
| VI | Virgin Islands, U.S. | VIRGIN ISLANDS (U.S.) | USD — US Dollar |

The initial strict-name mismatch list had 31 rows. The full 249-row pass found these seven additional aliases, so the complete reviewed crosswalk now contains **38 explicit name mappings**.

## Review notes

- **38** explicit country-name aliases are now documented across the initial and additional crosswalk sections.
- The two Congo entries are kept distinct: `CD → CDF` and `CG → XAF`.
- The two Korea entries are kept distinct: `KP → KPW` and `KR → KRW`.
- Niger (`NE`) is matched to `NIGER (THE) → XOF`, not Nigeria.
- United States (`US`) maps to ordinary `USD`; the separate `USN` entry is explicitly marked as a fund code and is excluded.
- Some territories use another jurisdiction's currency in List One (for example USD, AUD, NZD, DKK, or EUR). This records the SIX reference association only; it is not a claim that every provider can pay out to that territory.

## Decision

The strict-name mismatch blocker is resolved with 38 explicit country-name aliases, and the full 249-row catalog reconciliation is recorded in `docs/ISO_4217_FULL_COUNTRY_RECONCILIATION.md`. **Do not seed currency rows automatically yet.** Review the seven multiple-currency cases, the three no-universal-currency entries, effective dates, and source freshness. Fund rows remain excluded. Provider-specific checkout and payout availability must be audited separately.

No database writes were made. No provider routes were enabled. No live payment, coin purchase, withdrawal, or transfer behavior was changed.
