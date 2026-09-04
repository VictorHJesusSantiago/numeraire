# numeraire — services

The TypeScript layer. Node's own type stripping, its own test runner, and nothing else: no
`tsc` in the loop, no bundler, no framework, no dependencies at all.

```bash
node --test "packages/*/tests/*.test.ts" "services/*/tests/*.test.ts"   # 81 tests
npx tsc --noEmit                                                        # typecheck, if available
```

Node 22.6 or later. The `.ts` files run directly.

## Erasable syntax only

`tsconfig.json` sets `erasableSyntaxOnly`, which forbids every TypeScript construct that emits
runtime code: `enum`, parameter properties, `namespace`, and `import =`. That is not a style
preference — those constructs cannot be type-stripped, so a file using one fails to run at all
under Node's loader.

The practical effect is that an enum is a `const` object plus a union type, and a constructor
assigns its fields explicitly. Both are slightly more typing and both survive the erasure.

## Money crosses the boundary as a string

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

## What is here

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

## Layout

```
packages/
  kernel/       money, currencies, the wire format
services/
  webhooks/     signing, verification, delivery policy
  openfinance/  the consent lifecycle, the data APIs, the FAPI profile
  cnab/         fixed-width records, the remittance file, occurrence codes
```
