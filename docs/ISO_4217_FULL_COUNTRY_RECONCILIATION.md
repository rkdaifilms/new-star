# Full ISO 4217 reconciliation of New Star country catalog

**Audit date:** 2026-12-02  
**Live catalog source:** read-only SELECT from `public.country_catalog` (project `uzsusgoetrkujmofxcmb`).  
**Currency authority:** SIX Group is the ISO 4217 Maintenance Agency.  
**Snapshot inspected:** SIX-derived `unitsml/iso4217/raw/list-one.xml`, publication date 2026-09-17.

## Summary

- Country/territory catalog rows: **249**
- Entity-name matches after reviewed alpha-2 crosswalk: **242/249**
- Unmatched rows: **7**
- Entries with multiple ordinary currency rows: **6**
- Entries without an ordinary coded currency row: **10**
- Fund-code rows excluded from ordinary currency choices: **8**

## Full country and currency reference

Every ordinary non-fund currency row from the matching SIX List One entity is retained. This is reference information, not a declaration that a currency is accepted by every payment provider or available for creator payouts.

| ISO2 | ISO3 | Country catalog name | SIX List One entity | Ordinary currency row(s) |
|---|---|---|---|---|
| AD | AND | Andorra | Andorra | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| AE | ARE | United Arab Emirates | UNITED ARAB EMIRATES (THE) | UAE Dirham</CcyNm>
			<Ccy>AED UAE Dirham [784, minor 2] |
| AF | AFG | Afghanistan | Afghanistan | Afghani</CcyNm>
			<Ccy>AFN Afghani [971, minor 2] |
| AG | ATG | Antigua and Barbuda | Antigua and Barbuda | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| AI | AIA | Anguilla | Anguilla | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| AL | ALB | Albania | Albania | Lek</CcyNm>
			<Ccy>ALL Lek [008, minor 2] |
| AM | ARM | Armenia | Armenia | Armenian Dram</CcyNm>
			<Ccy>AMD Armenian Dram [051, minor 2] |
| AO | AGO | Angola | Angola | Kwanza</CcyNm>
			<Ccy>AOA Kwanza [973, minor 2] |
| AQ | ATA | Antarctica | Antarctica | No universal currency |
| AR | ARG | Argentina | Argentina | Argentine Peso</CcyNm>
			<Ccy>ARS Argentine Peso [032, minor 2] |
| AS | ASM | American Samoa | American Samoa | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| AT | AUT | Austria | Austria | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| AU | AUS | Australia | Australia | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| AW | ABW | Aruba | Aruba | Aruban Florin</CcyNm>
			<Ccy>AWG Aruban Florin [533, minor 2] |
| AX | ALA | Åland Islands | Åland Islands | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| AZ | AZE | Azerbaijan | Azerbaijan | Azerbaijan Manat</CcyNm>
			<Ccy>AZN Azerbaijan Manat [944, minor 2] |
| BA | BIH | Bosnia and Herzegovina | Bosnia and Herzegovina | Convertible Mark</CcyNm>
			<Ccy>BAM Convertible Mark [977, minor 2] |
| BB | BRB | Barbados | Barbados | Barbados Dollar</CcyNm>
			<Ccy>BBD Barbados Dollar [052, minor 2] |
| BD | BGD | Bangladesh | Bangladesh | Taka</CcyNm>
			<Ccy>BDT Taka [050, minor 2] |
| BE | BEL | Belgium | Belgium | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| BF | BFA | Burkina Faso | Burkina Faso | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| BG | BGR | Bulgaria | Bulgaria | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| BH | BHR | Bahrain | Bahrain | Bahraini Dinar</CcyNm>
			<Ccy>BHD Bahraini Dinar [048, minor 3] |
| BI | BDI | Burundi | Burundi | Burundi Franc</CcyNm>
			<Ccy>BIF Burundi Franc [108, minor 0] |
| BJ | BEN | Benin | Benin | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| BL | BLM | Saint Barthélemy | Saint Barthélemy | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| BM | BMU | Bermuda | Bermuda | Bermudian Dollar</CcyNm>
			<Ccy>BMD Bermudian Dollar [060, minor 2] |
| BN | BRN | Brunei Darussalam | Brunei Darussalam | Brunei Dollar</CcyNm>
			<Ccy>BND Brunei Dollar [096, minor 2] |
| BO | BOL | Bolivia, Plurinational State of | Bolivia, Plurinational State of | No ordinary coded currency |
| BQ | BES | Bonaire, Sint Eustatius and Saba | Bonaire, Sint Eustatius and Saba | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| BR | BRA | Brazil | Brazil | Brazilian Real</CcyNm>
			<Ccy>BRL Brazilian Real [986, minor 2] |
