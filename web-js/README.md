<div align="center">

[English](README.md) · [Português](README_PT.md) · [Español](README_ES.md)

# Numeraire Web Banking Client

![Stack](https://img.shields.io/badge/Stack-JavaScript%20ES%20modules-005CA5?style=for-the-badge)

*Plain JavaScript internet-banking interface. The page uses ES modules without a framework, build step, or runtime dependencies; its pure-data modules are tested with Node.*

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

Plain JavaScript internet-banking interface. The page uses ES modules without a framework, build step, or runtime dependencies; its pure-data modules are tested with Node.

### Source README introduction

<details>
<summary>Original project notes</summary>

#### Original README introduction: numeraire — web

Internet banking in plain JavaScript. No framework, no build step, no dependencies: the page is
`<script type="module">` and the files in `src/`, and it opens straight from the filesystem.

```bash
node --test "tests/*.test.js"   # 32 tests
open index.html                  # or double-click it
```

The modules are pure functions over plain data, so they are tested in Node without a browser or a
DOM implementation. The only part that touches the DOM is `attachMoneyInput`, and it is deliberately
thin.

</details>


### 🎯 System Objectives

| Objective | Description |
|---|---|
| Component scope | Plain JavaScript internet-banking interface. The page uses ES modules without a framework, build step, or runtime dependencies; its pure-data modules are tested with Node. |
| Integration | Uses the package interfaces and dependencies documented by this component. |

</details>


## 🏗️ System Architecture

<details>
<summary>Click to expand / collapse this section</summary>

The component follows its package boundary and integrates with the parent repository through documented dependencies and contracts.

### Module Diagram

```mermaid
flowchart TB
  Caller["User or caller"] --> Component["Numeraire Web Banking Client"]
  Component --> Core["Banking interface"]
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
<tr><td>Application</td><td>JavaScript ES modules, Node.js test runner</td><td>See package manifest</td><td>Run this component</td></tr>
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
numeraire/web-js/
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
| `Banking interface` | Component responsibility identified in the package documentation. |
| `pure-data modules` | Component responsibility identified in the package documentation. |
| `money input behavior` | Component responsibility identified in the package documentation. |
| `browser entry point` | Component responsibility identified in the package documentation. |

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

JavaScript ES modules, Node.js test runner

### Build

```sh
node --test "tests/*.test.js"
```

### Execution

```sh
node --test "tests/*.test.js"
Open index.html in a browser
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

### The currency field

Every Brazilian internet banking screen has one and most get it wrong.

The behaviour people expect is not "a text box that accepts numbers". It is a field that **fills
from the right**: typing 1, then 2, then 3 gives `R$ 0,01`, `R$ 0,12`, `R$ 1,23`. The decimal
separator is never typed, because there is nowhere for the cursor to go.

That framing is what makes it correct. **The state is an integer number of centavos**; the string
is a rendering of it; every keystroke transforms the integer. The usual implementation keeps the
string as state and patches it up after each edit, which is where the familiar bugs come from:

- a cursor that jumps to the end unpredictably
- a comma that can be deleted, leaving `R$ 12345`
- a paste that produces `R$ 1,2,3`
- backspace over the separator doing nothing, or deleting it, or moving the caret somewhere strange

None of those are reachable here, because there is no string to corrupt. Pasting `R$ 1.234,56`,
`1234.56`, `1234,56` or `123456` gives the same value: the digits in order are the amount in
centavos, which is the same answer for every form.

The cursor is forced to the end after every change. That would be wrong almost anywhere else and is
right here, because the field fills from the right and there is no other meaningful position.

Grouping is built by hand rather than through `Intl.NumberFormat`, so the field looks the same on
every machine rather than following whatever ICU data the browser shipped with.

### The statement

The running balance is computed **backwards** from the closing figure, which is the number already
on the screen. A statement is shown newest first and each line carries the balance *after* its
movement, so working forwards from an opening balance means reversing the list twice.

The arithmetic is the mirror of the forward pass, and getting the sign backwards produces a
statement whose lines are individually plausible and whose oldest balance is wrong by twice the
total movement — which nobody notices until a customer adds it up. There is a property test that
each line follows from the one before it.

Descriptions are escaped. A Pix payer chooses what the remittance line says, so it is
attacker-controlled text arriving in a page, and there is a test that `<img src=x onerror=...>`
comes out inert. The ampersand is replaced first, or the ampersand of an escaped bracket is escaped
again and the markup reappears.

### The Pix key field

The same rules as the Java core, duplicated deliberately: a payer typing a key wants to be told
immediately what kind it is and whether it looks wrong. Waiting for a round trip to discover a
missing digit makes the field feel broken and people abandon the transfer.

The server checks again and the server's answer is the one that counts. This is a courtesy, not a
control — and the CPF and CNPJ check digits are tested against the same vectors the Java tests use,
so the two cannot drift apart.

Eleven digits that fail the CPF checksum are read as a phone number. That is the one genuinely
ambiguous case in the scheme, and nothing in the string can do better.

### Layout

```
src/
  money-input.js   the currency field: an integer wearing a mask
  pix-key.js       key classification and the CPF and CNPJ check digits
  statement.js     the backwards running balance, formatting, escaping
tests/
index.html         the page
```


---

<div align="center">

### Numeraire Web Banking Client

*Component documentation*

</div>
