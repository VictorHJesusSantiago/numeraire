# Roadmap

What is built, what is not, and what each remaining piece has to get right.

This file exists because a portfolio project that calls itself a bank should be honest about where
it stops. **Everything under "built" is implemented and tested. Everything under "not built" is not
there at all** — not stubbed, not scaffolded, not a class with a `TODO` in it. A reader can trust
the first list and plan against the second.

## Built — 1,133 tests

### Java, seventeen Maven modules, 846 tests

| module | tests | what it does |
| --- | --- | --- |
| `numeraire-common` | 53 | money as integer minor units, 34 currencies with pinned scales, CPF, CNPJ, IBAN, BIC, ABA, ULID, four holiday calendars, six day-count conventions including BUS/252 |
| `numeraire-ledger` | 27 | double-entry postings, entries that cannot be built unbalanced, an append-only book, reversals, balances by value date, roll-up by prefix, trial balance, statements |
| `numeraire-accounts` | 23 | account numbering and per-bank check-digit schemes, status with asymmetric blocking, holds that expire or do not, overdraft, available balance, authorisation with decline reasons |
| `numeraire-pix` | 82 | the rejection reasons and whether the money comes back on its own, key normalisation across five types, the end-to-end identifier, EMV tag-length-value, the BR Code, CRC-16/CCITT-FALSE, the DICT directory with ownership and portability claims resolved by silence, Pix Cobrança with its fine and daily interest, Saque and Troco with day and night limits, and scheduling with Pix Automático |
| `numeraire-boleto` | 36 | the 44-digit barcode with its mod-11 digit, the 47-digit typed line with three mod-10 digits, the due-date factor and its 2025 rollover, registration, and where a boleto can actually be paid |
| `numeraire-cards` | 137 | the network private fields as separate types — Mastercard's tag-length-value field 48 against Visa's positional 62 and 63, which no configuration flag reconciles — the field tables that carry decisions — response codes with their four dispositions, entry modes and the fallback that does not shift liability, processing codes, merchant categories and quasi-cash — PAN and Luhn, scheme detection with the Brazilian ranges checked first, the ISO 8583 field table, bitmaps, pack and unpack, chargeback reason codes, the 3-D Secure liability shift and the dispute cycle with its deadlines, and authorisation, clearing and settlement as three separate events |
| `numeraire-lending` | 56 | effective and nominal rates, Price and SAC schedules, early settlement and the interest rebate, the CET as an internal rate of return, IOF with its 365-day cap, delinquency measured from the oldest unpaid instalment, and the provisioning floor |
| `numeraire-fx` | 35 | pair conventions, two-sided quotes, spreads in basis points, cross rates, conversion across differing minor units, forward points by covered interest parity, and Herstatt settlement risk |
| `numeraire-swift` | 47 | the five-block MT structure with repeating fields, the comma-decimal amount format, MT103, MT202 and the cover payment, MT940 statements that must add up |
| `numeraire-iso20022` | 119 | nine message types as their own classes — pacs.008/002/004, camt.053/054/052, the camt.056 cancellation request and the camt.029 that answers it, and pain.001 with a control sum computed rather than accepted — the message identifier as a structure rather than a name, with version comparison and MT equivalence, an XML reader that refuses external entities, pacs.008, pacs.002 status reports, pacs.004 returns, camt.053 statements that must add up, camt.054 notifications, the external reason codes, MT translation that reports what it loses, and a schema checker that reports every violation rather than the first |
| `numeraire-spb` | 29 | the STR settlement window and its cut-off, and the Pix special return mechanism with its 80-day claim and partial recovery |
| `numeraire-sepa` | 33 | the direct debit mandate with its 36-month dormancy and pre-notification, the four sequence types, the five R-transactions with their windows, and the B2B scheme that has no refund |
| `numeraire-ach` | 46 | the NACHA 94-character record, the blocking factor, the truncated entry hash, the Standard Entry Classes and the return codes with their two windows, addenda, the three same-day windows with their per-entry limit, and Fedwire with its irrevocable settlement |
| `numeraire-treasury` | 20 | the liquidity ladder with behavioural maturity, the reserve requirement met on average, and nostro reconciliation aged by item |
| `numeraire-compliance` | 35 | name normalisation, Jaro-Winkler and token matching, sanctions screening with a tunable threshold, structuring detection over a window, and velocity rules measured against an account's own history |
| `numeraire-regulatory` | 65 | Basel III risk weights, capital and leverage ratios, the conservation buffer and its distribution quartiles, IFRS 9 expected credit loss, the liquidity coverage ratio with its asset caps and inflow cap, the net stable funding ratio with its encumbrance penalty, and operational risk capital with its marginal buckets |
| `numeraire-app` | — | the narrated demonstration that walks a Pix from QR code to trial balance |

