# Full ISO 4217 reconciliation of New Star country catalog

**Audit date:** 2026-12-02  
**Live catalog source:** read-only SELECT from `public.country_catalog` (project `uzsusgoetrkujmofxcmb`).  
**Currency authority:** SIX Group is the ISO 4217 Maintenance Agency.  
**Snapshot inspected:** SIX-derived `unitsml/iso4217/raw/list-one.xml`, publication date 2026-09-17.

## Summary

- Country/territory catalog rows: **249**
- Entity-name matches after reviewed alpha-2 crosswalk: **249/249**
- Unmatched rows: **0**
- Entries with multiple ordinary currency rows: **7**
- Entries without an ordinary coded currency row: **3**
- Fund-code rows excluded from ordinary currency choices: **9**

## Full country and currency reference

Every ordinary non-fund currency row from the matching SIX List One entity is retained. This is reference information, not a declaration that a currency is accepted by every payment provider or available for creator payouts.

| ISO2 | ISO3 | Country catalog name | SIX List One entity | Ordinary currency row(s) |
|---|---|---|---|---|
| AD | AND | Andorra | Andorra | EUR Euro [978, minor 2] |
| AE | ARE | United Arab Emirates | UNITED ARAB EMIRATES (THE) | AED UAE Dirham [784, minor 2] |
| AF | AFG | Afghanistan | Afghanistan | AFN Afghani [971, minor 2] |
| AG | ATG | Antigua and Barbuda | Antigua and Barbuda | XCD East Caribbean Dollar [951, minor 2] |
| AI | AIA | Anguilla | Anguilla | XCD East Caribbean Dollar [951, minor 2] |
| AL | ALB | Albania | Albania | ALL Lek [008, minor 2] |
| AM | ARM | Armenia | Armenia | AMD Armenian Dram [051, minor 2] |
| AO | AGO | Angola | Angola | AOA Kwanza [973, minor 2] |
| AQ | ATA | Antarctica | Antarctica | No universal currency |
| AR | ARG | Argentina | Argentina | ARS Argentine Peso [032, minor 2] |
| AS | ASM | American Samoa | American Samoa | USD US Dollar [840, minor 2] |
| AT | AUT | Austria | Austria | EUR Euro [978, minor 2] |
| AU | AUS | Australia | Australia | AUD Australian Dollar [036, minor 2] |
| AW | ABW | Aruba | Aruba | AWG Aruban Florin [533, minor 2] |
| AX | ALA | Åland Islands | Åland Islands | EUR Euro [978, minor 2] |
| AZ | AZE | Azerbaijan | Azerbaijan | AZN Azerbaijan Manat [944, minor 2] |
| BA | BIH | Bosnia and Herzegovina | Bosnia and Herzegovina | BAM Convertible Mark [977, minor 2] |
| BB | BRB | Barbados | Barbados | BBD Barbados Dollar [052, minor 2] |
| BD | BGD | Bangladesh | Bangladesh | BDT Taka [050, minor 2] |
| BE | BEL | Belgium | Belgium | EUR Euro [978, minor 2] |
| BF | BFA | Burkina Faso | Burkina Faso | XOF CFA Franc BCEAO [952, minor 0] |
| BG | BGR | Bulgaria | Bulgaria | EUR Euro [978, minor 2] |
| BH | BHR | Bahrain | Bahrain | BHD Bahraini Dinar [048, minor 3] |
| BI | BDI | Burundi | Burundi | BIF Burundi Franc [108, minor 0] |
| BJ | BEN | Benin | Benin | XOF CFA Franc BCEAO [952, minor 0] |
| BL | BLM | Saint Barthélemy | Saint Barthélemy | EUR Euro [978, minor 2] |
| BM | BMU | Bermuda | Bermuda | BMD Bermudian Dollar [060, minor 2] |
| BN | BRN | Brunei Darussalam | Brunei Darussalam | BND Brunei Dollar [096, minor 2] |
| BO | BOL | Bolivia, Plurinational State of | BOLIVIA (PLURINATIONAL STATE OF) | BOB Boliviano [068, minor 2] (fund excluded: BOV) |
| BQ | BES | Bonaire, Sint Eustatius and Saba | Bonaire, Sint Eustatius and Saba | USD US Dollar [840, minor 2] |
| BR | BRA | Brazil | Brazil | BRL Brazilian Real [986, minor 2] |
| BS | BHS | Bahamas | BAHAMAS (THE) | BSD Bahamian Dollar [044, minor 2] |
| BT | BTN | Bhutan | Bhutan | INR Indian Rupee [356, minor 2]; BTN Ngultrum [064, minor 2] |
| BV | BVT | Bouvet Island | Bouvet Island | NOK Norwegian Krone [578, minor 2] |
| BW | BWA | Botswana | Botswana | BWP Pula [072, minor 2] |
| BY | BLR | Belarus | Belarus | BYN Belarusian Ruble [933, minor 2] |
| BZ | BLZ | Belize | Belize | BZD Belize Dollar [084, minor 2] |
| CA | CAN | Canada | Canada | CAD Canadian Dollar [124, minor 2] |
| CC | CCK | Cocos (Keeling) Islands | COCOS (KEELING) ISLANDS (THE) | AUD Australian Dollar [036, minor 2] |
| CD | COD | Congo, Democratic Republic of the | CONGO (THE DEMOCRATIC REPUBLIC OF THE) | CDF Congolese Franc [976, minor 2] |
| CF | CAF | Central African Republic | CENTRAL AFRICAN REPUBLIC (THE) | XAF CFA Franc BEAC [950, minor 0] |
| CG | COG | Congo | CONGO (THE) | XAF CFA Franc BEAC [950, minor 0] |
| CH | CHE | Switzerland | Switzerland | CHF Swiss Franc [756, minor 2] (fund excluded: CHE, CHW) |
| CI | CIV | Côte d'Ivoire | Côte d'Ivoire | XOF CFA Franc BCEAO [952, minor 0] |
| CK | COK | Cook Islands | COOK ISLANDS (THE) | NZD New Zealand Dollar [554, minor 2] |
| CL | CHL | Chile | Chile | CLP Chilean Peso [152, minor 0] (fund excluded: CLF) |
| CM | CMR | Cameroon | Cameroon | XAF CFA Franc BEAC [950, minor 0] |
| CN | CHN | China | China | CNY Yuan Renminbi [156, minor 2] |
| CO | COL | Colombia | Colombia | COP Colombian Peso [170, minor 2] (fund excluded: COU) |
| CR | CRI | Costa Rica | Costa Rica | CRC Costa Rican Colon [188, minor 2] |
| CU | CUB | Cuba | Cuba | CUP Cuban Peso [192, minor 2] |
| CV | CPV | Cabo Verde | Cabo Verde | CVE Cabo Verde Escudo [132, minor 2] |
| CW | CUW | Curaçao | Curaçao | XCG Caribbean Guilder [532, minor 2] |
| CX | CXR | Christmas Island | Christmas Island | AUD Australian Dollar [036, minor 2] |
| CY | CYP | Cyprus | Cyprus | EUR Euro [978, minor 2] |
| CZ | CZE | Czechia | Czechia | CZK Czech Koruna [203, minor 2] |
| DE | DEU | Germany | Germany | EUR Euro [978, minor 2] |
| DJ | DJI | Djibouti | Djibouti | DJF Djibouti Franc [262, minor 0] |
| DK | DNK | Denmark | Denmark | DKK Danish Krone [208, minor 2] |
| DM | DMA | Dominica | Dominica | XCD East Caribbean Dollar [951, minor 2] |
| DO | DOM | Dominican Republic | DOMINICAN REPUBLIC (THE) | DOP Dominican Peso [214, minor 2] |
| DZ | DZA | Algeria | Algeria | DZD Algerian Dinar [012, minor 2] |
| EC | ECU | Ecuador | Ecuador | USD US Dollar [840, minor 2] |
| EE | EST | Estonia | Estonia | EUR Euro [978, minor 2] |
| EG | EGY | Egypt | Egypt | EGP Egyptian Pound [818, minor 2] |
| EH | ESH | Western Sahara | Western Sahara | MAD Moroccan Dirham [504, minor 2] |
| ER | ERI | Eritrea | Eritrea | ERN Nakfa [232, minor 2] |
| ES | ESP | Spain | Spain | EUR Euro [978, minor 2] |
| ET | ETH | Ethiopia | Ethiopia | ETB Ethiopian Birr [230, minor 2] |
| FI | FIN | Finland | Finland | EUR Euro [978, minor 2] |
| FJ | FJI | Fiji | Fiji | FJD Fiji Dollar [242, minor 2] |
| FK | FLK | Falkland Islands (Malvinas) | FALKLAND ISLANDS (THE) [MALVINAS] | FKP Falkland Islands Pound [238, minor 2] |
| FM | FSM | Micronesia, Federated States of | MICRONESIA (FEDERATED STATES OF) | USD US Dollar [840, minor 2] |
| FO | FRO | Faroe Islands | FAROE ISLANDS (THE) | DKK Danish Krone [208, minor 2] |
| FR | FRA | France | France | EUR Euro [978, minor 2] |
| GA | GAB | Gabon | Gabon | XAF CFA Franc BEAC [950, minor 0] |
| GB | GBR | United Kingdom | UNITED KINGDOM OF GREAT BRITAIN AND NORTHERN IRELAND (THE) | GBP Pound Sterling [826, minor 2] |
| GD | GRD | Grenada | Grenada | XCD East Caribbean Dollar [951, minor 2] |
| GE | GEO | Georgia | Georgia | GEL Lari [981, minor 2] |
| GF | GUF | French Guiana | French Guiana | EUR Euro [978, minor 2] |
| GG | GGY | Guernsey | Guernsey | GBP Pound Sterling [826, minor 2] |
| GH | GHA | Ghana | Ghana | GHS Ghana Cedi [936, minor 2] |
| GI | GIB | Gibraltar | Gibraltar | GIP Gibraltar Pound [292, minor 2] |
| GL | GRL | Greenland | Greenland | DKK Danish Krone [208, minor 2] |
| GM | GMB | Gambia | GAMBIA (THE) | GMD Dalasi [270, minor 2] |
| GN | GIN | Guinea | Guinea | GNF Guinean Franc [324, minor 0] |
| GP | GLP | Guadeloupe | Guadeloupe | EUR Euro [978, minor 2] |
| GQ | GNQ | Equatorial Guinea | Equatorial Guinea | XAF CFA Franc BEAC [950, minor 0] |
| GR | GRC | Greece | Greece | EUR Euro [978, minor 2] |
| GS | SGS | South Georgia and the South Sandwich Islands | South Georgia and the South Sandwich Islands | No universal currency |
| GT | GTM | Guatemala | Guatemala | GTQ Quetzal [320, minor 2] |
| GU | GUM | Guam | Guam | USD US Dollar [840, minor 2] |
| GW | GNB | Guinea-Bissau | Guinea-Bissau | XOF CFA Franc BCEAO [952, minor 0] |
| GY | GUY | Guyana | Guyana | GYD Guyana Dollar [328, minor 2] |
| HK | HKG | Hong Kong | Hong Kong | HKD Hong Kong Dollar [344, minor 2] |
| HM | HMD | Heard Island and McDonald Islands | Heard Island and McDonald Islands | AUD Australian Dollar [036, minor 2] |
| HN | HND | Honduras | Honduras | HNL Lempira [340, minor 2] |
| HR | HRV | Croatia | Croatia | EUR Euro [978, minor 2] |
| HT | HTI | Haiti | Haiti | HTG Gourde [332, minor 2]; USD US Dollar [840, minor 2] |
| HU | HUN | Hungary | Hungary | HUF Forint [348, minor 2] |
| ID | IDN | Indonesia | Indonesia | IDR Rupiah [360, minor 2] |
| IE | IRL | Ireland | Ireland | EUR Euro [978, minor 2] |
| IL | ISR | Israel | Israel | ILS New Israeli Sheqel [376, minor 2] |
| IM | IMN | Isle of Man | Isle of Man | GBP Pound Sterling [826, minor 2] |
| IN | IND | India | India | INR Indian Rupee [356, minor 2] |
| IO | IOT | British Indian Ocean Territory | BRITISH INDIAN OCEAN TERRITORY (THE) | USD US Dollar [840, minor 2] |
| IQ | IRQ | Iraq | Iraq | IQD Iraqi Dinar [368, minor 3] |
| IR | IRN | Iran, Islamic Republic of | IRAN (ISLAMIC REPUBLIC OF) | IRR Iranian Rial [364, minor 2] |
| IS | ISL | Iceland | Iceland | ISK Iceland Krona [352, minor 0] |
| IT | ITA | Italy | Italy | EUR Euro [978, minor 2] |
| JE | JEY | Jersey | Jersey | GBP Pound Sterling [826, minor 2] |
| JM | JAM | Jamaica | Jamaica | JMD Jamaican Dollar [388, minor 2] |
| JO | JOR | Jordan | Jordan | JOD Jordanian Dinar [400, minor 3] |
| JP | JPN | Japan | Japan | JPY Yen [392, minor 0] |
| KE | KEN | Kenya | Kenya | KES Kenyan Shilling [404, minor 2] |
| KG | KGZ | Kyrgyzstan | Kyrgyzstan | KGS Som [417, minor 2] |
| KH | KHM | Cambodia | Cambodia | KHR Riel [116, minor 2] |
| KI | KIR | Kiribati | Kiribati | AUD Australian Dollar [036, minor 2] |
| KM | COM | Comoros | COMOROS (THE) | KMF Comorian Franc [174, minor 0] |
| KN | KNA | Saint Kitts and Nevis | Saint Kitts and Nevis | XCD East Caribbean Dollar [951, minor 2] |
| KP | PRK | Korea, Democratic People's Republic of | KOREA (THE DEMOCRATIC PEOPLE’S REPUBLIC OF) | KPW North Korean Won [408, minor 2] |
| KR | KOR | Korea, Republic of | KOREA (THE REPUBLIC OF) | KRW Won [410, minor 0] |
| KW | KWT | Kuwait | Kuwait | KWD Kuwaiti Dinar [414, minor 3] |
| KY | CYM | Cayman Islands | CAYMAN ISLANDS (THE) | KYD Cayman Islands Dollar [136, minor 2] |
| KZ | KAZ | Kazakhstan | Kazakhstan | KZT Tenge [398, minor 2] |
| LA | LAO | Lao People's Democratic Republic | LAO PEOPLE’S DEMOCRATIC REPUBLIC (THE) | LAK Lao Kip [418, minor 2] |
| LB | LBN | Lebanon | Lebanon | LBP Lebanese Pound [422, minor 2] |
| LC | LCA | Saint Lucia | Saint Lucia | XCD East Caribbean Dollar [951, minor 2] |
| LI | LIE | Liechtenstein | Liechtenstein | CHF Swiss Franc [756, minor 2] |
| LK | LKA | Sri Lanka | Sri Lanka | LKR Sri Lanka Rupee [144, minor 2] |
| LR | LBR | Liberia | Liberia | LRD Liberian Dollar [430, minor 2] |
| LS | LSO | Lesotho | Lesotho | LSL Loti [426, minor 2]; ZAR Rand [710, minor 2] |
| LT | LTU | Lithuania | Lithuania | EUR Euro [978, minor 2] |
| LU | LUX | Luxembourg | Luxembourg | EUR Euro [978, minor 2] |
| LV | LVA | Latvia | Latvia | EUR Euro [978, minor 2] |
| LY | LBY | Libya | Libya | LYD Libyan Dinar [434, minor 3] |
| MA | MAR | Morocco | Morocco | MAD Moroccan Dirham [504, minor 2] |
| MC | MCO | Monaco | Monaco | EUR Euro [978, minor 2] |
| MD | MDA | Moldova, Republic of | MOLDOVA (THE REPUBLIC OF) | MDL Moldovan Leu [498, minor 2] |
| ME | MNE | Montenegro | Montenegro | EUR Euro [978, minor 2] |
| MF | MAF | Saint Martin (French part) | Saint Martin (French part) | EUR Euro [978, minor 2] |
| MG | MDG | Madagascar | Madagascar | MGA Malagasy Ariary [969, minor 2] |
| MH | MHL | Marshall Islands | MARSHALL ISLANDS (THE) | USD US Dollar [840, minor 2] |
| MK | MKD | North Macedonia | North Macedonia | MKD Denar [807, minor 2] |
| ML | MLI | Mali | Mali | XOF CFA Franc BCEAO [952, minor 0] |
| MM | MMR | Myanmar | Myanmar | MMK Kyat [104, minor 2] |
| MN | MNG | Mongolia | Mongolia | MNT Tugrik [496, minor 2] |
| MO | MAC | Macao | Macao | MOP Pataca [446, minor 2] |
| MP | MNP | Northern Mariana Islands | NORTHERN MARIANA ISLANDS (THE) | USD US Dollar [840, minor 2] |
| MQ | MTQ | Martinique | Martinique | EUR Euro [978, minor 2] |
| MR | MRT | Mauritania | Mauritania | MRU Ouguiya [929, minor 2] |
| MS | MSR | Montserrat | Montserrat | XCD East Caribbean Dollar [951, minor 2] |
| MT | MLT | Malta | Malta | EUR Euro [978, minor 2] |
| MU | MUS | Mauritius | Mauritius | MUR Mauritius Rupee [480, minor 2] |
| MV | MDV | Maldives | Maldives | MVR Rufiyaa [462, minor 2] |
| MW | MWI | Malawi | Malawi | MWK Malawi Kwacha [454, minor 2] |
| MX | MEX | Mexico | Mexico | MXN Mexican Peso [484, minor 2] (fund excluded: MXV) |
| MY | MYS | Malaysia | Malaysia | MYR Malaysian Ringgit [458, minor 2] |
| MZ | MOZ | Mozambique | Mozambique | MZN Mozambique Metical [943, minor 2] |
| NA | NAM | Namibia | Namibia | NAD Namibia Dollar [516, minor 2]; ZAR Rand [710, minor 2] |
| NC | NCL | New Caledonia | New Caledonia | XPF CFP Franc [953, minor 0] |
| NE | NER | Niger | NIGER (THE) | XOF CFA Franc BCEAO [952, minor 0] |
| NF | NFK | Norfolk Island | Norfolk Island | AUD Australian Dollar [036, minor 2] |
| NG | NGA | Nigeria | Nigeria | NGN Naira [566, minor 2] |
| NI | NIC | Nicaragua | Nicaragua | NIO Cordoba Oro [558, minor 2] |
| NL | NLD | Netherlands | NETHERLANDS (THE) | EUR Euro [978, minor 2] |
| NO | NOR | Norway | Norway | NOK Norwegian Krone [578, minor 2] |
| NP | NPL | Nepal | Nepal | NPR Nepalese Rupee [524, minor 2] |
| NR | NRU | Nauru | Nauru | AUD Australian Dollar [036, minor 2] |
| NU | NIU | Niue | Niue | NZD New Zealand Dollar [554, minor 2] |
| NZ | NZL | New Zealand | New Zealand | NZD New Zealand Dollar [554, minor 2] |
| OM | OMN | Oman | Oman | OMR Rial Omani [512, minor 3] |
| PA | PAN | Panama | Panama | PAB Balboa [590, minor 2]; USD US Dollar [840, minor 2] |
| PE | PER | Peru | Peru | PEN Sol [604, minor 2] |
| PF | PYF | French Polynesia | French Polynesia | XPF CFP Franc [953, minor 0] |
| PG | PNG | Papua New Guinea | Papua New Guinea | PGK Kina [598, minor 2] |
| PH | PHL | Philippines | PHILIPPINES (THE) | PHP Philippine Peso [608, minor 2] |
| PK | PAK | Pakistan | Pakistan | PKR Pakistan Rupee [586, minor 2] |
| PL | POL | Poland | Poland | PLN Zloty [985, minor 2] |
| PM | SPM | Saint Pierre and Miquelon | Saint Pierre and Miquelon | EUR Euro [978, minor 2] |
| PN | PCN | Pitcairn | Pitcairn | NZD New Zealand Dollar [554, minor 2] |
| PR | PRI | Puerto Rico | Puerto Rico | USD US Dollar [840, minor 2] |
| PS | PSE | Palestine, State of | Palestine, State of | No universal currency |
| PT | PRT | Portugal | Portugal | EUR Euro [978, minor 2] |
| PW | PLW | Palau | Palau | USD US Dollar [840, minor 2] |
| PY | PRY | Paraguay | Paraguay | PYG Guarani [600, minor 0] |
| QA | QAT | Qatar | Qatar | QAR Qatari Rial [634, minor 2] |
| RE | REU | Réunion | Réunion | EUR Euro [978, minor 2] |
| RO | ROU | Romania | Romania | RON Romanian Leu [946, minor 2] |
| RS | SRB | Serbia | Serbia | RSD Serbian Dinar [941, minor 2] |
| RU | RUS | Russian Federation | RUSSIAN FEDERATION (THE) | RUB Russian Ruble [643, minor 2] |
| RW | RWA | Rwanda | Rwanda | RWF Rwanda Franc [646, minor 0] |
| SA | SAU | Saudi Arabia | Saudi Arabia | SAR Saudi Riyal [682, minor 2] |
| SB | SLB | Solomon Islands | Solomon Islands | SBD Solomon Islands Dollar [090, minor 2] |
| SC | SYC | Seychelles | Seychelles | SCR Seychelles Rupee [690, minor 2] |
| SD | SDN | Sudan | SUDAN (THE) | SDG Sudanese Pound [938, minor 2] |
| SE | SWE | Sweden | Sweden | SEK Swedish Krona [752, minor 2] |
| SG | SGP | Singapore | Singapore | SGD Singapore Dollar [702, minor 2] |
| SH | SHN | Saint Helena, Ascension and Tristan da Cunha | Saint Helena, Ascension and Tristan da Cunha | SHP Saint Helena Pound [654, minor 2] |
| SI | SVN | Slovenia | Slovenia | EUR Euro [978, minor 2] |
| SJ | SJM | Svalbard and Jan Mayen | Svalbard and Jan Mayen | NOK Norwegian Krone [578, minor 2] |
| SK | SVK | Slovakia | Slovakia | EUR Euro [978, minor 2] |
| SL | SLE | Sierra Leone | Sierra Leone | SLE Leone [925, minor 2] |
| SM | SMR | San Marino | San Marino | EUR Euro [978, minor 2] |
| SN | SEN | Senegal | Senegal | XOF CFA Franc BCEAO [952, minor 0] |
| SO | SOM | Somalia | Somalia | SOS Somali Shilling [706, minor 2] |
| SR | SUR | Suriname | Suriname | SRD Surinam Dollar [968, minor 2] |
| SS | SSD | South Sudan | South Sudan | SSP South Sudanese Pound [728, minor 2] |
| ST | STP | Sao Tome and Principe | Sao Tome and Principe | STN Dobra [930, minor 2] |
| SV | SLV | El Salvador | El Salvador | SVC El Salvador Colon [222, minor 2]; USD US Dollar [840, minor 2] |
| SX | SXM | Sint Maarten (Dutch part) | Sint Maarten (Dutch part) | XCG Caribbean Guilder [532, minor 2] |
| SY | SYR | Syrian Arab Republic | Syrian Arab Republic | SYP Syrian Pound [760, minor 2] |
| SZ | SWZ | Eswatini | Eswatini | SZL Lilangeni [748, minor 2] |
| TC | TCA | Turks and Caicos Islands | TURKS AND CAICOS ISLANDS (THE) | USD US Dollar [840, minor 2] |
| TD | TCD | Chad | Chad | XAF CFA Franc BEAC [950, minor 0] |
| TF | ATF | French Southern Territories | FRENCH SOUTHERN TERRITORIES (THE) | EUR Euro [978, minor 2] |
| TG | TGO | Togo | Togo | XOF CFA Franc BCEAO [952, minor 0] |
| TH | THA | Thailand | Thailand | THB Baht [764, minor 2] |
| TJ | TJK | Tajikistan | Tajikistan | TJS Somoni [972, minor 2] |
| TK | TKL | Tokelau | Tokelau | NZD New Zealand Dollar [554, minor 2] |
| TL | TLS | Timor-Leste | Timor-Leste | USD US Dollar [840, minor 2] |
| TM | TKM | Turkmenistan | Turkmenistan | TMT Turkmenistan New Manat [934, minor 2] |
| TN | TUN | Tunisia | Tunisia | TND Tunisian Dinar [788, minor 3] |
| TO | TON | Tonga | Tonga | TOP Pa’anga [776, minor 2] |
| TR | TUR | Türkiye | Türkiye | TRY Turkish Lira [949, minor 2] |
| TT | TTO | Trinidad and Tobago | Trinidad and Tobago | TTD Trinidad and Tobago Dollar [780, minor 2] |
| TV | TUV | Tuvalu | Tuvalu | AUD Australian Dollar [036, minor 2] |
| TW | TWN | Taiwan, Province of China | TAIWAN (PROVINCE OF CHINA) | TWD New Taiwan Dollar [901, minor 2] |
| TZ | TZA | Tanzania, United Republic of | Tanzania, United Republic of | TZS Tanzanian Shilling [834, minor 2] |
| UA | UKR | Ukraine | Ukraine | UAH Hryvnia [980, minor 2] |
| UG | UGA | Uganda | Uganda | UGX Uganda Shilling [800, minor 0] |
| UM | UMI | United States Minor Outlying Islands | UNITED STATES MINOR OUTLYING ISLANDS (THE) | USD US Dollar [840, minor 2] |
| US | USA | United States | UNITED STATES OF AMERICA (THE) | USD US Dollar [840, minor 2] (fund excluded: USN) |
| UY | URY | Uruguay | Uruguay | UYU Peso Uruguayo [858, minor 2] (fund excluded: UYI, UYW) |
| UZ | UZB | Uzbekistan | Uzbekistan | UZS Uzbekistan Sum [860, minor 2] |
| VA | VAT | Holy See | HOLY SEE (THE) | EUR Euro [978, minor 2] |
| VC | VCT | Saint Vincent and the Grenadines | Saint Vincent and the Grenadines | XCD East Caribbean Dollar [951, minor 2] |
| VE | VEN | Venezuela, Bolivarian Republic of | VENEZUELA (BOLIVARIAN REPUBLIC OF) | VES Bolívar Soberano [928, minor 2]; VED Bolívar Soberano [926, minor 2] |
| VG | VGB | Virgin Islands, British | VIRGIN ISLANDS (BRITISH) | USD US Dollar [840, minor 2] |
| VI | VIR | Virgin Islands, U.S. | VIRGIN ISLANDS (U.S.) | USD US Dollar [840, minor 2] |
| VN | VNM | Viet Nam | Viet Nam | VND Dong [704, minor 0] |
| VU | VUT | Vanuatu | Vanuatu | VUV Vatu [548, minor 0] |
| WF | WLF | Wallis and Futuna | Wallis and Futuna | XPF CFP Franc [953, minor 0] |
| WS | WSM | Samoa | Samoa | WST Tala [882, minor 2] |
| YE | YEM | Yemen | Yemen | YER Yemeni Rial [886, minor 2] |
| YT | MYT | Mayotte | Mayotte | EUR Euro [978, minor 2] |
| ZA | ZAF | South Africa | South Africa | ZAR Rand [710, minor 2] |
| ZM | ZMB | Zambia | Zambia | ZMW Zambian Kwacha [967, minor 2] |
| ZW | ZWE | Zimbabwe | Zimbabwe | ZWG Zimbabwe Gold [924, minor 2] |