| BS | BHS | Bahamas | BAHAMAS (THE) | Bahamian Dollar</CcyNm>
			<Ccy>BSD Bahamian Dollar [044, minor 2] |
| BT | BTN | Bhutan | Bhutan | Indian Rupee</CcyNm>
			<Ccy>INR Indian Rupee [356, minor 2]; Ngultrum</CcyNm>
			<Ccy>BTN Ngultrum [064, minor 2] |
| BV | BVT | Bouvet Island | Bouvet Island | Norwegian Krone</CcyNm>
			<Ccy>NOK Norwegian Krone [578, minor 2] |
| BW | BWA | Botswana | Botswana | Pula</CcyNm>
			<Ccy>BWP Pula [072, minor 2] |
| BY | BLR | Belarus | Belarus | Belarusian Ruble</CcyNm>
			<Ccy>BYN Belarusian Ruble [933, minor 2] |
| BZ | BLZ | Belize | Belize | Belize Dollar</CcyNm>
			<Ccy>BZD Belize Dollar [084, minor 2] |
| CA | CAN | Canada | Canada | Canadian Dollar</CcyNm>
			<Ccy>CAD Canadian Dollar [124, minor 2] |
| CC | CCK | Cocos (Keeling) Islands | COCOS (KEELING) ISLANDS (THE) | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| CD | COD | Congo, Democratic Republic of the | CONGO (THE DEMOCRATIC REPUBLIC OF THE) | Congolese Franc</CcyNm>
			<Ccy>CDF Congolese Franc [976, minor 2] |
| CF | CAF | Central African Republic | CENTRAL AFRICAN REPUBLIC (THE) | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| CG | COG | Congo | CONGO (THE) | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| CH | CHE | Switzerland | Switzerland | Swiss Franc</CcyNm>
			<Ccy>CHF Swiss Franc [756, minor 2] (fund excluded: WIR Euro</CcyNm>
			<Ccy>CHE, WIR Franc</CcyNm>
			<Ccy>CHW) |
| CI | CIV | Côte d'Ivoire | Côte d'Ivoire | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| CK | COK | Cook Islands | COOK ISLANDS (THE) | New Zealand Dollar</CcyNm>
			<Ccy>NZD New Zealand Dollar [554, minor 2] |
| CL | CHL | Chile | Chile | Chilean Peso</CcyNm>
			<Ccy>CLP Chilean Peso [152, minor 0] (fund excluded: Unidad de Fomento</CcyNm>
			<Ccy>CLF) |
| CM | CMR | Cameroon | Cameroon | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| CN | CHN | China | China | Yuan Renminbi</CcyNm>
			<Ccy>CNY Yuan Renminbi [156, minor 2] |
| CO | COL | Colombia | Colombia | Colombian Peso</CcyNm>
			<Ccy>COP Colombian Peso [170, minor 2] (fund excluded: Unidad de Valor Real</CcyNm>
			<Ccy>COU) |
| CR | CRI | Costa Rica | Costa Rica | Costa Rican Colon</CcyNm>
			<Ccy>CRC Costa Rican Colon [188, minor 2] |
| CU | CUB | Cuba | Cuba | Cuban Peso</CcyNm>
			<Ccy>CUP Cuban Peso [192, minor 2] |
| CV | CPV | Cabo Verde | Cabo Verde | Cabo Verde Escudo</CcyNm>
			<Ccy>CVE Cabo Verde Escudo [132, minor 2] |
| CW | CUW | Curaçao | Curaçao | Caribbean Guilder</CcyNm>
			<Ccy>XCG Caribbean Guilder [532, minor 2] |
| CX | CXR | Christmas Island | Christmas Island | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| CY | CYP | Cyprus | Cyprus | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| CZ | CZE | Czechia | Czechia | Czech Koruna</CcyNm>
			<Ccy>CZK Czech Koruna [203, minor 2] |
| DE | DEU | Germany | Germany | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| DJ | DJI | Djibouti | Djibouti | Djibouti Franc</CcyNm>
			<Ccy>DJF Djibouti Franc [262, minor 0] |
| DK | DNK | Denmark | Denmark | Danish Krone</CcyNm>
			<Ccy>DKK Danish Krone [208, minor 2] |
| DM | DMA | Dominica | Dominica | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| DO | DOM | Dominican Republic | DOMINICAN REPUBLIC (THE) | Dominican Peso</CcyNm>
			<Ccy>DOP Dominican Peso [214, minor 2] |
| DZ | DZA | Algeria | Algeria | Algerian Dinar</CcyNm>
			<Ccy>DZD Algerian Dinar [012, minor 2] |
