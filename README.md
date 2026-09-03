# numeraire

A core banking platform built from nothing: a double-entry ledger, Brazilian and international
payment rails, and the arithmetic underneath both. Java, TypeScript and JavaScript.

*Numéraire* is the economist's word for the unit every other value is expressed in. It is what a
ledger is for.

**No framework and no infrastructure.** No Spring, no ORM, no database, no message broker, no
container, no bundler. The money type, the identifiers, the check digits, the holiday calendar, the
day-count conventions, the ledger, the CRC, the EMV encoder, the ISO 8583 codec, the XML reader and
the currency field are all in this repository, because they are the thing being built. It needs a
JDK, Node, and nothing else.

```
$ java -jar core-java/numeraire-app/target/numeraire.jar demo

== 5. onde o sistema recusa ==================================================
   um hotel bloqueia 2000.00 BRL no cartao de Ana
   saldo 2461.50 BRL, disponivel 961.50 BRL
   Pix de 1200.00 BRL: refused: FUNDS_ON_HOLD (961.50 BRL available)
      codigo 51 ao terminal, mensagem "saldo comprometido por bloqueio" a Ana
   Pix de 9000.00 BRL: refused: INSUFFICIENT_FUNDS (961.50 BRL available)
      o mesmo 51 no trilho, motivo interno diferente
```

Those two lines are most of what this project is about. The rails have one response code for both
refusals, and the customer is owed two different explanations — money that exists and is spoken for
is not the same as money that is not there.

## Running it

```bash
# Java -- 843 tests across eighteen modules
mvn -o test
mvn -o package -DskipTests
java -jar core-java/numeraire-app/target/numeraire.jar demo

# TypeScript -- 235 tests, on Node's own type stripping, with no build step
cd services-ts
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# JavaScript -- 48 tests, and the two pages
cd web-js
node --test "tests/*.test.js"
open index.html
```

Java 21 or later, Node 22.6 or later. No network access is needed beyond the JUnit artifact, and
the browser page opens straight from the filesystem: it is `<script type="module">` and the files in
`src/`.

## Everything is checked against something that is not itself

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

The property tests matter more than the examples. Truncation-based money allocation passes a 3:7
example by accident often enough that one case proves very little; twenty thousand random ones
prove the invariant.

## What is here

### Money, and why it is a long

`Money` is a whole number of minor units and a currency, never a `double` and never a `BigDecimal`.
Not for the familiar 0.1 argument — the practical failure is subtler than a visibly wrong total.
Errors of 10⁻¹⁶ accumulate across millions of postings and a reconciliation that should be exactly
zero comes out at 4.3e-9, which no one can explain and no one will sign off.

`BigDecimal` would also be exact and is rejected for a different reason: it carries a scale that
arithmetic can change, so `10.00` and `10.0` are two objects that are not `equals` while being the
same amount. A long is one representation of one amount.

Every operation that could lose information either refuses or takes an explicit rounding mode.
`Money.of("10.005", BRL)` throws and tells you how to round deliberately.

The 34 currencies carry their own minor-unit digits, pinned here rather than read from the JVM's
locale data. The yen has none, the Kuwaiti dinar has three, the Chilean unidad de fomento has four.
A stored `100` is one hundred yen and one real — a hundredfold difference in a live payment, and a
ledger whose interpretation of a stored amount depends on the JDK it runs under is not a ledger.

### The ledger

`JournalEntry` cannot be constructed unbalanced. The invariant is checked on write, which makes the
trial balance a test of this codebase rather than of the data: if it ever comes out non-zero, the
defect is in the ledger.

Each currency balances separately, so a foreign-exchange entry with reais on one side and dollars
on the other is recordable. The book is append-only: no method amends an entry and none deletes
one, because money that appeared and then vanished with no trace is indistinguishable from fraud.
Balances are derived from the entries rather than stored beside them — a stored balance is a second
source of truth that drifts, and it is the one customers get shown.

### Accounts

Where balance and *available* balance come apart, which is where "I have the money and the card was
declined" comes from. Card authorisation holds expire after seven days; judicial holds do not expire
and cannot be given an expiry. Holds release in full and are never reduced, because adjusting one
downward leaves a residue nothing ever clears.

Blocking is not symmetric: an account frozen by a court order stops paying out and keeps receiving.
A conta de pagamento cannot have an overdraft, because the balance at a payment institution is not
a deposit — it must be segregated at the central bank rather than lent.

### Brazilian rails

**Pix.** Keys normalised so that what the payer typed and what the directory holds compare equal.
The BR Code: EMV tag-length-value with the `br.gov.bcb.pix` template, and the CRC that covers its
own tag and length. The end-to-end identifier is the SPI's idempotency key, so a test makes fifty
thousand in one minute and requires them all distinct.

**Boleto.** Two different check-digit schemes in one document: mod-11 on the barcode, three mod-10
digits on the typed line. The due-date factor **already rolled over** — on 22 February 2025 it went
from 9999 back to 1000, not to 0 — so a factor no longer identifies a date, and code that computed
`epoch + factor` began reading every new boleto as twenty-five years overdue.

**CNAB 240.** Fixed-width records where the trailers carry the counts and totals the receiving bank
checks before processing anything. The counts are computed from the records actually written, never
passed in: a trailer built from the caller's idea of the total is a check that agrees with the
mistake.

### Cards

Luhn against the published test numbers, and scheme detection with **Elo checked before Visa**,
because Elo's ranges sit inside Visa's and "starts with 4 means Visa" routes a domestic transaction
to a network that has never heard of it.

