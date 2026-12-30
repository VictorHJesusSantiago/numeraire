<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-Current-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-README__PT.md-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-README__ES.md-C60B1E?style=for-the-badge)](README_ES.md)

</div>

---

<div align="center">

```
███╗   ██╗██╗   ██╗███╗   ███╗███████╗██████╗  █████╗ ██╗██████╗ ███████╗
████╗  ██║██║   ██║████╗ ████║██╔════╝██╔══██╗██╔══██╗██║██╔══██╗██╔════╝
██╔██╗ ██║██║   ██║██╔████╔██║█████╗  ██████╔╝███████║██║██████╔╝█████╗
██║╚██╗██║██║   ██║██║╚██╔╝██║██╔══╝  ██╔══██╗██╔══██║██║██╔══██╗██╔══╝
██║ ╚████║╚██████╔╝██║ ╚═╝ ██║███████╗██║  ██║██║  ██║██║██║  ██║███████╗
╚═╝  ╚═══╝ ╚═════╝ ╚═╝     ╚═╝╚══════╝╚═╝  ╚═╝╚═╝  ╚═╝╚═╝╚═╝  ╚═╝╚══════╝
        A core banking platform: double-entry ledger, Brazilian and
                   international payment rails, built from nothing
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![JUnit](https://img.shields.io/badge/Tests-JUnit%205.12.2-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![TypeScript](https://img.shields.io/badge/TypeScript-Node%20≥22.6-3178C6?style=for-the-badge&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Node](https://img.shields.io/badge/Runner-node%20--test-339933?style=for-the-badge&logo=nodedotjs&logoColor=white)](https://nodejs.org/)
[![JavaScript](https://img.shields.io/badge/Browser-Vanilla%20JS%20ESM-F7DF1E?style=for-the-badge&logo=javascript&logoColor=black)](https://developer.mozilla.org/)
[![License](https://img.shields.io/badge/License-Educational-8B5CF6?style=for-the-badge)]()
[![Status](https://img.shields.io/badge/Status-Actively%20Developed-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **A double-entry ledger and the payment rails around it, with no framework and no infrastructure.**
> No Spring, no ORM, no database, no broker, no container — the arithmetic is the product.

<br/>

![Files](https://img.shields.io/badge/Files-297-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Tests-1%2C126-10B981?style=flat-square)
![Java Modules](https://img.shields.io/badge/Java%20Modules-17-ED8B00?style=flat-square)
![Languages](https://img.shields.io/badge/Languages-Java%20%7C%20TypeScript%20%7C%20JavaScript-6A1B9A?style=flat-square)
![Currencies](https://img.shields.io/badge/Currencies-34-FF6B35?style=flat-square)

</div>

---

## 📑 Table of Contents

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ System**
- [Overview](#-overview)
- [System Architecture](#-system-architecture)
- [Technology Stack](#-technology-stack)
- [Design Patterns](#-design-patterns-applied)
- [Project Structure](#-project-structure)

**📦 Modules**
- [System Modules](#-system-modules)
- [numeraire-common](#-numeraire-common--money-documents-time)
- [numeraire-ledger](#-numeraire-ledger--the-double-entry-book)
- [numeraire-accounts](#-numeraire-accounts--balances-holds-authorisation)
- [numeraire-pix](#-numeraire-pix--keys-brcode-rejection-reasons)
- [numeraire-boleto](#-numeraire-boleto--barcode-linha-digitavel-cnab)
- [numeraire-cards](#-numeraire-cards--luhn-scheme-detection-iso-8583)
- [numeraire-lending](#-numeraire-lending--price-sac-cet-iof)
- [numeraire-swift--numeraire-iso20022](#-numeraire-swift--numeraire-iso20022--mt-and-iso-20022)
- [numeraire-compliance--numeraire-regulatory](#-numeraire-compliance--numeraire-regulatory--screening-and-capital)
- [services-ts](#-services-ts--the-service-layer)
- [web-js](#-web-js--internet-banking-with-no-framework)

</td>
<td valign="top" width="50%">

**💼 Business**
- [Business Rules](#-business-rules)
- [Functional Requirements](#-functional-requirements)
- [Non-Functional Requirements](#-non-functional-requirements)

**📐 Design**
- [Data Model](#-data-model)
- [System Flows](#-system-flows)
- [Pix Payment Sequence](#pix-payment-sequence)
- [Boleto Lifecycle](#boleto-lifecycle)
- [Double-Entry Posting Flow](#double-entry-posting-flow)
- [Card Authorisation to Settlement](#card-authorisation-to-settlement)
- [CET / Amortisation Calculation](#cet--amortisation-calculation)

**🔐 Security & Ops**
- [Security](#-security)
- [Installation & Execution](#-installation--execution)
- [Automated Tests](#-automated-tests)
- [Metrics & Monitoring](#-metrics--monitoring)
- [Known Limitations](#-known-limitations)

</td>
</tr>
</table>

---

</details>

## 🌟 Overview

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

**Numéraire** is the economist's word for the unit every other value is expressed in — it is what a
ledger is for, and it is what this project is named after. Numeraire is a core banking platform
built from nothing: a double-entry ledger, Brazilian payment rails (Pix, boleto, CNAB 240, SPB),
international rails (SWIFT MT, ISO 20022, SEPA, ACH, Fedwire), card issuing (Luhn, scheme detection,
ISO 8583), lending (Price/SAC amortisation, the CET, IOF), compliance (sanctions screening, name
matching) and regulatory capital (Basel III, IFRS 9), all sitting on the arithmetic underneath them —
money as an integer of minor units, holiday calendars, day-count conventions and check digits.

The project deliberately carries **no framework and no infrastructure**: no Spring, no ORM, no
database, no message broker, no container, no bundler. The money type, the identifiers, the check
digits, the holiday calendar, the ledger, the CRC, the EMV encoder, the ISO 8583 codec and the XML
reader are all implemented in this repository, because they are the thing being built. It needs a
JDK and Node, and nothing else — no network access beyond fetching the JUnit artifact, and the
browser pages open straight from the filesystem as ES modules with no build step.

The codebase spans three languages with a deliberate division of labour: **Java** (17 Maven modules,
846 tests) carries the domain logic that has to be provably correct — the ledger invariant, the
check-digit schemes, the message codecs. **TypeScript** (`services-ts`, 239 tests) is the service
layer that would sit behind an API gateway — a router, webhook signing, Open Finance consent, CNAB
remittance generation. **JavaScript** (`web-js`, 48 tests) is the browser layer — internet banking
and an operations console, written as plain ES modules with no framework and no build step. Nothing
here is a stub: `ROADMAP.md` states plainly that every item on the built list is implemented and
tested, and names precisely what is absent by design (persistence, a network, real cryptographic
material, certification) rather than by omission.

### 🎯 System Objectives

| Objective | Description |
|-----------|-------------|
| 📒 **A ledger that cannot lie** | `JournalEntry` cannot be constructed unbalanced — the invariant is enforced in the constructor, not reconciled after the fact |
| 💰 **Exact money, always** | `Money` is a `long` of minor units and a `CurrencyUnit`, never a `double` or `BigDecimal`, with 34 currencies carrying pinned minor-unit scales |
| 🇧🇷 **Correct Brazilian rails** | Pix keys, the BR Code and its CRC, the boleto's two check-digit schemes, and the due-date factor's 2025 rollover, all modelled precisely |
| 🌍 **Correct international rails** | SWIFT MT with its comma-decimal amounts, ISO 20022 XML, SEPA direct debit, ACH/NACHA, and lossy MT⇄ISO 20022 translation that reports what it drops |
| 💳 **Card issuing that survives real networks** | Luhn, scheme detection with Brazilian ranges checked before Visa's, ISO 8583 bitmaps, and two irreconcilable private-field formats (Mastercard TLV, Visa positional) |
| 📈 **Lending math that closes at zero** | Price and SAC amortisation whose last instalment absorbs the rounding, the CET solved by bisection, and IOF capped at 365 days |
| 🛡️ **Compliance and capital** | Sanctions screening combining three string metrics by their maximum, Basel III buffers, and IFRS 9 expected credit loss that compounds rather than multiplies |
| 🧪 **Every algorithm checked against something that is not itself** | Property tests over thousands of random cases, and parsers that verify a message's own trailers and control totals rather than trusting them |
| 🖥️ **A usable surface with no framework** | A TypeScript service layer and a plain-JavaScript browser UI, both dependency-light and both tested with Node's own `--test` runner |

---

</details>

## 🏗️ System Architecture

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Module Diagram

```mermaid
flowchart TB
    subgraph FOUND["🧱  FOUNDATION"]
        direction LR
        COMMON["numeraire-common\n─────────────\nMoney · CurrencyUnit\nCPF/CNPJ · IBAN/BIC/ABA\nULID · calendars\nday-count conventions"]
    end

    subgraph CORE["🏛️  LEDGER & ACCOUNTS"]
        direction LR
        LEDGER["numeraire-ledger\n─────────────\nJournalEntry · Posting\nTrialBalance\nStatementLine"]
        ACCOUNTS["numeraire-accounts\n─────────────\nBankAccount · Hold\nAuthorisation\nDeclineReason"]
    end

    subgraph BR["🇧🇷  BRAZILIAN RAILS"]
        direction LR
        PIX["numeraire-pix\n─────────────\nPixKey · BrCode\nRejectionReason\nDICT · Cobrança"]
        BOLETO["numeraire-boleto\n─────────────\nBarcode · LinhaDigitavel\nDueDateFactor"]
        SPB["numeraire-spb\n─────────────\nSettlementWindow\nSpecialReturn"]
    end

    subgraph INTL["🌍  INTERNATIONAL RAILS"]
        direction LR
        SWIFT["numeraire-swift\n─────────────\nMT103 · MT202 · MT940"]
        ISO20["numeraire-iso20022\n─────────────\npacs/camt/pain\nMtTranslator"]
        SEPA["numeraire-sepa\n─────────────\nMandate · R-Transaction"]
        ACH["numeraire-ach\n─────────────\nNachaFile · Fedwire"]
    end

    subgraph PRODUCTS["💳  PRODUCTS"]
        direction LR
        CARDS["numeraire-cards\n─────────────\nPan · Iso8583Message\nDispute · CardLifecycle"]
        LENDING["numeraire-lending\n─────────────\nAmortizationSchedule\nCET · Iof"]
        FX["numeraire-fx\n─────────────\nFxQuote · CrossRate\nForwardPoints"]
    end

    subgraph GOV["⚖️  RISK & GOVERNANCE"]
        direction LR
        TREASURY["numeraire-treasury\n─────────────\nLiquidityLadder\nNostroReconciliation"]
        COMPLIANCE["numeraire-compliance\n─────────────\nSanctionsScreening\nStructuring · Velocity"]
        REGULATORY["numeraire-regulatory\n─────────────\nCapitalAdequacy\nExpectedCreditLoss"]
    end

    subgraph APP["🖥️  DEMONSTRATION"]
        DEMO["numeraire-app\n─────────────\nDemo · Main\nnarrated CLI walkthrough"]
    end

    subgraph SVC["⚙️  SERVICES (TypeScript)"]
        direction LR
        KERNEL["packages/kernel\n─────────────\nMoney as bigint"]
        BFF["services/bff + http\n─────────────\nrouter · ownership checks"]
        WEBHOOKS["services/webhooks\n─────────────\nHMAC · retry policy"]
        OF["services/openfinance\n─────────────\nconsent · FAPI"]
        CNABTS["services/cnab\n─────────────\nremittance · 5 banks"]
        STMT["services/statements\n─────────────\nOFX · CSV"]
    end

    subgraph WEB["🌐  WEB (JavaScript, no framework)"]
        direction LR
        MONEYIN["money-input.js\n─────────────\ncentavos-as-you-type"]
        PIXKEY["pix-key.js"]
        STATEMENT["statement.js\n─────────────\nbackwards balance"]
        APPROVAL["approval.js\n─────────────\nmaker-checker"]
    end

    COMMON --> LEDGER & ACCOUNTS & PIX & BOLETO & CARDS & LENDING & FX & SWIFT & ISO20 & SEPA & ACH
    LEDGER --> ACCOUNTS
    ACCOUNTS --> PIX & CARDS
    PIX --> SPB
    SWIFT <--> ISO20
    LEDGER & ACCOUNTS & PIX & BOLETO & CARDS & LENDING & FX & SWIFT & ISO20 & SEPA & ACH & TREASURY & COMPLIANCE & REGULATORY --> DEMO
    KERNEL --> BFF & WEBHOOKS & OF & CNABTS & STMT
    BFF --> MONEYIN & PIXKEY & STATEMENT & APPROVAL

    style FOUND fill:#1e3a5f,color:#fff,stroke:#4a90d9
    style CORE fill:#1a3a1a,color:#fff,stroke:#4caf50
    style BR fill:#3a1a1a,color:#fff,stroke:#e57373
    style INTL fill:#3a2a1a,color:#fff,stroke:#ffb74d
    style PRODUCTS fill:#2a1a3a,color:#fff,stroke:#ce93d8
    style GOV fill:#1a3a1a,color:#fff,stroke:#4caf50
    style APP fill:#1e3a5f,color:#fff,stroke:#4a90d9
    style SVC fill:#3a1a1a,color:#fff,stroke:#e57373
    style WEB fill:#3a2a1a,color:#fff,stroke:#ffb74d