| EC | ECU | Ecuador | Ecuador | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| EE | EST | Estonia | Estonia | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| EG | EGY | Egypt | Egypt | Egyptian Pound</CcyNm>
			<Ccy>EGP Egyptian Pound [818, minor 2] |
| EH | ESH | Western Sahara | Western Sahara | Moroccan Dirham</CcyNm>
			<Ccy>MAD Moroccan Dirham [504, minor 2] |
| ER | ERI | Eritrea | Eritrea | Nakfa</CcyNm>
			<Ccy>ERN Nakfa [232, minor 2] |
| ES | ESP | Spain | Spain | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| ET | ETH | Ethiopia | Ethiopia | Ethiopian Birr</CcyNm>
			<Ccy>ETB Ethiopian Birr [230, minor 2] |
| FI | FIN | Finland | Finland | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| FJ | FJI | Fiji | Fiji | Fiji Dollar</CcyNm>
			<Ccy>FJD Fiji Dollar [242, minor 2] |
| FK | FLK | Falkland Islands (Malvinas) | FALKLAND ISLANDS (THE) [MALVINAS] | Falkland Islands Pound</CcyNm>
			<Ccy>FKP Falkland Islands Pound [238, minor 2] |
| FM | FSM | Micronesia, Federated States of | Micronesia, Federated States of | No ordinary coded currency |
| FO | FRO | Faroe Islands | FAROE ISLANDS (THE) | Danish Krone</CcyNm>
			<Ccy>DKK Danish Krone [208, minor 2] |
| FR | FRA | France | France | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| GA | GAB | Gabon | Gabon | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| GB | GBR | United Kingdom | UNITED KINGDOM OF GREAT BRITAIN AND NORTHERN IRELAND (THE) | Pound Sterling</CcyNm>
			<Ccy>GBP Pound Sterling [826, minor 2] |
| GD | GRD | Grenada | Grenada | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| GE | GEO | Georgia | Georgia | Lari</CcyNm>
			<Ccy>GEL Lari [981, minor 2] |
| GF | GUF | French Guiana | French Guiana | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| GG | GGY | Guernsey | Guernsey | Pound Sterling</CcyNm>
			<Ccy>GBP Pound Sterling [826, minor 2] |
| GH | GHA | Ghana | Ghana | Ghana Cedi</CcyNm>
			<Ccy>GHS Ghana Cedi [936, minor 2] |
| GI | GIB | Gibraltar | Gibraltar | Gibraltar Pound</CcyNm>
			<Ccy>GIP Gibraltar Pound [292, minor 2] |
| GL | GRL | Greenland | Greenland | Danish Krone</CcyNm>
			<Ccy>DKK Danish Krone [208, minor 2] |
| GM | GMB | Gambia | GAMBIA (THE) | Dalasi</CcyNm>
			<Ccy>GMD Dalasi [270, minor 2] |
| GN | GIN | Guinea | Guinea | Guinean Franc</CcyNm>
			<Ccy>GNF Guinean Franc [324, minor 0] |
| GP | GLP | Guadeloupe | Guadeloupe | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| GQ | GNQ | Equatorial Guinea | Equatorial Guinea | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| GR | GRC | Greece | Greece | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| GS | SGS | South Georgia and the South Sandwich Islands | South Georgia and the South Sandwich Islands | No universal currency |
| GT | GTM | Guatemala | Guatemala | Quetzal</CcyNm>
			<Ccy>GTQ Quetzal [320, minor 2] |
| GU | GUM | Guam | Guam | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| GW | GNB | Guinea-Bissau | Guinea-Bissau | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| GY | GUY | Guyana | Guyana | Guyana Dollar</CcyNm>
			<Ccy>GYD Guyana Dollar [328, minor 2] |
| HK | HKG | Hong Kong | Hong Kong | Hong Kong Dollar</CcyNm>
			<Ccy>HKD Hong Kong Dollar [344, minor 2] |
| HM | HMD | Heard Island and McDonald Islands | Heard Island and McDonald Islands | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| HN | HND | Honduras | Honduras | Lempira</CcyNm>
			<Ccy>HNL Lempira [340, minor 2] |
| HR | HRV | Croatia | Croatia | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| HT | HTI | Haiti | Haiti | Gourde</CcyNm>
			<Ccy>HTG Gourde [332, minor 2]; US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| HU | HUN | Hungary | Hungary | Forint</CcyNm>
			<Ccy>HUF Forint [348, minor 2] |
| ID | IDN | Indonesia | Indonesia | Rupiah</CcyNm>
			<Ccy>IDR Rupiah [360, minor 2] |
| IE | IRL | Ireland | Ireland | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| IL | ISR | Israel | Israel | New Israeli Sheqel</CcyNm>
			<Ccy>ILS New Israeli Sheqel [376, minor 2] |