### TypeScript, 239 tests

| package | tests | what it does |
| --- | --- | --- |
| `packages/http` + `services/bff` | 19 | a router where a literal segment beats a parameter, path parameters that cannot traverse, errors that leak nothing, and an API that checks account ownership on every request |
| `packages/kernel` | 14 | money as `bigint` minor units, the currency table, the string wire format |
| `services/webhooks` | 17 | HMAC signing with the timestamp inside the signature, constant-time comparison, multi-key verification, the jittered retry policy |
| `services/openfinance` | 56 | the Open Finance Brasil consent lifecycle, the paginated data APIs, and the FAPI profile with dynamic client registration from a directory-issued software statement |
| `services/notifications` | 19 | notifications that cannot carry a credential, security alerts that ignore every preference, and templates that escape what a payer chose |
| `services/statements` | 17 | OFX 1.0.2 as SGML rather than XML, and CSV with formula-injection guarding that does not break negative amounts |
| `services/cnab` | 93 | five banks as five types, because their nosso número check digits disagree irreconcilably — Itaú's depends on the account, Bradesco's can be the letter P, Banco do Brasil's does not exist for long convênios — fixed-width records, the CNAB 240 remittance file, verification against its own trailers, the payment return file's occurrence codes, and the cobrança return with its movement codes, rejection motives and the credited amount that is not the boleto's amount |

### JavaScript, 48 tests

| what | tests | notes |
| --- | --- | --- |
| `web-js` | 48 | the currency field as an integer wearing a mask, the Pix key field, the statement with its backwards running balance, maker-checker approval, and both pages |

## Not built

**Every item that has appeared on this list is now built**, including the residuals listed in the
previous revision: ISO 20022 schema validation, the FAPI security profile and dynamic client
registration, Pix Saque and Troco, Pix Agendado and Automático, same-day ACH, restructuring and
write-off, incremental authorisations and the card lifecycle, the MT block 5 checksum, and the
boleto payability rule.

What is genuinely absent is everything that needs infrastructure this project deliberately does not
have, and it is absent by design rather than by omission:

**No database, no broker, no network.** State lives in memory and in the objects that hold it.
There is no persistence layer, no message queue, no HTTP server bound to a port, no container and
no deployment. Nothing here dials a counterparty: the SWIFT, ISO 20022, CNAB, NACHA and Pix
messages are built, rendered, parsed and verified in process, against fixtures and against their
own trailers and check digits.

**No real cryptographic keys or certificates.** The FAPI profile checks the rules a request must
satisfy — the algorithm from the registration rather than the token, the audience, the lifetime
window, PKCE, the software statement's issuer. It does not verify a JWS signature against an HSM or
terminate a mutual-TLS connection, because both are infrastructure.

**No certification.** Passing an Open Finance Brasil conformance suite, a Pix homologation or a
card-scheme certification requires the operating environment above, plus an institution to run it.

That boundary was the brief's own constraint. It is stated here so nobody reads a green test suite
as a claim it does not make.

## The file count

The original brief asked for more than 2,000 files. **This is at 287.**

That gap is real and it will not be closed by generating files. A banking platform does genuinely
reach that number — Java's one-public-type-per-file rule takes it there once every ISO 8583 private
field, every CNAB return layout, every ISO 20022 message type and every Pix rejection reason is
modelled properly — but it arrives the way the built list above arrived: a module of eight to
twelve files at a time, each algorithm checked against something that is not itself. What would
close the gap fastest is the part that is tables rather than algorithms, and the four this file
used to name — the ISO 8583 field tables, the CNAB cobrança return layout, the ISO 20022 message
catalogue and the Pix rejection reasons — are now built, each one carrying the decision it exists to
make rather than being a list of constants. That is the pattern the rest of the distance would be
covered in, and it is worth saying that it is a real distance and not a rounding error.

