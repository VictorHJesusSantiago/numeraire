<div align="center">

[English](README.md) · [Português](README_PT.md) · [Español](README_ES.md)

# Numeraire TypeScript Services

![Stack](https://img.shields.io/badge/Stack-Node.js%2022.6+-005CA5?style=for-the-badge)

*TypeScript service layer for Numeraire. It runs on Node's native type stripping without a framework, bundler, or runtime dependency; the README documents Node-based tests and optional TypeScript type checking.*

</div>

---


## 📑 Table of Contents

<details>
<summary>Click to expand / collapse this section</summary>

- [Overview](#overview)
- [System Architecture](#system-architecture)
- [Technology Stack](#technology-stack)
- [Design Patterns Applied](#design-patterns-applied)
- [Project Structure](#project-structure)
- [System Modules](#system-modules)
- [Business Rules](#business-rules)
- [Functional Requirements](#functional-requirements)
- [Non-Functional Requirements](#non-functional-requirements)
- [Data Model](#data-model)
- [System Flows](#system-flows)
- [Security](#security)
- [Installation & Execution](#installation-execution)
- [Automated Tests](#automated-tests)
- [Metrics & Monitoring](#metrics-monitoring)
- [Known Limitations](#known-limitations)

</details>


## 🌟 Overview

<details>
<summary>Click to expand / collapse this section</summary>

TypeScript service layer for Numeraire. It runs on Node's native type stripping without a framework, bundler, or runtime dependency; the README documents Node-based tests and optional TypeScript type checking.

### Source README introduction

<details>
<summary>Original project notes</summary>

#### Original README introduction: numeraire — services

The TypeScript layer. Node's own type stripping, its own test runner, and nothing else: no
`tsc` in the loop, no bundler, no framework, no dependencies at all.

```bash
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"   # 81 tests
npx tsc --noEmit                                                        # typecheck, if available
```

Node 22.6 or later. The `.ts` files run directly.

</details>


### 🎯 System Objectives

| Objective | Description |
|---|---|
| Component scope | TypeScript service layer for Numeraire. It runs on Node's native type stripping without a framework, bundler, or runtime dependency; the README documents Node-based tests and optional TypeScript type checking. |
| Integration | Uses the package interfaces and dependencies documented by this component. |

</details>


## 🏗️ System Architecture

<details>
<summary>Click to expand / collapse this section</summary>

The component follows its package boundary and integrates with the parent repository through documented dependencies and contracts.

### Module Diagram

```mermaid
flowchart TB
  Caller["User or caller"] --> Component["Numeraire TypeScript Services"]
  Component --> Core["Service modules"]
  Component --> Dependencies["Documented dependencies"]
```

### Architecture Layers

```mermaid
flowchart LR
  UI[Interface] --> App[Application] --> Core[Component] --> Ext[Dependencies]
```

</details>


## 🛠️ Technology Stack

<details>
<summary>Click to expand / collapse this section</summary>

<table>
<tr><th>Layer</th><th>Technology</th><th>Version</th><th>Purpose</th></tr>
<tr><td>Application</td><td>Node.js 22.6+, TypeScript erasable syntax</td><td>See package manifest</td><td>Run this component</td></tr>
</table>

Verify exact versions in the manifest and existing build notes.

</details>


## 🎨 Design Patterns Applied

<details>
<summary>Click to expand / collapse this section</summary>

| Pattern | Where | Rationale |
|---|---|---|
| Component separation | Package modules | Keeps this package scope identifiable. |
| Input validation | Contract boundaries, where present | Rejects invalid values before processing. |

</details>


## 📁 Project Structure

<details>
<summary>Click to expand / collapse this section</summary>

```text
numeraire/services-ts/
├── source code and package manifest
├── configuration and tests, when present
├── README.md
├── README_PT.md
└── README_ES.md
```

</details>


## 📦 System Modules

<details>
<summary>Click to expand / collapse this section</summary>

| Module | Responsibility |
|---|---|
| `Service modules` | Component responsibility identified in the package documentation. |
| `native TypeScript execution` | Component responsibility identified in the package documentation. |
| `Node test runner` | Component responsibility identified in the package documentation. |
| `type-check configuration` | Component responsibility identified in the package documentation. |

</details>


## 💼 Business Rules

<details>
<summary>Click to expand / collapse this section</summary>

| ID | Rule | Enforcement |
|---|---|---|
| BR-01 | Validate input against the component contract. | Relevant module or validator. |
| BR-02 | Use only documented integrations and configuration. | Package boundary. |

</details>


## ✅ Functional Requirements

<details>
<summary>Click to expand / collapse this section</summary>

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-01 | Perform the primary workflow described in this README. | High | See implementation |
| FR-02 | Integrate through the documented package interfaces. | High | Documented |

</details>


## ⚡ Non-Functional Requirements

<details>
<summary>Click to expand / collapse this section</summary>

| ID | Category | Requirement | Target |
|---|---|---|---|
| NFR-01 | Compatibility | Use runtime versions declared by the manifest. | Package manifest |
| NFR-02 | Security | Keep credentials outside source files. | Environment configuration |

</details>


## 🗄️ Data Model

<details>
<summary>Click to expand / collapse this section</summary>

The data representation depends on this component. Its authoritative types and contracts are in the package source.

### Entity-Relationship Diagram

```mermaid
erDiagram
  COMPONENT ||--o{ INPUT : accepts
  COMPONENT ||--o{ RESULT : produces
  INPUT {
    string payload
  }
  RESULT {
    string status
  }
```

</details>


## 🔄 System Flows

<details>
<summary>Click to expand / collapse this section</summary>

The diagram shows a general component interaction; consult the package routes and operations for exact behavior.

```mermaid
sequenceDiagram
autonumber
actor Caller
participant Component
participant Dependency
Caller->>Component: Send input
Component->>Component: Validate and process
Component->>Dependency: Use documented contract, when needed
Dependency-->>Component: Result
Component-->>Caller: Response
```

</details>


## 🔐 Security

<details>
<summary>Click to expand / collapse this section</summary>

Review endpoints, credentials, and permissions before exposing this component.

### Implemented Controls

| Control | Implementation | Effect |
|---|---|---|
| Input validation | See package contracts | Limits malformed input. |
| Secret handling | External configuration, when applicable | Keeps deployment credentials out of source. |

### Known Security Limitations

> [!WARNING]
> Security also depends on the parent application and its deployment boundary.

</details>


## 🚀 Installation & Execution

<details>
<summary>Click to expand / collapse this section</summary>

### Prerequisites

Node.js 22.6+, TypeScript erasable syntax

### Build

```sh
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"
```

### Execution

```sh
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"
npx tsc --noEmit
```

Run commands from this package directory unless a command says to use the parent workspace.

</details>


## 🧪 Automated Tests

<details>
<summary>Click to expand / collapse this section</summary>

Use the test commands documented by this package or its parent workspace. Documented test commands were not run as part of this README update.

### Test Architecture

Inspect this package and parent workspace test folders for suite boundaries.

</details>


## 📊 Metrics & Monitoring

<details>
<summary>Click to expand / collapse this section</summary>

| Signal | Source |
|---|---|
| Runtime status | Process output or health endpoint, if present |
| Test results | Package test reports, if present |
| Diagnostics | Application logs |

</details>


## ⚠️ Known Limitations

<details>
<summary>Click to expand / collapse this section</summary>

> [!IMPORTANT]
> This page covers the component, not every capability of its parent repository.

| Category | Issue | Status |
|---|---|---|
| Integration | External services may require environment-specific settings. | Verify locally |
| Scope | Shared behavior is documented by the parent project. | Intentional |

> [!TIP]
> Review the parent README and package manifest before deployment.

</details>


---

### Erasable syntax only

`tsconfig.json` sets `erasableSyntaxOnly`, which forbids every TypeScript construct that emits
runtime code: `enum`, parameter properties, `namespace`, and `import =`. That is not a style
preference — those constructs cannot be type-stripped, so a file using one fails to run at all
under Node's loader.

The practical effect is that an enum is a `const` object plus a union type, and a constructor
assigns its fields explicitly. Both are slightly more typing and both survive the erasure.

### Money crosses the boundary as a string

This is the rule the whole layer is built around.

```ts
toWire(amount)   // { minorUnits: "123456789012345678", currency: "BRL" }
```

JSON has one number type and it is a double. `JSON.parse('{"amount":0.1}')` gives
0.1000000000000000055, and `123456789012345678` does not survive the round trip at all. The failure
depends on the size of the amount, so it passes every test written with small numbers and appears
in production on the largest payments.

So amounts are `bigint` minor units in memory and strings on the wire. `number` is not used for
money anywhere in this layer, and the kernel's test asserts that two amounts one centavo apart
collapse onto the same double — including the literal written in the test file, which is rounded
too.

The kernel duplicates the Java core's currency table rather than fetching it. A statement service
that cannot format an amount when the core is unreachable is a statement service that fails at
exactly the wrong moment. The two tables must agree, and a test in each keeps them agreeing.

### What is here

### `packages/kernel`

Money as `bigint` minor units, the currency table with pinned scales, allocation that loses
nothing, and the wire format. Held to the same 20,000-case allocation property as the Java core.

### `services/webhooks`

Signing and verifying deliveries, and deciding when to retry.

Three things make a webhook signature work, and all three are omitted regularly: the **timestamp is
inside the signed payload**, so a captured delivery cannot be replayed forever; comparison is
**constant-time**, because `===` leaks through timing how many leading bytes were right; and
**several keys verify at once**, because rotation otherwise has no safe window and so nobody
rotates.

The retry policy backs off exponentially with **jitter both ways**. Every sender retrying at
exactly 1, 2, 4 and 8 seconds means the endpoint comes back up and is immediately flattened by the
whole retry fleet arriving together. A 410 stops immediately: retrying an endpoint that has said it
is gone is a denial of service against a customer who already told you.

### `services/openfinance`

The Open Finance Brasil consent lifecycle. Four rules that a naive implementation gets wrong, each
with a test: a consent **starts unauthorised**; the authorisation window **closes after sixty
minutes**; validity is **capped at twelve months**; and rejection and revocation are **terminal**.

The authorisation check runs on **every request**, not once per session, and tests all three
conditions — authorised, not expired, carrying this specific permission. Checking only that the
consent exists is the data-protection incident nobody notices, because the data flows and nothing
errors.

Around it sits the **FAPI security profile** and dynamic client registration. Ordinary OAuth was
written for a photo-sharing site; FAPI is the profile that makes it safe for money, and every rule
it adds closes one attack. The theme is **binding** — the request to the client, the token to the
channel, the consent to the request — and the sharpest case is the algorithm: a verifier that reads
the algorithm out of the header it is verifying will accept whatever the attacker chose, including
`none`. It comes from the registration instead. So do the redirect URIs, which come from the
directory-issued software statement rather than from the registering firm, because that is the
field an attacker most wants to control. The lifetime window is checked as well as present: a
window of a year is a request replayable for a year.

### `services/cnab`

Fixed-width CNAB 240: the remittance file a company sends its bank, and the occurrence codes the
return file answers with.

Every line is exactly 240 characters with no delimiters, so a field one character wrong shifts
everything after it. Numeric fields pad left with zeros and alphanumeric right with spaces; a value
longer than its field is an **error, never a truncation**, because silently cutting produces a
valid file with a wrong account number in it. A gap or an overlap in a layout fails when the record
is assembled rather than when the bank rejects it two days later.

The trailers carry counts and totals computed **from the records actually written**. Passing them
in would produce a check that agrees with whatever mistake the caller made.

The occurrence codes divide into accepted, permanently rejected and transiently rejected, and an
unrecognised code is **never** treated as success — each bank adds its own beyond FEBRABAN's, and
defaulting an unfamiliar one to success pays nothing while reporting that it paid.

### Layout

```
packages/
  kernel/       money, currencies, the wire format
services/
  webhooks/     signing, verification, delivery policy
  openfinance/  the consent lifecycle, the data APIs, the FAPI profile
  cnab/         fixed-width records, the remittance file, occurrence codes
```


---

<div align="center">

### Numeraire TypeScript Services

*Component documentation*

</div>