| IM | IMN | Isle of Man | Isle of Man | Pound Sterling</CcyNm>
			<Ccy>GBP Pound Sterling [826, minor 2] |
| IN | IND | India | India | Indian Rupee</CcyNm>
			<Ccy>INR Indian Rupee [356, minor 2] |
| IO | IOT | British Indian Ocean Territory | BRITISH INDIAN OCEAN TERRITORY (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| IQ | IRQ | Iraq | Iraq | Iraqi Dinar</CcyNm>
			<Ccy>IQD Iraqi Dinar [368, minor 3] |
| IR | IRN | Iran, Islamic Republic of | Iran, Islamic Republic of | No ordinary coded currency |
| IS | ISL | Iceland | Iceland | Iceland Krona</CcyNm>
			<Ccy>ISK Iceland Krona [352, minor 0] |
| IT | ITA | Italy | Italy | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| JE | JEY | Jersey | Jersey | Pound Sterling</CcyNm>
			<Ccy>GBP Pound Sterling [826, minor 2] |
| JM | JAM | Jamaica | Jamaica | Jamaican Dollar</CcyNm>
			<Ccy>JMD Jamaican Dollar [388, minor 2] |
| JO | JOR | Jordan | Jordan | Jordanian Dinar</CcyNm>
			<Ccy>JOD Jordanian Dinar [400, minor 3] |
| JP | JPN | Japan | Japan | Yen</CcyNm>
			<Ccy>JPY Yen [392, minor 0] |
| KE | KEN | Kenya | Kenya | Kenyan Shilling</CcyNm>
			<Ccy>KES Kenyan Shilling [404, minor 2] |
| KG | KGZ | Kyrgyzstan | Kyrgyzstan | Som</CcyNm>
			<Ccy>KGS Som [417, minor 2] |
| KH | KHM | Cambodia | Cambodia | Riel</CcyNm>
			<Ccy>KHR Riel [116, minor 2] |
| KI | KIR | Kiribati | Kiribati | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| KM | COM | Comoros | COMOROS (THE) | Comorian Franc </CcyNm>
			<Ccy>KMF Comorian Franc [174, minor 0] |
| KN | KNA | Saint Kitts and Nevis | Saint Kitts and Nevis | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| KP | PRK | Korea, Democratic People's Republic of | KOREA (THE DEMOCRATIC PEOPLE’S REPUBLIC OF) | North Korean Won</CcyNm>
			<Ccy>KPW North Korean Won [408, minor 2] |
| KR | KOR | Korea, Republic of | KOREA (THE REPUBLIC OF) | Won</CcyNm>
			<Ccy>KRW Won [410, minor 0] |
| KW | KWT | Kuwait | Kuwait | Kuwaiti Dinar</CcyNm>
			<Ccy>KWD Kuwaiti Dinar [414, minor 3] |
| KY | CYM | Cayman Islands | CAYMAN ISLANDS (THE) | Cayman Islands Dollar</CcyNm>
			<Ccy>KYD Cayman Islands Dollar [136, minor 2] |
| KZ | KAZ | Kazakhstan | Kazakhstan | Tenge</CcyNm>
			<Ccy>KZT Tenge [398, minor 2] |
| LA | LAO | Lao People's Democratic Republic | LAO PEOPLE’S DEMOCRATIC REPUBLIC (THE) | Lao Kip</CcyNm>
			<Ccy>LAK Lao Kip [418, minor 2] |
| LB | LBN | Lebanon | Lebanon | Lebanese Pound</CcyNm>
			<Ccy>LBP Lebanese Pound [422, minor 2] |
| LC | LCA | Saint Lucia | Saint Lucia | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| LI | LIE | Liechtenstein | Liechtenstein | Swiss Franc</CcyNm>
			<Ccy>CHF Swiss Franc [756, minor 2] |
| LK | LKA | Sri Lanka | Sri Lanka | Sri Lanka Rupee</CcyNm>
			<Ccy>LKR Sri Lanka Rupee [144, minor 2] |
| LR | LBR | Liberia | Liberia | Liberian Dollar</CcyNm>
			<Ccy>LRD Liberian Dollar [430, minor 2] |
| LS | LSO | Lesotho | Lesotho | Loti</CcyNm>
			<Ccy>LSL Loti [426, minor 2]; Rand</CcyNm>
			<Ccy>ZAR Rand [710, minor 2] |
| LT | LTU | Lithuania | Lithuania | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| LU | LUX | Luxembourg | Luxembourg | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| LV | LVA | Latvia | Latvia | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| LY | LBY | Libya | Libya | Libyan Dinar</CcyNm>
			<Ccy>LYD Libyan Dinar [434, minor 3] |
| MA | MAR | Morocco | Morocco | Moroccan Dirham</CcyNm>
			<Ccy>MAD Moroccan Dirham [504, minor 2] |
| MC | MCO | Monaco | Monaco | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| MD | MDA | Moldova, Republic of | MOLDOVA (THE REPUBLIC OF) | Moldovan Leu</CcyNm>
			<Ccy>MDL Moldovan Leu [498, minor 2] |
| ME | MNE | Montenegro | Montenegro | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| MF | MAF | Saint Martin (French part) | Saint Martin (French part) | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| MG | MDG | Madagascar | Madagascar | Malagasy Ariary</CcyNm>
			<Ccy>MGA Malagasy Ariary [969, minor 2] |
| MH | MHL | Marshall Islands | MARSHALL ISLANDS (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| MK | MKD | North Macedonia | North Macedonia | Denar</CcyNm>
			<Ccy>MKD Denar [807, minor 2] |
| ML | MLI | Mali | Mali | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| MM | MMR | Myanmar | Myanmar | Kyat</CcyNm>
			<Ccy>MMK Kyat [104, minor 2] |
| MN | MNG | Mongolia | Mongolia | Tugrik</CcyNm>
			<Ccy>MNT Tugrik [496, minor 2] |
| MO | MAC | Macao | Macao | Pataca</CcyNm>
			<Ccy>MOP Pataca [446, minor 2] |
| MP | MNP | Northern Mariana Islands | NORTHERN MARIANA ISLANDS (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| MQ | MTQ | Martinique | Martinique | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| MR | MRT | Mauritania | Mauritania | Ouguiya</CcyNm>
			<Ccy>MRU Ouguiya [929, minor 2] |
| MS | MSR | Montserrat | Montserrat | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| MT | MLT | Malta | Malta | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| MU | MUS | Mauritius | Mauritius | Mauritius Rupee</CcyNm>
			<Ccy>MUR Mauritius Rupee [480, minor 2] |
| MV | MDV | Maldives | Maldives | Rufiyaa</CcyNm>
			<Ccy>MVR Rufiyaa [462, minor 2] |
| MW | MWI | Malawi | Malawi | Malawi Kwacha</CcyNm>
			<Ccy>MWK Malawi Kwacha [454, minor 2] |
| MX | MEX | Mexico | Mexico | Mexican Peso</CcyNm>
			<Ccy>MXN Mexican Peso [484, minor 2] (fund excluded: Mexican Unidad de Inversion (UDI)</CcyNm>
			<Ccy>MXV) |
| MY | MYS | Malaysia | Malaysia | Malaysian Ringgit</CcyNm>
			<Ccy>MYR Malaysian Ringgit [458, minor 2] |
| MZ | MOZ | Mozambique | Mozambique | Mozambique Metical</CcyNm>
			<Ccy>MZN Mozambique Metical [943, minor 2] |
| NA | NAM | Namibia | Namibia | Namibia Dollar</CcyNm>
			<Ccy>NAD Namibia Dollar [516, minor 2]; Rand</CcyNm>
			<Ccy>ZAR Rand [710, minor 2] |
| NC | NCL | New Caledonia | New Caledonia | CFP Franc</CcyNm>
			<Ccy>XPF CFP Franc [953, minor 0] |
| NE | NER | Niger | NIGER (THE) | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| NF | NFK | Norfolk Island | Norfolk Island | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| NG | NGA | Nigeria | Nigeria | Naira</CcyNm>
			<Ccy>NGN Naira [566, minor 2] |
| NI | NIC | Nicaragua | Nicaragua | Cordoba Oro</CcyNm>
			<Ccy>NIO Cordoba Oro [558, minor 2] |
| NL | NLD | Netherlands | NETHERLANDS (THE) | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| NO | NOR | Norway | Norway | Norwegian Krone</CcyNm>
			<Ccy>NOK Norwegian Krone [578, minor 2] |
| NP | NPL | Nepal | Nepal | Nepalese Rupee</CcyNm>
			<Ccy>NPR Nepalese Rupee [524, minor 2] |
| NR | NRU | Nauru | Nauru | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| NU | NIU | Niue | Niue | New Zealand Dollar</CcyNm>
			<Ccy>NZD New Zealand Dollar [554, minor 2] |
| NZ | NZL | New Zealand | New Zealand | New Zealand Dollar</CcyNm>
			<Ccy>NZD New Zealand Dollar [554, minor 2] |
| OM | OMN | Oman | Oman | Rial Omani</CcyNm>
			<Ccy>OMR Rial Omani [512, minor 3] |
| PA | PAN | Panama | Panama | Balboa</CcyNm>
			<Ccy>PAB Balboa [590, minor 2]; US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| PE | PER | Peru | Peru | Sol</CcyNm>
			<Ccy>PEN Sol [604, minor 2] |
| PF | PYF | French Polynesia | French Polynesia | CFP Franc</CcyNm>
			<Ccy>XPF CFP Franc [953, minor 0] |
| PG | PNG | Papua New Guinea | Papua New Guinea | Kina</CcyNm>
			<Ccy>PGK Kina [598, minor 2] |
| PH | PHL | Philippines | PHILIPPINES (THE) | Philippine Peso</CcyNm>
			<Ccy>PHP Philippine Peso [608, minor 2] |
| PK | PAK | Pakistan | Pakistan | Pakistan Rupee</CcyNm>
			<Ccy>PKR Pakistan Rupee [586, minor 2] |
| PL | POL | Poland | Poland | Zloty</CcyNm>
			<Ccy>PLN Zloty [985, minor 2] |
| PM | SPM | Saint Pierre and Miquelon | Saint Pierre and Miquelon | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| PN | PCN | Pitcairn | Pitcairn | New Zealand Dollar</CcyNm>
			<Ccy>NZD New Zealand Dollar [554, minor 2] |
| PR | PRI | Puerto Rico | Puerto Rico | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| PS | PSE | Palestine, State of | Palestine, State of | No universal currency |
| PT | PRT | Portugal | Portugal | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| PW | PLW | Palau | Palau | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| PY | PRY | Paraguay | Paraguay | Guarani</CcyNm>
			<Ccy>PYG Guarani [600, minor 0] |
| QA | QAT | Qatar | Qatar | Qatari Rial</CcyNm>
			<Ccy>QAR Qatari Rial [634, minor 2] |
| RE | REU | Réunion | Réunion | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| RO | ROU | Romania | Romania | Romanian Leu</CcyNm>
			<Ccy>RON Romanian Leu [946, minor 2] |
| RS | SRB | Serbia | Serbia | Serbian Dinar</CcyNm>
			<Ccy>RSD Serbian Dinar [941, minor 2] |
| RU | RUS | Russian Federation | RUSSIAN FEDERATION (THE) | Russian Ruble</CcyNm>
			<Ccy>RUB Russian Ruble [643, minor 2] |
| RW | RWA | Rwanda | Rwanda | Rwanda Franc</CcyNm>
			<Ccy>RWF Rwanda Franc [646, minor 0] |
| SA | SAU | Saudi Arabia | Saudi Arabia | Saudi Riyal</CcyNm>
			<Ccy>SAR Saudi Riyal [682, minor 2] |
| SB | SLB | Solomon Islands | Solomon Islands | Solomon Islands Dollar</CcyNm>
			<Ccy>SBD Solomon Islands Dollar [090, minor 2] |
| SC | SYC | Seychelles | Seychelles | Seychelles Rupee</CcyNm>
			<Ccy>SCR Seychelles Rupee [690, minor 2] |
| SD | SDN | Sudan | SUDAN (THE) | Sudanese Pound</CcyNm>
			<Ccy>SDG Sudanese Pound [938, minor 2] |
| SE | SWE | Sweden | Sweden | Swedish Krona</CcyNm>
			<Ccy>SEK Swedish Krona [752, minor 2] |
| SG | SGP | Singapore | Singapore | Singapore Dollar</CcyNm>
			<Ccy>SGD Singapore Dollar [702, minor 2] |
| SH | SHN | Saint Helena, Ascension and Tristan da Cunha | Saint Helena, Ascension and Tristan da Cunha | Saint Helena Pound</CcyNm>
			<Ccy>SHP Saint Helena Pound [654, minor 2] |
| SI | SVN | Slovenia | Slovenia | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| SJ | SJM | Svalbard and Jan Mayen | Svalbard and Jan Mayen | Norwegian Krone</CcyNm>
			<Ccy>NOK Norwegian Krone [578, minor 2] |
| SK | SVK | Slovakia | Slovakia | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| SL | SLE | Sierra Leone | Sierra Leone | Leone</CcyNm>
			<Ccy>SLE Leone [925, minor 2] |
| SM | SMR | San Marino | San Marino | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| SN | SEN | Senegal | Senegal | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| SO | SOM | Somalia | Somalia | Somali Shilling</CcyNm>
			<Ccy>SOS Somali Shilling [706, minor 2] |
| SR | SUR | Suriname | Suriname | Surinam Dollar</CcyNm>
			<Ccy>SRD Surinam Dollar [968, minor 2] |
| SS | SSD | South Sudan | South Sudan | South Sudanese Pound</CcyNm>
			<Ccy>SSP South Sudanese Pound [728, minor 2] |
| ST | STP | Sao Tome and Principe | Sao Tome and Principe | Dobra</CcyNm>
			<Ccy>STN Dobra [930, minor 2] |
| SV | SLV | El Salvador | El Salvador | El Salvador Colon</CcyNm>
			<Ccy>SVC El Salvador Colon [222, minor 2]; US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| SX | SXM | Sint Maarten (Dutch part) | Sint Maarten (Dutch part) | Caribbean Guilder</CcyNm>
			<Ccy>XCG Caribbean Guilder [532, minor 2] |
| SY | SYR | Syrian Arab Republic | Syrian Arab Republic | Syrian Pound</CcyNm>
			<Ccy>SYP Syrian Pound [760, minor 2] |
| SZ | SWZ | Eswatini | Eswatini | Lilangeni</CcyNm>
			<Ccy>SZL Lilangeni [748, minor 2] |
| TC | TCA | Turks and Caicos Islands | TURKS AND CAICOS ISLANDS (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| TD | TCD | Chad | Chad | CFA Franc BEAC</CcyNm>
			<Ccy>XAF CFA Franc BEAC [950, minor 0] |
| TF | ATF | French Southern Territories | FRENCH SOUTHERN TERRITORIES (THE) | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| TG | TGO | Togo | Togo | CFA Franc BCEAO</CcyNm>
			<Ccy>XOF CFA Franc BCEAO [952, minor 0] |
| TH | THA | Thailand | Thailand | Baht</CcyNm>
			<Ccy>THB Baht [764, minor 2] |
| TJ | TJK | Tajikistan | Tajikistan | Somoni</CcyNm>
			<Ccy>TJS Somoni [972, minor 2] |
| TK | TKL | Tokelau | Tokelau | New Zealand Dollar</CcyNm>
			<Ccy>NZD New Zealand Dollar [554, minor 2] |
| TL | TLS | Timor-Leste | Timor-Leste | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| TM | TKM | Turkmenistan | Turkmenistan | Turkmenistan New Manat</CcyNm>
			<Ccy>TMT Turkmenistan New Manat [934, minor 2] |
| TN | TUN | Tunisia | Tunisia | Tunisian Dinar</CcyNm>
			<Ccy>TND Tunisian Dinar [788, minor 3] |
| TO | TON | Tonga | Tonga | Pa’anga</CcyNm>
			<Ccy>TOP Pa’anga [776, minor 2] |
| TR | TUR | Türkiye | Türkiye | Turkish Lira</CcyNm>
			<Ccy>TRY Turkish Lira [949, minor 2] |
| TT | TTO | Trinidad and Tobago | Trinidad and Tobago | Trinidad and Tobago Dollar</CcyNm>
			<Ccy>TTD Trinidad and Tobago Dollar [780, minor 2] |
| TV | TUV | Tuvalu | Tuvalu | Australian Dollar</CcyNm>
			<Ccy>AUD Australian Dollar [036, minor 2] |
| TW | TWN | Taiwan, Province of China | Taiwan, Province of China | No ordinary coded currency |
| TZ | TZA | Tanzania, United Republic of | Tanzania, United Republic of | Tanzanian Shilling</CcyNm>
			<Ccy>TZS Tanzanian Shilling [834, minor 2] |
| UA | UKR | Ukraine | Ukraine | Hryvnia</CcyNm>
			<Ccy>UAH Hryvnia [980, minor 2] |
| UG | UGA | Uganda | Uganda | Uganda Shilling</CcyNm>
			<Ccy>UGX Uganda Shilling [800, minor 0] |
| UM | UMI | United States Minor Outlying Islands | UNITED STATES MINOR OUTLYING ISLANDS (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] |
| US | USA | United States | UNITED STATES OF AMERICA (THE) | US Dollar</CcyNm>
			<Ccy>USD US Dollar [840, minor 2] (fund excluded: US Dollar (Next day)</CcyNm>
			<Ccy>USN) |
| UY | URY | Uruguay | Uruguay | Peso Uruguayo</CcyNm>
			<Ccy>UYU Peso Uruguayo [858, minor 2] (fund excluded: Uruguay Peso en Unidades Indexadas (UI)</CcyNm>
			<Ccy>UYI, Unidad Previsional</CcyNm>
			<Ccy>UYW) |
| UZ | UZB | Uzbekistan | Uzbekistan | Uzbekistan Sum</CcyNm>
			<Ccy>UZS Uzbekistan Sum [860, minor 2] |
| VA | VAT | Holy See | HOLY SEE (THE) | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| VC | VCT | Saint Vincent and the Grenadines | Saint Vincent and the Grenadines | East Caribbean Dollar</CcyNm>
			<Ccy>XCD East Caribbean Dollar [951, minor 2] |
| VE | VEN | Venezuela, Bolivarian Republic of | Venezuela, Bolivarian Republic of | No ordinary coded currency |
| VG | VGB | Virgin Islands, British | Virgin Islands, British | No ordinary coded currency |
| VI | VIR | Virgin Islands, U.S. | Virgin Islands, U.S. | No ordinary coded currency |
| VN | VNM | Viet Nam | Viet Nam | Dong</CcyNm>
			<Ccy>VND Dong [704, minor 0] |
| VU | VUT | Vanuatu | Vanuatu | Vatu</CcyNm>
			<Ccy>VUV Vatu [548, minor 0] |
| WF | WLF | Wallis and Futuna | Wallis and Futuna | CFP Franc</CcyNm>
			<Ccy>XPF CFP Franc [953, minor 0] |
| WS | WSM | Samoa | Samoa | Tala</CcyNm>
			<Ccy>WST Tala [882, minor 2] |
| YE | YEM | Yemen | Yemen | Yemeni Rial</CcyNm>
			<Ccy>YER Yemeni Rial [886, minor 2] |
| YT | MYT | Mayotte | Mayotte | Euro</CcyNm>
			<Ccy>EUR Euro [978, minor 2] |
| ZA | ZAF | South Africa | South Africa | Rand</CcyNm>
			<Ccy>ZAR Rand [710, minor 2] |
| ZM | ZMB | Zambia | Zambia | Zambian Kwacha</CcyNm>
			<Ccy>ZMW Zambian Kwacha [967, minor 2] |
| ZW | ZWE | Zimbabwe | Zimbabwe | Zimbabwe Gold</CcyNm>
			<Ccy>ZWG Zimbabwe Gold [924, minor 2] |

## Multiple-currency review

- **BT Bhutan:** Indian Rupee</CcyNm>
			<Ccy>INR (Indian Rupee), Ngultrum</CcyNm>
			<Ccy>BTN (Ngultrum).
- **HT Haiti:** Gourde</CcyNm>
			<Ccy>HTG (Gourde), US Dollar</CcyNm>
			<Ccy>USD (US Dollar).
- **LS Lesotho:** Loti</CcyNm>
			<Ccy>LSL (Loti), Rand</CcyNm>
			<Ccy>ZAR (Rand).
- **NA Namibia:** Namibia Dollar</CcyNm>
			<Ccy>NAD (Namibia Dollar), Rand</CcyNm>
			<Ccy>ZAR (Rand).
- **PA Panama:** Balboa</CcyNm>
			<Ccy>PAB (Balboa), US Dollar</CcyNm>
			<Ccy>USD (US Dollar).
- **SV El Salvador:** El Salvador Colon</CcyNm>
			<Ccy>SVC (El Salvador Colon), US Dollar</CcyNm>
			<Ccy>USD (US Dollar).

Do not force one currency per country. Provider checkout and payout currency support must be separately verified.

## No ordinary currency row

- **AQ Antarctica:** SIX explicitly says “No universal currency”.
- **BO Bolivia, Plurinational State of:** No ordinary coded currency row matched in this snapshot.
- **FM Micronesia, Federated States of:** No ordinary coded currency row matched in this snapshot.
- **GS South Georgia and the South Sandwich Islands:** SIX explicitly says “No universal currency”.
- **IR Iran, Islamic Republic of:** No ordinary coded currency row matched in this snapshot.
- **PS Palestine, State of:** SIX explicitly says “No universal currency”.
- **TW Taiwan, Province of China:** No ordinary coded currency row matched in this snapshot.
- **VE Venezuela, Bolivarian Republic of:** No ordinary coded currency row matched in this snapshot.
- **VG Virgin Islands, British:** No ordinary coded currency row matched in this snapshot.
- **VI Virgin Islands, U.S.:** No ordinary coded currency row matched in this snapshot.

## Fund codes

Fund codes marked by SIX are excluded from ordinary payment choices. They must not be seeded as consumer currencies. Numeric codes are preserved as three-character strings; minor-unit values are preserved as listed, including N.A.

## Decision and safety

The reviewed alpha-2 crosswalk resolves the previous 31 strict-name mismatches. This document provides a full catalog-to-SIX entity reconciliation. It does **not** activate a checkout provider, establish merchant eligibility, enable any payout route, or authorize automatic country-level payment availability.

Before seeding currency references, review the multi-currency cases, no-universal-currency entries, current effective dates, and source freshness. Provider availability must be stored and verified separately for each country, provider product, payment/payout method, and settlement currency.

No database writes were made. No provider route was enabled. No coin purchase, withdrawal, or transfer behavior was changed. No upload or publish code was touched.