The per-type modelling that would cover it has now started, on the two fronts where "one
configurable implementation" provably cannot work:

- **The card networks' private fields.** Mastercard's field 48 is tag-length-value and survives an
  unknown subelement while dying on a wrong length; Visa's field 62 is positional and does the
  opposite — it survives a wrong value and, given the wrong layout version, returns an
  authorisation code that is really part of a timestamp without raising anything at all. Two types,
  because neither parses the other.
- **The ISO 20022 catalogue.** Ten of the twenty-eight catalogued messages are now real classes
  rather than table entries, and the four added here are the ones that carry a decision the others
  cannot express: a camt.056 is a *request* and has no field capable of saying "cancelled"; the
  camt.029 answering it has five statuses of which three end nothing and one is a refusal, which is
  the branch implementations forget; a pain.001 is an instruction and not a settlement, and its
  control sum is computed from the transactions so that a tampered file fails on parse; a camt.052
  is provisional, and it keeps booked and pending entries apart rather than adding them into one
  figure that would be wrong. The tenth is pacs.009, the bank-to-bank leg, which enforces the rule
  the cover variant exists for: a cover names both underlying customers, because without them the
  correspondents are moving money for people they cannot see and screening fails at every bank in
  the chain.
- **MT translation.** Four of the eleven equivalences the catalogue declares are implemented, up
  from one: pacs.008/MT103, and now pacs.009/MT202 with its cover, camt.053/MT940 and
  camt.052/MT942. Each reports what it loses rather than logging it, and the statement translation
  refuses to return a message whose closing balance disagrees with the source's -- a statement that
  does not add up is worse than none. Seven remain: MT101, MT103RETN, MT104, MT192, MT196, MT295
  and MT900.
- **The banks' CNAB dialects.** Five banks, five check-digit algorithms that contradict each other:
  Itaú's depends on the agency and account, so one nosso número has different digits in different
  accounts; Bradesco's ignores the account entirely and produces the **letter P** about one time in
  eleven, which is why a check digit is a string here and not a number; Banco do Brasil's does not
  exist at all for a seven- or eight-digit convênio, making "does this bank use a check digit" a
  property of the contract rather than of the bank. A shared routine with parameters cannot express
  any two of those together.

What is here was written to that standard. The alternative — two thousand files of empty enums and
data holders — would hit the number and would not be a banking system.

## The standard everything here is held to

Every algorithm is checked against something that is not itself:

| what | checked against |
| --- | --- |
| money allocation | 20,000 random amounts and weights, none of which may lose a minor unit |
| the trial balance | 2,000 random entries and reversals, which must total zero in every currency |
| amortisation | 3,000 random loans, none of which may close at anything but exactly zero |
| fx conversion | 5,000 round trips through both sides of a quote, none of which may gain money |
| the CET | a flow with no fees, which must return exactly the contract rate |
| the IBAN | the check digits the ISO 13616 registry publishes for its own examples |
| the BR Code CRC | 0x29B1, the published check value for CRC-16/CCITT-FALSE |
| the Luhn check | the numbers the card networks publish, and every single-digit error on each |
| account check digits | exhaustive single-digit errors and adjacent transpositions over 2,000 accounts |
| the Brazilian calendar | Easter across four centuries, and 253/252/249 business days in 2024/25/26 |
| the boleto factor | its two documented anchors: 1000 is 3 July 2000, 9999 was 21 February 2025 |
| the CNAB file | its own trailers, the way the receiving bank checks it before processing |
| the MT940 statement | its own arithmetic: the closing balance must equal the opening plus the lines |
| the camt.053 statement | the same invariant, enforced on parse rather than trusted |
| the SEPA refund window | the scheme's own dates: 8 weeks unconditional, 13 months unauthorised |
| the NACHA file | its own control totals and the blocking factor, the way the operator checks it |
| the LCR caps | the arithmetic identity that a 40% cap on level 2 is two thirds of level 1 |
| the browser's check digits | the same CPF and CNPJ vectors the Java tests use |

And every refusal says what it refused and why.