ISO 8583 with the bitmap numbered from the most significant bit of the first byte, LLVAR and LLLVAR
length prefixes, numeric fields padded left and alphanumeric right, and a secondary bitmap that
appears automatically above field 64. The log dump masks the PAN and the PIN block.

### Lending

Price and SAC, and the last instalment absorbs the rounding so the balance closes at exactly zero —
without it a loan never quite pays off and a lien cannot be released over seven centavos.

The **CET** is an internal rate of return over the actual cash flow, solved by bisection. Adding the
fees to the interest rate — the tempting shortcut — understates the cost, because a fee paid at the
outset is financed for the whole life of the loan. **IOF** is charged per instalment for the days
that instalment is outstanding, and its daily component is capped at 365 days: missing the cap
overcharges every loan longer than a year.

### International

**FX** quotes have two sides, and inverting one swaps them as well as taking the reciprocal. The
side applied is not a parameter — a parameter is eventually passed wrongly, and the error transfers
the whole spread to the wrong party. Cross rates compound both spreads and inherit the older
timestamp.

**SWIFT MT** amounts use a comma decimal separator, always, with no thousands separator and a
mandatory trailing comma. An **MT940** statement must add up — the closing balance has to equal the
opening balance plus every line, and one that does not is rejected on parse, because a
reconciliation run against it would attribute the discrepancy to whichever invoice happened to be
open. An **MT202** moves a bank's own money and carries no customer; the cover payment is the
version that does, and it is refused without the reference tying it to the instruction it covers. **ISO 20022** uses a full stop and carries the currency as an attribute —
the exact opposite on both counts. The translator between them **returns what it loses**: a 140-
character creditor name does not fit MT field 59's four lines of 35 once the account line is taken.

### Compliance and capital

Sanctions screening combines Jaro-Winkler, token matching and edit distance by the **maximum, not
the average** — a reordered name scores near 1 on tokens and under 0.8 on characters, and averaging
sinks a real match. The threshold sits low on purpose: a missed match is a criminal offence and a
false positive is a person's afternoon.

Basel III, where the conservation buffer **is not a minimum** — a bank below it is restricted from
distributing profit, not in breach, because the buffer exists to be spent in a downturn. IFRS 9,
where the lifetime probability compounds rather than multiplying: 2 percent a year over twenty
years is 33.2 percent, not 40, because an account can only default once.

### TypeScript and the browser

Money crosses the boundary as a **string of minor units**, never a JSON number: `JSON.parse` of
`0.1` already gives 0.1000000000000000055, and `bigint` because JavaScript's safe integer range
ends at ninety trillion centavos.

Webhooks sign the timestamp **inside** the payload, compare in constant time, and verify against
several keys so rotation has a safe window. The currency field holds an **integer of centavos** and
renders it — typing 1, 2, 3 gives R$ 0,01 then R$ 0,12 then R$ 1,23 — which is what eliminates the
jumping cursor and the deletable comma. The statement runs its balance backwards from the closing
figure already on screen, and escapes descriptions, because a Pix payer chooses what the remittance
line says.

## Layout

```
core-java/
  numeraire-common/     money, currencies, documents, identifiers, calendars, day counts
  numeraire-ledger/     accounts, postings, entries, balances, trial balance, statements
  numeraire-accounts/   deposit accounts, numbering, status, holds, limits, authorisation
  numeraire-pix/        keys, the end-to-end identifier, TLV, the BR Code and its CRC
  numeraire-boleto/     the 44-digit barcode, the linha digitavel, the due-date factor
  numeraire-cards/      PAN and Luhn, scheme detection, ISO 8583 messages and bitmaps
  numeraire-lending/    rates, Price and SAC amortisation, early settlement, the CET, IOF
  numeraire-fx/         pairs, two-sided quotes, spreads, crosses, forwards, Herstatt
  numeraire-swift/      the MT block structure, MT103, MT202 with cover, MT940
  numeraire-iso20022/   a safe XML reader, pacs.008/002/004, camt.053, MT translation
  numeraire-spb/        the STR settlement window, and the Pix special return
  numeraire-sepa/       the direct debit mandate, sequence types, R-transactions
  numeraire-ach/        the NACHA file, its blocking, hash totals and return codes
  numeraire-treasury/   the liquidity ladder, the reserve requirement, nostro
  numeraire-compliance/ name matching, sanctions screening, structuring and velocity
  numeraire-regulatory/ Basel III capital and leverage, IFRS 9, the liquidity ratio
  numeraire-app/        the command line and the narrated demonstration
services-ts/
  packages/kernel/      money as bigint minor units, the currency table, the wire format
  packages/http/        a router with specificity ordering and non-leaking errors
  services/bff/         the API the browser talks to, with per-request ownership checks
  services/webhooks/    HMAC signing with a signed timestamp, and the retry policy
  services/openfinance/ the consent lifecycle and the per-request authorisation check
  services/cnab/        fixed-width records, the remittance file, the occurrence codes
  services/statements/  OFX as SGML, and CSV with formula-injection guarding
  services/notifications/ alerts that cannot carry a credential, and safe templates
web-js/
  src/                  the currency field, the Pix key field, the statement renderer
  index.html            internet banking, with no framework and no build
  admin.html            the operations console, with maker-checker approval
```

## Status

287 files, 1,126 tests, three languages. [ROADMAP.md](ROADMAP.md) lists exactly what is built and
exactly what is not — including the gap against the original brief's request for 2,000 files, and
why closing it means building the remaining rails rather than generating files.