## Multiple-currency review

- **BT Bhutan:** INR (Indian Rupee), BTN (Ngultrum).
- **HT Haiti:** HTG (Gourde), USD (US Dollar).
- **LS Lesotho:** LSL (Loti), ZAR (Rand).
- **NA Namibia:** NAD (Namibia Dollar), ZAR (Rand).
- **PA Panama:** PAB (Balboa), USD (US Dollar).
- **SV El Salvador:** SVC (El Salvador Colon), USD (US Dollar).
- **VE Venezuela, Bolivarian Republic of:** VES (Bolívar Soberano), VED (Bolívar Soberano).

Do not force one currency per country. Provider checkout and payout currency support must be separately verified.

## No ordinary currency row

- **AQ Antarctica:** SIX explicitly says “No universal currency”.
- **GS South Georgia and the South Sandwich Islands:** SIX explicitly says “No universal currency”.
- **PS Palestine, State of:** SIX explicitly says “No universal currency”.

## Fund codes

Fund codes marked by SIX are excluded from ordinary payment choices. They must not be seeded as consumer currencies. Numeric codes are preserved as three-character strings; minor-unit values are preserved as listed, including N.A.

## Decision and safety

The reviewed alpha-2 crosswalk resolves the previous 31 strict-name mismatches. This document provides a full catalog-to-SIX entity reconciliation. It does **not** activate a checkout provider, establish merchant eligibility, enable any payout route, or authorize automatic country-level payment availability.

Before seeding currency references, review the multi-currency cases, no-universal-currency entries, current effective dates, and source freshness. Provider availability must be stored and verified separately for each country, provider product, payment/payout method, and settlement currency.

No database writes were made. No provider route was enabled. No coin purchase, withdrawal, or transfer behavior was changed. No upload or publish code was touched.