```

### Architecture Layers

```mermaid
flowchart LR
    subgraph L1["🧱 Foundation"]
        A1["Money · Documents"]
        A2["Calendars · Day counts"]
    end
    subgraph L2["🏛️ Domain Core"]
        B1["Ledger · Accounts"]
        B2["Rails · Products"]
    end
    subgraph L3["⚙️ Service Layer"]
        C1["TypeScript kernel"]
        C2["BFF · webhooks · CNAB"]
    end
    subgraph L4["🌐 Presentation"]
        D1["Vanilla JS pages"]
        D2["No framework, no build"]
    end

    L1 --> L2 --> L3 --> L4

    style L1 fill:#1565C0,color:#fff
    style L2 fill:#2E7D32,color:#fff
    style L3 fill:#6A1B9A,color:#fff
    style L4 fill:#BF360C,color:#fff
```

---

</details>

## 🛠️ Technology Stack

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

<table>
<tr><th>Layer</th><th>Technology</th><th>Version</th><th>Purpose</th></tr>
<tr><td rowspan="4">Java core</td><td>Java</td><td>21</td><td>Language level (<code>maven.compiler.release</code> in <code>pom.xml</code>)</td></tr>
<tr><td>Maven</td><td>multi-module <code>pom</code></td><td>Build and dependency management across 17 modules</td></tr>
<tr><td>JUnit Jupiter</td><td>5.12.2</td><td>Test framework for all 846 Java tests</td></tr>
<tr><td>maven-surefire-plugin</td><td>3.5.3</td><td>Test execution</td></tr>
<tr><td rowspan="3">Service layer</td><td>TypeScript</td><td>Node ≥ 22.6</td><td>Service implementations under <code>services-ts/</code></td></tr>
<tr><td>Node test runner</td><td><code>node --test</code></td><td>Native test execution, no Jest/Mocha</td></tr>
<tr><td>Node type stripping</td><td>built-in</td><td>Runs <code>.ts</code> directly, no compile step for tests</td></tr>
<tr><td rowspan="2">Browser layer</td><td>JavaScript (ESM)</td><td>ES2022+</td><td><code>web-js/src</code>, loaded via <code>&lt;script type="module"&gt;</code></td></tr>
<tr><td>No bundler</td><td>—</td><td><code>index.html</code> and <code>admin.html</code> open directly from the filesystem</td></tr>
<tr><td rowspan="2">Packaging</td><td>maven-jar-plugin</td><td>3.4.1</td><td>Builds <code>numeraire-app</code> into an executable jar</td></tr>
<tr><td>groupId</td><td><code>com.numeraire</code></td><td>Artifact coordinates, parent <code>numeraire-parent:1.0.0</code></td></tr>
</table>

> **Note.** There is no database, ORM, message broker, container runtime, HTTP server binding to a
> port, or dependency-injection framework anywhere in this repository. That is a design decision
> recorded in `ROADMAP.md`, not an oversight: the project's purpose is the domain arithmetic, not the
> infrastructure a production deployment would eventually need around it.

---

</details>

## 🎨 Design Patterns Applied

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| Pattern | Where | Rationale |
|---------|-------|-----------|
| Builder | `JournalEntry.Builder` (`numeraire-ledger`) | Assembles postings incrementally, then validates the balance invariant once in `build()` rather than after every mutation |
| Immutable value object | `Money`, `Iban`, `EntryId`, `DueDateFactor` | Records and final fields; an amount or a check-digit-bearing identifier that could mutate after construction is a source of drift |
| Static factory with validation | `Iban.of`, `Money.of`, `Cpf.of` | Construction and validation are one step — an invalid IBAN or CPF cannot exist as an object at all |
| Enum with behaviour | `RejectionReason` (`numeraire-pix`), `ResponseCode` (`numeraire-cards`) | Each constant carries its own stage, fault, retriability and customer-facing message rather than a lookup table beside a bare code |
| Strategy | `CheckDigitScheme` → `Modulo10Scheme`, `Modulo11Scheme` (`numeraire-accounts`); `DayCountConvention` → `Actual360`, `Business252`, etc. | Per-bank and per-contract algorithms are interchangeable implementations of one interface, not `if` chains on a bank code |
| Translator / anti-corruption layer | `MtTranslator` (`numeraire-iso20022`) | Converts between SWIFT MT and ISO 20022 and *returns what it loses* instead of silently truncating a field |
| Fail-fast XML parsing | `XmlParser` (`numeraire-iso20022`) | Refuses external entities and malformed input at parse time rather than producing a partially-populated message object |
| Property-based verification | Random-input tests across `numeraire-ledger`, `numeraire-lending`, `numeraire-fx` | Invariants (balance to zero, no leaked minor unit, no arbitrage) are checked over thousands of generated cases instead of a handful of examples |
| Table-driven dispatch | `Iso8583Spec`, `Schemas` (ISO 20022 schema checker) | Field definitions and message rules live as data, so a new field or message type is a table row, not a new branch |

---

</details>

## 📁 Project Structure

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

```
numeraire/
├── 📄 pom.xml                          # Maven parent POM, declares all 17 Java modules
├── 📄 ROADMAP.md                       # what is built, what is not, and why
├── 📄 README.md / README_PT.md / README_ES.md
│
├── 📂 core-java/                       # Java 21, Maven, 846 tests
│   ├── 📂 numeraire-common/            # Money, currencies, documents, identifiers, calendars, day counts
│   ├── 📂 numeraire-ledger/            # accounts, postings, entries, balances, trial balance, statements
│   ├── 📂 numeraire-accounts/          # deposit accounts, numbering, status, holds, limits, authorisation
│   ├── 📂 numeraire-pix/               # keys, end-to-end id, TLV, BR Code, DICT, Cobrança, Saque/Troco
│   ├── 📂 numeraire-boleto/            # 44-digit barcode, linha digitável, due-date factor, registration
│   ├── 📂 numeraire-cards/             # PAN/Luhn, scheme detection, ISO 8583, disputes, lifecycle
│   ├── 📂 numeraire-lending/           # rates, Price/SAC amortisation, early settlement, CET, IOF
│   ├── 📂 numeraire-fx/                # pairs, two-sided quotes, spreads, crosses, forwards, Herstatt
│   ├── 📂 numeraire-swift/             # MT block structure, MT103, MT202 with cover, MT940/MT942
│   ├── 📂 numeraire-iso20022/          # safe XML reader, pacs/camt/pain, MT translation, schema checker
│   ├── 📂 numeraire-spb/               # STR settlement window, Pix special return
│   ├── 📂 numeraire-sepa/              # direct debit mandate, sequence types, R-transactions
│   ├── 📂 numeraire-ach/               # NACHA file, blocking, hash totals, return codes, Fedwire
│   ├── 📂 numeraire-treasury/          # liquidity ladder, reserve requirement, nostro reconciliation
│   ├── 📂 numeraire-compliance/        # name matching, sanctions screening, structuring, velocity
│   ├── 📂 numeraire-regulatory/        # Basel III capital/leverage, IFRS 9, LCR, NSFR, operational risk
│   └── 📂 numeraire-app/               # Demo.java, Main.java — the narrated CLI demonstration
│
├── 📂 services-ts/                     # TypeScript on Node ≥ 22.6, 239 tests, no build step
│   ├── 📄 package.json                 # "test": node --test over packages/*/tests and services/*/tests
│   ├── 📂 packages/
│   │   ├── 📂 kernel/                  # Money as bigint minor units, currency table, wire format
│   │   └── 📂 http/                    # router.ts — specificity-ordered routing, no leaking errors
│   └── 📂 services/
│       ├── 📂 bff/                     # api.ts — per-request ownership checks
│       ├── 📂 webhooks/                # signature.ts, delivery.ts — HMAC, retry policy
│       ├── 📂 openfinance/             # consent.ts, resources.ts, fapi.ts
│       ├── 📂 cnab/                    # record.ts, remittance.ts, occurrence.ts, banks/ (5 dialects)
│       ├── 📂 statements/              # ofx.ts, csv.ts
│       └── 📂 notifications/           # notify.ts
│
├── 📂 web-js/                          # plain ES modules, 48 tests, no framework, no bundler
│   ├── 📄 package.json                 # "test": node --test tests/*.test.js
│   ├── 📄 index.html                   # internet banking page
│   ├── 📄 admin.html                   # operations console, maker-checker approval
│   ├── 📂 src/                         # money-input.js, pix-key.js, statement.js, approval.js
│   └── 📂 tests/                       # money-input.test.js, statement.test.js, approval.test.js
│
└── (this file)                         # README.md — primary; README_PT.md, README_ES.md — translations
```

---

</details>

## 📦 System Modules

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### 🏦 numeraire-common — money, documents, time

The foundation every other Java module depends on. `Money` (`core-java/numeraire-common/src/main/java/com/numeraire/common/money/Money.java`)
is a `long` of minor units paired with a `CurrencyUnit`; `Currencies` pins the minor-unit scale for
34 currencies rather than reading it from the JVM's locale tables, because a stored `100` means one
hundred yen and one real, a hundredfold difference a locale-dependent read would get wrong silently.
`document/` holds `Cpf`, `Cnpj`, `Iban`, `Bic`, `AbaRoutingNumber`; `time/` holds four business
calendars and six day-count conventions including `Business252` (BUS/252, the Brazilian convention).

| Responsibility | Class | Notes |
|---|---|---|
| Exact money | `Money` | Refuses lossy operations; `Money.of("10.005", BRL)` throws rather than silently rounding |
| Currency scale table | `Currencies` | 34 currencies, pinned minor-unit digits (JPY: 0, KWD: 3, CLF: 4) |
| IBAN validation | `document/Iban` | ISO 7064 mod-97-10 check, country-specific length table, `assemble()` computes check digits |
| Brazilian tax ids | `document/Cpf`, `document/Cnpj` | Modulo-11 check digits |
| Business calendars | `time/BusinessCalendar`, `time/Easter` | Easter computed across four centuries; drives holiday tables |
| Day-count conventions | `time/Actual360`, `Actual365Fixed`, `ActualActualIsda`, `Business252`, `Thirty360`, `ThirtyE360` | Six conventions, selected per contract type |

---

### 📒 numeraire-ledger — the double-entry book

`JournalEntry` (`core-java/numeraire-ledger/src/main/java/com/numeraire/ledger/JournalEntry.java`)
cannot be constructed unbalanced: its private static `validated()` method sums signed minor units per
`CurrencyUnit` and throws `UnbalancedEntryException` naming the exact currency and the exact
difference if any currency's net is non-zero. Each currency balances independently, so an FX entry
with reais on one side and dollars on the other is representable. The book is append-only —
`reversal()` builds a new entry with every posting flipped rather than mutating or deleting the
original — and balances are derived from `TrialBalance` rather than stored beside the entries.

| Responsibility | Class | Notes |
|---|---|---|
| Balanced entry construction | `JournalEntry.Builder` | Validates once, in `build()`; 27 tests |
| Per-currency balance check | `JournalEntry.validated()` | `Math.addExact` guards against silent overflow |
| Reversal, not deletion | `JournalEntry.reversal(valueDate, reason)` | Derives a fresh reference so a redelivered reversal instruction is idempotent |
| Roll-up and reporting | `TrialBalance`, `ChartOfAccounts`, `AccountCode` | Balances by value date, roll-up by account-code prefix |
| Customer-facing view | `StatementLine` | What a statement renders from the append-only entries |

---

### 💼 numeraire-accounts — balances, holds, authorisation

Where balance and *available balance* diverge — the difference between "I have the money" and "the
card was declined." `Hold` (`core-java/numeraire-accounts/src/main/java/com/numeraire/accounts/Hold.java`)
models card-authorisation holds (expire after 7 days) and judicial holds (never expire, cannot be
given an expiry) as distinct cases. `AccountStatus` implements asymmetric blocking: a court-frozen
account stops paying out while continuing to receive. `CheckDigitScheme` (interface) has two
implementations, `Modulo10Scheme` and `Modulo11Scheme`, selected per bank.

| Responsibility | Class | Notes |
|---|---|---|
| Available balance | `BankAccount` | Balance minus the sum of active holds |
| Hold lifecycle | `Hold`, `HoldReason` | Card holds expire; judicial holds do not; holds release in full, never partially |
| Asymmetric blocking | `AccountStatus` | A frozen account keeps receiving while payouts stop |
| Debit decision | `DebitDecision`, `DeclineReason` | Distinguishes insufficient funds from funds held |
| Check digits per bank | `CheckDigitScheme`, `Modulo10Scheme`, `Modulo11Scheme` | 23 tests, including exhaustive single-digit-error and transposition coverage over 2,000 accounts |

---

### 🔑 numeraire-pix — keys, BR Code, rejection reasons

The largest module by test count (82 tests). `RejectionReason` (`core-java/numeraire-pix/src/main/java/com/numeraire/pix/RejectionReason.java`)
models 29 ISO 20022-derived codes, each carrying a `Stage` (`BEFORE_SETTLEMENT`, `AFTER_SETTLEMENT`,
`UNCERTAIN`), a `Fault` (who is responsible) and whether it is retriable — `AC06` (blocked account) is
the sharpest example: it fails *after* settlement, so the money already moved and a return is owed,
which `requiresReturn()` and `customerMessage()` both encode explicitly rather than reporting a flat
failure. `BrCode` builds the EMV tag-length-value payload with `br.gov.bcb.pix`, and `Crc16` computes
CRC-16/CCITT-FALSE over the code's own tag and length.

| Responsibility | Class | Notes |
|---|---|---|
| Key normalisation | `PixKey`, `PixKeyType` | Five key types, normalised so typed input compares equal to the directory |
| BR Code / QR payload | `BrCode`, `Tlv`, `ParsedBrCode` | EMV TLV with the `br.gov.bcb.pix` merchant account template |
| Checksum | `Crc16` | CRC-16/CCITT-FALSE, verified against the published check value `0x29B1` |
| Idempotency | `EndToEndId` | The SPI's own idempotency key; tested generating 50,000 in one minute, all distinct |
| Rejection semantics | `RejectionReason` | 29 codes; `requiresReturn()`, `isRetriable()`, `mayHaveDebitedPayer()`, `customerMessage()` |
| Directory | `dict/Directory`, `dict/KeyClaim` | Ownership and portability claims, resolved by silence windows |
| Recurring / scheduled | `charge/PixCharge`, `schedule/ScheduledPix`, `withdrawal/PixWithdrawal` | Cobrança fine/interest, Pix Automático scheduling, Saque/Troco day/night limits |

---

### 🧾 numeraire-boleto — barcode, linha digitável, factor rollover

`DueDateFactor` (`core-java/numeraire-boleto/src/main/java/com/numeraire/boleto/DueDateFactor.java`)
is the module's centrepiece: a four-digit day count from epoch 7 October 1997, valid range 1000–9999,
that **wrapped from 9999 back to 1000 on 22 February 2025** rather than to zero (zero means "no due
date"). `of(LocalDate)` wraps through cycles the way the specification requires; naively computing
`epoch + factor` without accounting for the cycle reads every boleto issued after the rollover as
twenty-five years overdue. `Barcode` computes the mod-11 check digit on the 44-digit barcode;
`LinhaDigitavel` computes three separate mod-10 digits on the 47-digit typed line — two different
check-digit schemes in one document.

| Responsibility | Class | Notes |
|---|---|---|
| Due-date encoding | `DueDateFactor` | Anchors verified: 1000 = 3 July 2000, 9999 = 21 February 2025, cycle = 9000 days |
| Barcode check digit | `Barcode` | Modulo-11 over the 44-digit barcode |
| Typed-line check digits | `LinhaDigitavel`, `CheckDigits` | Three modulo-10 digits across the 47-digit representation |
| Registration | `Registration` | Registered-boleto workflow |
| Where it can be paid | `Payability` | Payability rule, resolved from registration state |

---

### 💳 numeraire-cards — Luhn, scheme detection, ISO 8583

137 tests, the largest Java module. `CardScheme` checks Elo's numeric ranges **before** Visa's,
because Elo's ranges are a subset of Visa's and "starts with 4 means Visa" misroutes a domestic Elo
card. `iso8583/Iso8583Message` and `Iso8583Spec` implement the bitmap numbered from the most
significant bit of the first byte, LLVAR/LLLVAR length-prefixed fields, and a secondary bitmap that
appears automatically once field 64 or higher is populated. `network/MastercardPds` (tag-length-value)
and `network/VisaPrivateFields` (positional) model field 48/62/63 as two genuinely different formats
that no shared configuration reconciles — Mastercard's TLV survives an unknown subelement and dies on
a wrong length; Visa's positional field does the opposite.

| Responsibility | Class | Notes |
|---|---|---|
| PAN validation | `Pan` | Luhn against the card networks' own published test numbers, and every single-digit error |
| Scheme detection | `CardScheme` | Elo checked before Visa; ranges are not disjoint |
| Message structure | `iso8583/Iso8583Message`, `Iso8583Spec`, `FieldDefinition`, `FieldType`, `LengthType` | Bitmap, LLVAR/LLLVAR, secondary bitmap above field 64 |
| Response semantics | `iso8583/ResponseCode`, `PosEntryMode`, `ProcessingCode`, `MerchantCategory` | Four response dispositions; entry-mode fallback that does not shift liability |
| Network-private fields | `iso8583/network/MastercardPds`, `iso8583/network/VisaPrivateFields` | TLV vs. positional — two types, because neither parses the other |
| Disputes | `dispute/Dispute`, `dispute/ChargebackReason`, `dispute/Authentication` | 3-D Secure liability shift, chargeback reason codes, dispute-cycle deadlines |
| Lifecycle | `issuing/CardLifecycle`, `issuing/CardTransaction` | Authorisation, clearing and settlement modelled as three separate events |

---

### 📈 numeraire-lending — Price, SAC, CET, IOF

`AmortizationSchedule` implements both the Price (constant instalment) and SAC (constant amortisation)
methods; the **last instalment absorbs the accumulated rounding** so the outstanding balance closes
at exactly zero rather than a residual of a few centavos that blocks lien release. `TotalCost`
computes the CET (Custo Efetivo Total) as an internal rate of return over the actual cash flow, solved
by bisection rather than by adding fees to the nominal rate (which understates cost, because a
front-loaded fee is effectively financed for the loan's whole term). `Iof` charges the daily component
per outstanding instalment, capped at 365 days.

| Responsibility | Class | Notes |
|---|---|---|
| Rate conversion | `InterestRate` | Effective/nominal conversion |
| Amortisation | `AmortizationSchedule`, `Instalment` | Price and SAC; 3,000 random loans must close at exactly zero |
| Effective cost | `TotalCost` | CET by bisection; a no-fee flow must return exactly the contract rate |
| Tax | `Iof` | Daily component capped at 365 days — missing the cap overcharges any loan longer than a year |
| Early exit | `Restructuring` | Early settlement with interest rebate |
| Arrears | `Delinquency` | Measured from the oldest unpaid instalment |

---

### 🌍 numeraire-swift & numeraire-iso20022 — MT and ISO 20022

`SwiftAmount` (`numeraire-swift`) enforces the comma decimal separator SWIFT MT amounts always use,
with no thousands separator. `Mt940`/`Mt942` verify that a statement's closing balance equals the
opening balance plus every line **on parse**, rejecting one that does not add up rather than letting
a downstream reconciliation attribute the discrepancy to the wrong invoice. `MtTranslator`
(`numeraire-iso20022`) converts between MT and ISO 20022 for four of the eleven declared equivalences
(pacs.008⇄MT103, pacs.009⇄MT202 with cover, camt.053⇄MT940, camt.052⇄MT942) and **returns what it
loses** — an MT field 59 has four 35-character lines, and a 140-character creditor name does not fit
once the account line is subtracted. `xml/XmlParser` refuses external entities.

| Responsibility | Class | Notes |
|---|---|---|
| MT block structure | `MtMessage`, `Trailer` | Five-block structure, repeating fields |
| MT message types | `Mt103`, `Mt202`, `Mt940`, `Mt942` | MT202 carries no customer; the cover payment does and needs the linking reference |
| Amount format | `SwiftAmount` | Comma decimal, no thousands separator, mandatory trailing comma |
| ISO 20022 messages | `Pacs008`, `Pacs002`, `Pacs004`, `Pacs009`, `Pain001`, `Camt052`, `Camt053`, `Camt054`, `Camt056`, `Camt029` | 9+ message classes; `Pain001`'s control sum is computed from transactions, not accepted as given |
| MT ⇄ ISO 20022 | `MtTranslator` | 4 of 11 declared equivalences implemented; reports what is lost, does not silently truncate |
| Safe XML | `xml/XmlParser`, `xml/XmlElement` | Refuses external entities (XXE) |
| Schema validation | `schema/Schema`, `schema/Schemas` | Reports every violation, not just the first |

---

### 🛡️ numeraire-compliance & numeraire-regulatory — screening and capital

`SanctionsScreening` combines Jaro-Winkler similarity, token matching and edit distance by their
**maximum**, not their average — because a reordered name scores near 1.0 on token matching and under
0.8 on character similarity, and averaging would sink a genuine match below threshold.
`CapitalAdequacy` implements Basel III where the conservation buffer is **not a floor**: an
institution below it faces distribution restrictions rather than being in breach, since the buffer
exists to be drawn down in a downturn. `ExpectedCreditLoss` compounds the lifetime probability of
default rather than multiplying it — 2% a year over 20 years is 33.2%, not 40%, because an account can
default only once.

| Responsibility | Class | Notes |
|---|---|---|
| Name matching | `NameMatcher` | Jaro-Winkler + token + edit distance, combined by maximum |
| Screening | `SanctionsScreening`, `SanctionedParty`, `ScreeningHit` | Deliberately low threshold — a missed match is a criminal offence |
| Monitoring | `monitoring/Structuring`, `monitoring/Velocity` | Structuring over a rolling window; velocity against an account's own history |
| Capital | `CapitalAdequacy`, `RiskWeight`, `RiskWeightedExposure` | Basel III conservation buffer as a distribution restriction, not a minimum |
| Credit risk | `ExpectedCreditLoss` | IFRS 9 lifetime PD compounds, does not multiply |
| Liquidity | `LiquidityCoverage`, `StableFunding`, `HqlaLevel`, `OutflowCategory` | LCR asset/inflow caps; NSFR with an encumbrance penalty |
| Operational risk | `OperationalRisk`, `MarketRisk` | Marginal-bucket capital calculation |

---

### ⚙️ services-ts — the service layer

TypeScript on Node ≥ 22.6, executed with Node's own `--test` runner and type stripping — no build
step, no Jest. `packages/kernel/src/money.ts` re-implements money as `bigint` minor units (JavaScript's
safe integer ends around 9.007e15, roughly 90 trillion centavos, uncomfortable for a day's settlement
total) and forbids amounts crossing the boundary as JSON numbers. `services/webhooks` signs the
timestamp *inside* the HMAC payload and compares in constant time; `services/cnab/src/banks/` models
five banks as five distinct check-digit algorithms because they contradict each other (Itaú's depends
on the account, Bradesco's can legitimately be the letter `P`, Banco do Brasil's does not exist for
long convênios).

| Package / Service | File | Notes |
|---|---|---|
| Kernel | `packages/kernel/src/money.ts`, `currency.ts` | `bigint` minor units, string wire format at the boundary |
| HTTP | `packages/http/src/router.ts` | Literal segments beat parameters; path params cannot traverse |
| BFF | `services/bff/src/api.ts` | Per-request account-ownership checks |
| Webhooks | `services/webhooks/src/signature.ts`, `delivery.ts` | Timestamp-inside-payload HMAC, multi-key rotation, jittered retry |
| Open Finance | `services/openfinance/src/consent.ts`, `resources.ts`, `fapi.ts` | Consent lifecycle, paginated APIs, FAPI dynamic client registration |
| CNAB | `services/cnab/src/record.ts`, `remittance.ts`, `occurrence.ts`, `banks/*.ts` | Five bank dialects: `itau.ts`, `bradesco.ts`, `bancodobrasil.ts`, `caixa.ts`, `santander.ts` |
| Statements | `services/statements/src/ofx.ts`, `csv.ts` | OFX as SGML (not XML); CSV with formula-injection guarding |
| Notifications | `services/notifications/src/notify.ts` | Templates that cannot carry a credential |

---

### 🌐 web-js — internet banking with no framework

Plain ES modules loaded directly by `index.html` (internet banking) and `admin.html` (an operations
console with maker-checker approval), with no bundler and no framework. `money-input.js` renders an
integer of centavos as a masked currency field — typing `1`, `2`, `3` produces `R$ 0,01`, `R$ 0,12`,
`R$ 1,23` — which is what removes the jumping cursor and the deletable decimal comma common to naive
currency inputs. `statement.js` computes its running balance **backwards** from the closing figure
already on screen, and escapes free-text descriptions because a Pix payer controls what the
remittance line says.

| File | Responsibility | Notes |
|---|---|---|
| `src/money-input.js` | Currency field | Integer-of-centavos mask, tested in `tests/money-input.test.js` |
| `src/pix-key.js` | Pix key field | Input handling for the five key types |
| `src/statement.js` | Statement rendering | Backwards running balance from the closing figure; escapes payer-controlled text |
| `src/approval.js` | Maker-checker | Approval workflow used by `admin.html` |
| `index.html` | Internet banking page | No build step, `<script type="module">` |
| `admin.html` | Operations console | Maker-checker approval surface |

---

</details>

## 💼 Business Rules

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Ledger and accounts

| # | Rule | Enforcement |
|---|------|-------------|
| BR-01 | A journal entry must balance within each currency independently | `JournalEntry.validated()` throws `UnbalancedEntryException` naming the currency and exact difference |
| BR-02 | Entries are never edited or deleted, only reversed | `JournalEntry.reversal()` creates a new entry with every posting flipped |
| BR-03 | A reversal derives a fresh reference rather than reusing the original's | Prevents the duplicate-entry check from rejecting the correction, and keeps redelivery idempotent |
| BR-04 | Available balance is balance minus the sum of active holds, not a separately maintained figure | `BankAccount` computes it from `Hold` state |
| BR-05 | Card-authorisation holds expire after 7 days; judicial holds never expire and cannot be given one | `Hold`, `HoldReason` |
| BR-06 | Holds release in full, never partially | A partial release would leave a residue nothing ever clears |
| BR-07 | Blocking is asymmetric: a frozen account stops paying out but keeps receiving | `AccountStatus` |
| BR-08 | A conta de pagamento (payment account) cannot overdraw; its balance must be segregated, not lent | `AccountKind`, `BankAccount` |

### Pix

| # | Rule | Enforcement |
|---|------|-------------|
| BR-09 | Every rejection reason declares whether the payer's money must be returned | `RejectionReason.requiresReturn()` — true only when the failure stage is `AFTER_SETTLEMENT` |
| BR-10 | An unrecognised rejection code is treated as uncertain, not as "no money moved" | `RejectionReason.stageOf()` defaults unknown codes to `Stage.UNCERTAIN` |
| BR-11 | End-to-end identifiers must be unique under high concurrency | Tested generating 50,000 in one minute, all distinct |
| BR-12 | The BR Code's CRC covers its own tag and length | `Crc16`, verified against the published `0x29B1` check value |

### Boleto and cards

| # | Rule | Enforcement |
|---|------|-------------|
| BR-13 | The due-date factor wraps from 9999 to 1000, never to 0 (0 means "no due date") | `DueDateFactor` cycle constants and `of(LocalDate)` |
| BR-14 | The barcode and the typed line use different, independent check-digit schemes | `Barcode` (mod-11) vs. `LinhaDigitavel`/`CheckDigits` (mod-10 × 3) |
| BR-15 | Elo's card ranges are checked before Visa's | `CardScheme` — Elo's ranges are a strict subset of Visa's |
| BR-16 | Mastercard and Visa private fields are modelled as two separate types | `MastercardPds` (TLV) and `VisaPrivateFields` (positional) — no shared parser can express both |

### Lending, FX and messaging

| # | Rule | Enforcement |
|---|------|-------------|
| BR-17 | The last instalment absorbs rounding so the schedule closes at exactly zero | `AmortizationSchedule` |
| BR-18 | The CET is an internal rate of return, never fees added to the nominal rate | `TotalCost`, solved by bisection |
| BR-19 | IOF's daily component is capped at 365 days | `Iof` |
| BR-20 | An MT940 or camt.053 statement must add up on parse: closing = opening + all lines | `Mt940`, `Camt053` |
| BR-21 | MT⇄ISO 20022 translation reports what it drops instead of truncating silently | `MtTranslator` |

---

</details>

## ✅ Functional Requirements

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| ID | Requirement | Priority | Status |
|----|-------------|----------|--------|
| RF-01 | Construct balanced double-entry journal entries across multiple currencies | 🔴 High | ✅ Implemented |
| RF-02 | Reverse a journal entry without editing or deleting it | 🔴 High | ✅ Implemented |
| RF-03 | Compute a trial balance and per-account statement from entries | 🔴 High | ✅ Implemented |
| RF-04 | Manage account holds with distinct expiry behaviour per hold reason | 🔴 High | ✅ Implemented |
| RF-05 | Compute available balance and authorise or decline a debit | 🔴 High | ✅ Implemented |
| RF-06 | Normalise and validate the five Pix key types | 🔴 High | ✅ Implemented |
| RF-07 | Build and parse the BR Code with a verified CRC-16 | 🔴 High | ✅ Implemented |
| RF-08 | Classify Pix rejection reasons by settlement stage and return obligation | 🔴 High | ✅ Implemented |
| RF-09 | Resolve DICT key ownership and portability claims | 🟡 Medium | ✅ Implemented |
| RF-10 | Compute Pix Cobrança fines and daily interest | 🟡 Medium | ✅ Implemented |
| RF-11 | Schedule Pix Automático and Pix Agendado payments | 🟡 Medium | ✅ Implemented |
| RF-12 | Compute boleto barcode and linha digitável check digits | 🔴 High | ✅ Implemented |
| RF-13 | Resolve the due-date factor across its 2025 rollover | 🔴 High | ✅ Implemented |
| RF-14 | Generate and verify CNAB 240 remittance files against their own trailers | 🔴 High | ✅ Implemented |
| RF-15 | Validate a PAN via Luhn and detect its card scheme | 🔴 High | ✅ Implemented |
| RF-16 | Pack and unpack ISO 8583 messages with primary and secondary bitmaps | 🔴 High | ✅ Implemented |
| RF-17 | Parse Mastercard and Visa network-private fields | 🟡 Medium | ✅ Implemented |
| RF-18 | Manage the card dispute cycle and 3-D Secure liability shift | 🟡 Medium | ✅ Implemented |
| RF-19 | Compute Price and SAC amortisation schedules | 🔴 High | ✅ Implemented |
| RF-20 | Compute the CET by bisection and IOF with its 365-day cap | 🔴 High | ✅ Implemented |
| RF-21 | Quote and convert FX with two-sided spreads and cross rates | 🟡 Medium | ✅ Implemented |
| RF-22 | Build, parse and translate SWIFT MT and ISO 20022 messages | 🟡 Medium | ✅ Implemented |
| RF-23 | Screen counterparties against sanctions lists with a tunable threshold | 🔴 High | ✅ Implemented |
| RF-24 | Compute Basel III capital ratios and IFRS 9 expected credit loss | 🟡 Medium | ✅ Implemented |
| RF-25 | Render a masked currency input and a Pix key field in the browser | 🟡 Medium | ✅ Implemented |
| RF-26 | Sign and verify webhook deliveries with key rotation | 🟡 Medium | ✅ Implemented |

---

</details>

## ⚡ Non-Functional Requirements

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| ID | Category | Requirement | Target |
|----|----------|-------------|--------|
| RNF-01 | ⚡ Performance | Money arithmetic must not allocate beyond a `long`/`bigint` per operation | No `BigDecimal`/`double` in the hot path |
| RNF-02 | 🎯 Correctness | Money allocation must not lose a minor unit across any split | Verified over 20,000 random amounts and weights |
| RNF-03 | 🎯 Correctness | The trial balance must total exactly zero in every currency | Verified over 2,000 random entries and reversals |
| RNF-04 | 🎯 Correctness | Amortisation schedules must close at exactly zero | Verified over 3,000 random loans |
| RNF-05 | 🎯 Correctness | FX round trips must not create or destroy value | Verified over 5,000 round trips through both sides of a quote |
| RNF-06 | 🔐 Security | Webhook signatures must be constant-time compared | `services/webhooks/src/signature.ts` |
| RNF-07 | 🔐 Security | XML parsing must refuse external entities | `xml/XmlParser` (ISO 20022) |
| RNF-08 | 🔐 Security | CSV export must guard against formula injection | `services/statements/src/csv.ts` |
| RNF-09 | 🔐 Security | PAN and PIN block must be masked in any log output | ISO 8583 message logging |
| RNF-10 | 🧩 Portability | No compiled dependency beyond the JDK and JUnit for the Java core | `pom.xml` — a single `junit-jupiter` test dependency |
| RNF-11 | 🧩 Portability | The browser layer must run with no build step | `index.html`/`admin.html` load ES modules directly |
| RNF-12 | 📏 Determinism | Identical inputs must always encode to identical check digits and messages | Property tests assert this across all check-digit schemes |
| RNF-13 | 🧪 Testability | Every algorithm is verified against a source of truth external to the implementation | Published test vectors, ISO registry values, arithmetic identities |
| RNF-14 | 📚 Maintainability | Each Java module has a single, stated responsibility and depends only on `numeraire-common` and, where needed, `numeraire-ledger`/`numeraire-accounts` | `pom.xml` module list and package structure |
| RNF-15 | ⏱️ Concurrency | End-to-end identifier generation must be collision-free under burst load | 50,000 generated in one minute, all distinct |
| RNF-16 | 🌍 Internationalisation | Currency handling must be correct for zero-, two-, three- and four-decimal currencies simultaneously | `Currencies` table (JPY, most ISO currencies, KWD, CLF) |

---

</details>

## 🗄️ Data Model

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

There is no database in this repository; the ledger's persistence model is **in-memory objects with
an append-only API**. The entity-relationship diagram below models the domain shape that `Ledger`,
`JournalEntry`, `Posting` and `BankAccount` express in code — the shape a schema would take if this
project added a store, which `ROADMAP.md` states plainly that it deliberately does not.

### Entity-Relationship Diagram

```mermaid
erDiagram
    LEDGER_ACCOUNT ||--o{ POSTING : "receives"
    JOURNAL_ENTRY ||--|{ POSTING : "contains"
    JOURNAL_ENTRY ||--o| JOURNAL_ENTRY : "reverses"
    BANK_ACCOUNT ||--|| LEDGER_ACCOUNT : "maps to"
    BANK_ACCOUNT ||--o{ HOLD : "carries"
    BANK_ACCOUNT ||--o{ CARD_TRANSACTION : "authorises"
    CARD_TRANSACTION ||--o| DISPUTE : "may raise"

    LEDGER_ACCOUNT {
        string accountCode PK "prefix-based roll-up"
        string accountType "asset/liability/equity/income/expense"
    }
    JOURNAL_ENTRY {
        string entryId PK "EntryId, ULID-based"
        date valueDate "counts for interest and period"
        datetime recordedAt "when the system learned of it"
        string reference "external id: Pix e2e id, card trace"
        string reverses FK "EntryId of the original, if a reversal"
    }
    POSTING {
        string entryId FK
        string accountCode FK
        string side "DEBIT or CREDIT"
        long minorUnits "signed amount, integer"
        string currency "ISO 4217 code"
        string narrative "optional line description"
    }
    BANK_ACCOUNT {
        string accountNumber PK "branch + account + check digit"
        string kind "conta corrente / conta de pagamento"
        string status "asymmetric blocking state"
    }
    HOLD {
        string holdId PK
        string reason "CARD_AUTHORISATION / JUDICIAL"
        long minorUnits "amount held"
        date expiresAt "null for judicial holds"
    }
    CARD_TRANSACTION {
        string traceNumber PK
        string pan "masked in any log"
        string processingCode
        string responseCode
    }
    DISPUTE {
        string disputeId PK
        string chargebackReason FK
        date deadline "dispute-cycle window"
    }
```

### In-memory structures and wire formats

| Structure / Format | Held or produced by | Notes |
|-----------|---------|-------|
| Append-only entry list | `Ledger` | No update or delete operation exists on the type |
| Balance-by-currency map | `JournalEntry.validated()` | Discarded after the balance check |
| Active-hold list | `BankAccount` | Iterated to compute available balance on every query |
| BR Code | `numeraire-pix` | EMV TLV string, `br.gov.bcb.pix` template, CRC-16 trailer |
| CNAB 240 | `numeraire-boleto`, `services/cnab` | Fixed-width records, self-checked counts and totals |
| ISO 8583 | `numeraire-cards` | Bitmap-prefixed message, LLVAR/LLLVAR fields |
| SWIFT MT | `numeraire-swift` | Five-block text structure, comma-decimal amounts |
| ISO 20022 | `numeraire-iso20022` | XML, control sums computed from content, not accepted |

---

</details>

## 🔄 System Flows

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Pix Payment Sequence

```mermaid
sequenceDiagram
    autonumber
    participant Payer as 🙍 Payer
    participant PSP1 as 🏦 Payer's PSP
    participant SPI as 🏛️ SPI (Central Bank)
    participant PSP2 as 🏦 Payee's PSP
    participant Payee as 🙎 Payee

    Payer->>PSP1: Scan BR Code (BrCode.parse)
    PSP1->>PSP1: Validate CRC-16 (Crc16)
    PSP1->>PSP1: Check available balance (BankAccount)
    alt Insufficient funds or held
        PSP1-->>Payer: RejectionReason (AM04 / SL02), BEFORE_SETTLEMENT
    else Funds available
        PSP1->>SPI: Submit with EndToEndId
        SPI->>PSP2: Route to creditor institution
        alt Creditor account blocked/closed
            PSP2-->>SPI: AC06 / AC07, AFTER_SETTLEMENT
            SPI-->>PSP1: Return owed (requiresReturn=true)
            PSP1-->>Payer: "Debited, will be refunded"
        else Settles
            PSP2->>Payee: Credit account (JournalEntry)
            PSP2-->>SPI: Confirmation
            SPI-->>PSP1: Confirmation
            PSP1-->>Payer: "Paid" receipt
        end
    end
```

### Boleto Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Registered: Registration created
    Registered --> AwaitingPayment: Barcode + linha digitável issued
    AwaitingPayment --> Paid: Payment matches DueDateFactor cycle
    AwaitingPayment --> Overdue: value date passes due date
    Overdue --> Paid: Late payment accepted
    Overdue --> Cancelled: Instructed cancellation
    AwaitingPayment --> Cancelled: Instructed cancellation
    Paid --> [*]
    Cancelled --> [*]

    note right of AwaitingPayment
        DueDateFactor resolved to the
        cycle nearest the reading date,
        because 1000 means both
        3 Jul 2000 and 22 Feb 2025
    end note
```

### Double-Entry Posting Flow

```mermaid
flowchart TD
    START(["Caller assembles JournalEntry.Builder"]) --> POST["debit() / credit() per account"]
    POST --> BUILD["build() invoked"]
    BUILD --> GROUP["validated(): sum signed minorUnits per CurrencyUnit"]
    GROUP --> CHECK{"every currency net == 0?"}
    CHECK -->|No| THROW["throw UnbalancedEntryException\nnames currency + exact difference"]
    CHECK -->|Yes| ENTRY["JournalEntry constructed, immutable"]
    ENTRY --> LEDGER["Ledger.record(entry)"]
    LEDGER --> TB["TrialBalance recomputed from all entries"]
    TB --> STMT["StatementLine rendered per account"]
    THROW --> REJECT(["Caller must fix postings and retry"])

    style START fill:#1565C0,color:#fff
    style THROW fill:#BF360C,color:#fff
    style ENTRY fill:#2E7D32,color:#fff
```

### Card Authorisation to Settlement

```mermaid
sequenceDiagram
    autonumber
    participant Card as 💳 Cardholder
    participant Merch as 🏪 Merchant
    participant Iss as 🏦 Issuer (numeraire-cards)
    participant Ledger as 📒 numeraire-ledger

    Card->>Merch: Present PAN
    Merch->>Iss: ISO 8583 0100 (Authorisation Request)
    Iss->>Iss: Pan.isValid() — Luhn check
    Iss->>Iss: CardScheme.detect() — Elo before Visa
    Iss->>Iss: BankAccount available balance check
    alt Declined
        Iss-->>Merch: 0110 with ResponseCode (decline)
    else Approved
        Iss->>Ledger: Hold placed (CARD_AUTHORISATION, 7-day expiry)
        Iss-->>Merch: 0110 Approved
        Note over Iss,Ledger: CardTransaction: authorisation event
        Merch->>Iss: Clearing file (batch)
        Iss->>Ledger: Hold released, JournalEntry posted
        Note over Iss,Ledger: CardTransaction: clearing event
        Iss->>Ledger: Settlement JournalEntry (issuer <-> scheme)
        Note over Iss,Ledger: CardTransaction: settlement event
    end
```

### CET / Amortisation Calculation

```mermaid
flowchart TD
    START(["Loan principal, rate, term, fees"]) --> SCHED{"Price or SAC?"}
    SCHED -->|Price| PRICE["Constant instalment"]
    SCHED -->|SAC| SAC["Constant amortisation"]
    PRICE --> LAST["Last instalment absorbs\naccumulated rounding"]
    SAC --> LAST
    LAST --> ZERO{"Balance == 0 exactly?"}
    ZERO -->|No| BUG["Test failure: a defect,\nnot a rounding residue"]
    ZERO -->|Yes| BISECT["TotalCost: solve IRR by bisection\nover the actual cash flow"]
    BISECT --> CET["CET"]

    style START fill:#1565C0,color:#fff
    style BUG fill:#BF360C,color:#fff
    style CET fill:#2E7D32,color:#fff
```

---

</details>

## 🔐 Security

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Implemented Controls

| Control | Implementation | Effect |
|---------|-----------------|--------|
| Constant-time signature comparison | `services/webhooks/src/signature.ts` | Prevents timing attacks against HMAC verification |
| Timestamp signed inside the payload | `services/webhooks/src/signature.ts` | A captured signature cannot be replayed against a different timestamp |
| Multi-key verification | `services/webhooks/src/signature.ts` | Key rotation has a safe overlap window |
| XML external entity refusal | `numeraire-iso20022/xml/XmlParser` | Refuses to resolve external entities while parsing pacs/camt/pain messages |
| PAN and PIN block masking | `numeraire-cards` ISO 8583 logging | Sensitive card data never appears in full in a log line |
| CSV formula-injection guarding | `services/statements/src/csv.ts` | Neutralises leading `=`, `+`, `-`, `@` without breaking legitimate negative amounts |
| Credential-free notifications | `services/notifications/src/notify.ts` | Templates are structurally incapable of embedding a password or token |
| Description escaping on statements | `web-js/src/statement.js` | A Pix payer controls the remittance line; it is escaped before rendering |
| Per-request ownership checks | `services/bff/src/api.ts` | Every request is checked against the resource's owning account, not just authenticated |
| FAPI-aligned Open Finance flow | `services/openfinance/src/fapi.ts` | Algorithm taken from registration (not the token), audience and lifetime window checked, PKCE enforced |

### Known Security Limitations

> [!WARNING]
> This project has no real cryptographic key material, no HSM integration, and no mutual-TLS
> termination. It checks the *rules* a secure system must satisfy; it does not implement the
> transport or key-custody infrastructure that would make those rules enforceable in production.

| Limitation | Risk | Mitigation path |
|------------|------|------------------|
| No JWS signature verification against real keys | A forged token would pass the structural checks in `fapi.ts` | Integrate an HSM or a managed key-management service before any real deployment |
| No mutual TLS | Nothing here terminates or verifies a client certificate | Terminate mTLS at a real gateway in front of the service layer |
| No persistent audit log | An in-memory ledger cannot be forensically replayed after a process restart | Add an append-only, tamper-evident store as the first piece of real infrastructure |
| No rate limiting on the BFF router | `packages/http/src/router.ts` orders routes but does not throttle | Add a token-bucket layer at the gateway |
| Sanctions screening threshold is illustrative | A production deployment must tune it against a real watchlist and false-positive budget | Calibrate `SanctionsScreening`'s threshold with compliance sign-off before use |
| No secrets management | Any key material used in tests is inline and non-production | Externalise to a vault before connecting to a real rail |
| Card PAN is a Java `String` in memory | Not held in a mutable, zeroable buffer | Move to a wipeable byte array if this becomes a real issuer |

---

</details>

## 🚀 Installation & Execution

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Prerequisites

```bash
# Java 21 or later
java -version

# Node 22.6 or later (for services-ts and web-js)
node --version

# Maven is not required to be pre-installed if using the wrapper;
# a system Maven works equally well
mvn -version
```

### Build

```bash
# From the repository root -- builds all 17 Java modules
mvn -o test

# Package the demo application into an executable jar
mvn -o package -DskipTests
```

### Execution

```bash
# Run the narrated CLI demonstration (Pix, ledger, refusals)
java -jar core-java/numeraire-app/target/numeraire.jar demo

# TypeScript services -- no build step, runs .ts directly
cd services-ts
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# Type-check without emitting
npm run typecheck

# Browser layer -- no bundler
cd ../web-js
node --test "tests/*.test.js"
# then open index.html (internet banking) or admin.html (operations console)
# directly in a browser -- both load ES modules with no server required
```

### Targets & Scripts

| Command | Location | Effect |
|---------|----------|--------|
| `mvn -o test` | repo root | Runs all 846 JUnit tests across 17 modules |
| `mvn -o package -DskipTests` | repo root | Builds `numeraire-app/target/numeraire.jar` |
| `npm test` | `services-ts/` | `node --test` over `packages/*/tests` and `services/*/tests` |
| `npm run typecheck` | `services-ts/` | `tsc --noEmit` |
| `npm test` | `web-js/` | `node --test tests/*.test.js` |

### Build Configuration

| Setting | Value | Source |
|---------|-------|--------|
| Java release | 21 | `pom.xml` → `maven.compiler.release` |
| JUnit version | 5.12.2 | `pom.xml` → `junit.version` property |
| Surefire plugin | 3.5.3 | `pom.xml` `pluginManagement` |
| Jar plugin | 3.4.1 | `pom.xml` `pluginManagement` |
| Node engine floor | ≥ 22.6 | `services-ts/package.json` → `engines.node` |
| Module type | ESM (`"type": "module"`) | both `services-ts/package.json` and `web-js/package.json` |

---

</details>

## 🧪 Automated Tests

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Test Architecture

```mermaid
flowchart LR
    subgraph JAVA["☕ Java — JUnit 5, 846 tests"]
        J1["Unit tests\nper class"]
        J2["Property tests\nrandom-input invariants"]
        J3["Vector tests\npublished check values"]
    end
    subgraph TS["🟦 TypeScript — node --test, 239 tests"]
        T1["Unit tests\nper service"]
        T2["Wire-format tests\nkernel money/currency"]
    end
    subgraph JS["🟨 JavaScript — node --test, 48 tests"]
        S1["DOM-adjacent unit tests\nmasking, escaping"]
    end

    J1 & J2 & J3 --> RESULT["mvn -o test exit code"]
    T1 & T2 --> RESULT2["npm test exit code"]
    S1 --> RESULT3["npm test exit code"]

    style JAVA fill:#1565C0,color:#fff
    style TS fill:#2E7D32,color:#fff
    style JS fill:#6A1B9A,color:#fff
```

### Test Suites by Module (Java, 846 tests total)

| Module | Tests | Focus |
|--------|-------|-------|
| `numeraire-common` | 53 | Money, 34 currencies, CPF/CNPJ/IBAN/BIC/ABA, ULID, calendars, day counts |
| `numeraire-ledger` | 27 | Balanced entries, append-only book, reversals, trial balance |
| `numeraire-accounts` | 23 | Holds, asymmetric blocking, check-digit schemes |
| `numeraire-pix` | 82 | Rejection reasons, key normalisation, BR Code, DICT, Cobrança, Saque/Troco |
| `numeraire-boleto` | 36 | Barcode, linha digitável, due-date factor rollover, payability |
| `numeraire-cards` | 137 | Luhn, scheme detection, ISO 8583, private fields, disputes, lifecycle |
| `numeraire-lending` | 56 | Price/SAC, CET, IOF, delinquency, provisioning |
| `numeraire-fx` | 35 | Quotes, spreads, crosses, forwards, Herstatt risk |
| `numeraire-swift` | 47 | MT block structure, MT103/MT202/MT940 |
| `numeraire-iso20022` | 119 | pacs/camt/pain, MT translation, schema checker |
| `numeraire-spb` | 29 | STR settlement window, Pix special return |
| `numeraire-sepa` | 33 | Mandate dormancy, sequence types, R-transactions |
| `numeraire-ach` | 46 | NACHA blocking, hash totals, SEC codes, Fedwire |
| `numeraire-treasury` | 20 | Liquidity ladder, reserve requirement, nostro |
| `numeraire-compliance` | 35 | Name matching, screening, structuring, velocity |
| `numeraire-regulatory` | 65 | Basel III, IFRS 9, LCR, NSFR, operational risk |
| `numeraire-app` | — | Demonstration only, no dedicated test class |

### TypeScript and JavaScript suites

| Suite | Tests | Focus |
|-------|-------|-------|
| `services/cnab` | 93 | Five bank dialects, remittance file, occurrence/return codes |
| `services/openfinance` | 56 | Consent lifecycle, resources, FAPI |
| `packages/http` + `services/bff` | 19 | Router specificity, ownership checks |
| `services/webhooks` | 17 | HMAC, retry policy |
| `services/statements` | 17 | OFX SGML, CSV guarding |
| `services/notifications` | 19 | Credential-free templates |
| `packages/kernel` | 14 | `bigint` money, currency table |
| `web-js` | 48 | Currency field, Pix key field, statement, maker-checker |

### Running the Tests

```bash
# All Java tests, all 17 modules
mvn -o test

# A single module
mvn -o test -pl core-java/numeraire-pix

# All TypeScript tests
cd services-ts && node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"

# All JavaScript tests
cd web-js && node --test "tests/*.test.js"
```

### Manual Acceptance Checklist

| # | Check | Expected Result |
|---|-------|------------------|
| 1 | Run `mvn -o test` from repo root | All 846 tests pass, build succeeds |
| 2 | Run the demo jar | Narrated walkthrough ends with a zero trial balance |
| 3 | Feed the IBAN validator the ISO 13616 registry's own examples | Each validates and its check digits recompute identically |
| 4 | Encode a boleto due 22 Feb 2025 and one due 3 Jul 2000 | Both produce factor `1000`; only the reading-date context disambiguates them |
| 5 | Open `index.html` in a browser with no server running | The page loads and the currency field masks input correctly |
| 6 | Open `admin.html` and submit an approval | Maker-checker flow requires a second approver before it completes |
| 7 | Run `npm test` in `services-ts` | All 239 tests pass |
| 8 | Run `npm test` in `web-js` | All 48 tests pass |

---

</details>

## 📊 Metrics & Monitoring

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Codebase Metrics

| Metric | Value | Source |
|--------|-------|--------|
| Total files (Java + TS + JS + config + docs) | 297 | Repository scan |
| Total automated tests | 1,133 | `846` Java + `239` TypeScript + `48` JavaScript |
| Java Maven modules | 17 (18 counting `numeraire-app` as a distinct deliverable) | `pom.xml` `<modules>` |
| Java source files (excluding tests) | ~140 | `core-java/*/src/main/java` |
| TypeScript source files | ~24 | `services-ts/**/*.ts` (excluding tests) |
| JavaScript source files | 4 | `web-js/src/*.js` |
| Currencies modelled | 34 | `Currencies` |
| Pix rejection codes modelled | 29 | `RejectionReason` |
| Day-count conventions | 6 | `numeraire-common/time` |
| ISO 20022 message classes | 10 | `numeraire-iso20022` |
| CNAB bank dialects | 5 | `services-ts/services/cnab/src/banks` |

### Runtime Signals (what a real deployment would need to watch)

| Signal | Where it would come from | Why it matters |
|--------|---------------------------|-----------------|
| Trial balance per currency | `TrialBalance` | Must be exactly zero; any drift indicates a defect, not noise to smooth over |
| Pix rejection rate by `Stage` | `RejectionReason` classification | A rising `AFTER_SETTLEMENT` rate means growing return volume, not just failures |
| CET distribution across issued loans | `TotalCost` | Regulatory disclosure and portfolio-risk signal |
| Hold-to-release latency | `Hold` / `AccountStatus` | Card holds should release at or before their 7-day expiry |
| MT/ISO 20022 translation loss events | `MtTranslator` | Every reported loss is a data-quality signal for the sending system |
| Webhook delivery retry rate | `services/webhooks/delivery.ts` | A rising retry rate flags a failing receiver before it is reported |

### Diagnostic Commands

```bash
# Count @Test annotations (an approximation of test count)
grep -rho "@Test" core-java | wc -l

# Run one module's tests with verbose output
mvn -o test -pl core-java/numeraire-ledger -Dsurefire.printSummary=true

# List declared Maven modules
grep '<module>' pom.xml
```

### Standardised Result Codes

| Code family | Meaning | Example |
|-------------|---------|---------|
| ISO 20022 external reason codes | Why a message was rejected or returned | `ReasonCode` (`numeraire-iso20022`) |
| Pix rejection reasons | ISO 20022-derived four-character codes | `RejectionReason` (`numeraire-pix`) |
| ISO 8583 response codes | Card authorisation disposition | `ResponseCode` (`numeraire-cards`) |
| NACHA return codes | Why an ACH entry was returned | `ReturnCode` (`numeraire-ach`) |
| SEPA R-transactions | Reject / Return / Refund / Reversal / Refusal | `RTransaction` (`numeraire-sepa`) |
| CNAB occurrence codes | Why a boleto registration or payment was rejected | `services/cnab/src/occurrence.ts` |

---

</details>

## ⚠️ Known Limitations

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

> [!IMPORTANT]
> `ROADMAP.md` is the authoritative source for this section. Every limitation listed there is
> **absent by design**, not by omission — the project's stated purpose is the domain arithmetic, not
> the infrastructure a live deployment would need around it.

| Category | Issue | Status |
|----------|-------|--------|
| Persistence | No database; state lives only in memory for the lifetime of a process | ➕ Intentional |
| Networking | No HTTP server bound to a port, no message broker, no live counterparty connection | ➕ Intentional |
| Cryptography | No real key material, no HSM integration, no verified JWS/mTLS | ➕ Intentional |
| Certification | No Open Finance Brasil conformance, Pix homologation, or card-scheme certification | ➕ Intentional |
| File count | Repository sits at 297 files against an original brief target of 2,000+ | ⚠️ Open |
| MT translation coverage | 4 of 11 declared MT⇄ISO 20022 equivalences implemented (MT101, MT103RETN, MT104, MT192, MT196, MT295, MT900 remain) | ⚠️ Open |
| ISO 20022 catalogue | 10 of 28 catalogued message types implemented as classes | ⚠️ Open |
| Card network coverage | Only Mastercard and Visa private-field formats modelled | ⚠️ Open |
| Deployment | No production deployment/container workflow; GitHub Actions CI is defined in `.github/workflows/ci.yml` | ⚠️ Open |
| Numeraire-app tests | The CLI demo module has no dedicated JUnit test class of its own | ⚠️ Open |
| Sanctions data | Screening logic is real; the underlying watchlist data is illustrative, not a live feed | ➕ Intentional |
| UI framework | Browser layer intentionally has none; this is a design choice already fixed | ✅ Fixed (by design) |

> [!TIP]
> The single highest-value next step, per `ROADMAP.md`'s own account of the remaining gap, is
> continuing the per-bank and per-network modelling pattern that already exists for CNAB and card
> private fields — extending it to the seven remaining MT message types and the eighteen remaining
> ISO 20022 message classes, rather than adding generic configuration that the domain has already
> shown cannot express these differences.

---

</details>

---

<div align="center">

---

### 💰 Numeraire

*The unit everything else is expressed in.*

![Made with](https://img.shields.io/badge/Made%20with-Java%20%7C%20TypeScript%20%7C%20JavaScript-005CA5?style=flat-square)
![Tests](https://img.shields.io/badge/Tests-1%2C126%20passing-10B981?style=flat-square)
![No Framework](https://img.shields.io/badge/Infrastructure-None%2C%20by%20design-6A1B9A?style=flat-square)
![Roadmap](https://img.shields.io/badge/Honesty-ROADMAP.md-FF6B35?style=flat-square)

<br/>

```
"Money that exists and is spoken for is not the same as money that is not there —
 and a ledger that cannot say which is not a ledger."
```

</div>
