import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  AUTHORISATION_WINDOW_SECONDS,
  authorise,
  authorises,
  ConsentError,
  consume,
  createConsent,
  effectiveStatus,
  isExpired,
  MAXIMUM_VALIDITY_SECONDS,
  reject,
  remainingSeconds,
  revoke,
  type Consent,
  type Permission,
} from "../src/consent.ts";

const NOW = 1_772_000_000;
const PERMISSIONS: Permission[] = [
  "ACCOUNTS_READ",
  "ACCOUNTS_BALANCES_READ",
  "RESOURCES_READ",
];

function pending(overrides: Partial<Parameters<typeof createConsent>[0]> = {}): Consent {
  return createConsent({
    consentId: "urn:numeraire:8f2c1e5a",
    permissions: PERMISSIONS,
    loggedUserDocument: "52998224725",
    now: NOW,
    ...overrides,
  });
}

describe("creating a consent", () => {
  it("starts unauthorised, because the customer has not seen it yet", () => {
    // Treating creation as authorisation means data flows on a consent the customer never saw.
    const consent = pending();
    assert.equal(consent.status, "AWAITING_AUTHORISATION");
    assert.equal(
      authorises(consent, "ACCOUNTS_READ", NOW).allowed,
      false,
      "nothing may be read yet",
    );
  });

  it("refuses a consent that grants nothing", () => {
    assert.throws(
      () => pending({ permissions: [] }),
      (error: unknown) => error instanceof ConsentError && error.code === "NO_PERMISSIONS",
    );
  });

  it("refuses a duplicated permission", () => {
    assert.throws(
      () => pending({ permissions: ["ACCOUNTS_READ", "ACCOUNTS_READ"] }),
      (error: unknown) => error instanceof ConsentError && error.code === "DUPLICATE_PERMISSIONS",
    );
  });

  it("caps validity at twelve months", () => {
    // A consent cannot be written to last indefinitely, which is what every party other than the
    // customer would prefer.
    const justInside = pending({ expiresAt: NOW + MAXIMUM_VALIDITY_SECONDS });
    assert.equal(justInside.expiresAt, NOW + MAXIMUM_VALIDITY_SECONDS);

    assert.throws(
      () => pending({ expiresAt: NOW + MAXIMUM_VALIDITY_SECONDS + 1 }),
      (error: unknown) => error instanceof ConsentError && error.code === "VALIDITY_TOO_LONG",
    );
  });

  it("refuses an expiry in the past", () => {
    assert.throws(
      () => pending({ expiresAt: NOW - 1 }),
      (error: unknown) => error instanceof ConsentError && error.code === "ALREADY_EXPIRED",
    );
  });

  it("allows a consent with no expiry, which runs until it is revoked", () => {
    const consent = pending({ expiresAt: null });
    assert.equal(consent.expiresAt, null);
    assert.equal(remainingSeconds(consent, NOW), null);
    assert.equal(isExpired(consent, NOW + MAXIMUM_VALIDITY_SECONDS * 10), false);
  });
});

describe("authorising", () => {
  it("the customer authorises and the data starts flowing", () => {
    const consent = authorise(pending(), NOW + 30);
    assert.equal(consent.status, "AUTHORISED");
    assert.deepEqual(authorises(consent, "ACCOUNTS_READ", NOW + 30), { allowed: true });
  });

  it("the authorisation window closes after sixty minutes", () => {
    // Dead rather than pending forever. A consent left open for a week and completed then is not
    // an authorisation the customer would recognise.
    const consent = pending();
    assert.doesNotThrow(() => authorise(consent, NOW + AUTHORISATION_WINDOW_SECONDS));

    assert.throws(
      () => authorise(consent, NOW + AUTHORISATION_WINDOW_SECONDS + 1),
      (error: unknown) =>
        error instanceof ConsentError && error.code === "AUTHORISATION_WINDOW_CLOSED",
    );
  });

  it("a consent cannot be authorised twice", () => {
    const consent = authorise(pending(), NOW + 30);
    assert.throws(
      () => authorise(consent, NOW + 60),
      (error: unknown) => error instanceof ConsentError && error.code === "NOT_PENDING",
    );
  });
});

describe("the check that runs on every request", () => {
  const consent = authorise(pending({ expiresAt: NOW + 86_400 }), NOW + 30);

  it("requires all three conditions, every time", () => {
    // Checking only that the consent exists is the data-protection incident nobody notices,
    // because the data flows and nothing errors.
    assert.deepEqual(authorises(consent, "ACCOUNTS_READ", NOW + 100), { allowed: true });

    const missing = authorises(consent, "LOANS_READ", NOW + 100);
    assert.equal(missing.allowed, false);
    assert.equal(missing.allowed === false && missing.code, "PERMISSION");

    const expired = authorises(consent, "ACCOUNTS_READ", NOW + 86_400);
    assert.equal(expired.allowed, false);
    assert.equal(expired.allowed === false && expired.code, "EXPIRED");
  });

  it("expiry takes effect at the second it happens, not when a batch runs", () => {
    // A consent that expired an hour ago must stop working an hour ago.
    assert.equal(authorises(consent, "ACCOUNTS_READ", NOW + 86_399).allowed, true);
    assert.equal(authorises(consent, "ACCOUNTS_READ", NOW + 86_400).allowed, false);
  });

  it("the reported status accounts for expiry, not just the stored value", () => {
    // Reporting the stored value tells the customer their data is still being shared when it is
    // not, or the reverse.
    assert.equal(consent.status, "AUTHORISED");
    assert.equal(effectiveStatus(consent, NOW + 100), "AUTHORISED");
    assert.equal(effectiveStatus(consent, NOW + 86_400), "REJECTED");
  });

  it("counts down the time remaining", () => {
    assert.equal(remainingSeconds(consent, NOW + 30), 86_370);
    assert.equal(remainingSeconds(consent, NOW + 86_400), 0);
    assert.equal(remainingSeconds(consent, NOW + 999_999), 0, "never negative");
  });
});

describe("ending a consent", () => {
  it("revocation is terminal and cannot be undone by the institution", () => {
    // Withdrawal has to mean something: a new consent must be created and authorised afresh.
    const revoked = revoke(authorise(pending(), NOW + 30), NOW + 100);

    assert.equal(revoked.status, "REJECTED");
    assert.equal(revoked.rejectionReason, "CUSTOMER_MANUALLY_REVOKED");
    assert.equal(authorises(revoked, "ACCOUNTS_READ", NOW + 200).allowed, false);

    assert.throws(
      () => authorise(revoked, NOW + 200),
      (error: unknown) => error instanceof ConsentError && error.code === "NOT_PENDING",
    );
    assert.throws(
      () => revoke(revoked, NOW + 300),
      (error: unknown) => error instanceof ConsentError && error.code === "ALREADY_TERMINAL",
    );
  });

  it("a pending consent can be rejected before it is ever authorised", () => {
    const rejected = reject(pending(), "CUSTOMER_DECLINED", NOW + 60);
    assert.equal(rejected.status, "REJECTED");
    assert.equal(rejected.rejectionReason, "CUSTOMER_DECLINED");
  });

  it("a one-off consent is consumed and stops working", () => {
    const consumed = consume(authorise(pending(), NOW + 30), NOW + 100);
    assert.equal(consumed.status, "CONSUMED");

    const result = authorises(consumed, "ACCOUNTS_READ", NOW + 200);
    assert.equal(result.allowed, false);
    assert.equal(result.allowed === false && result.code, "STATUS");
  });

  it("only an authorised consent can be consumed", () => {
    assert.throws(
      () => consume(pending(), NOW + 30),
      (error: unknown) => error instanceof ConsentError && error.code === "NOT_AUTHORISED",
    );
  });

  it("every transition records when it happened", () => {
    // The institution has to be able to prove afterwards that the data flowed against a consent
    // that was valid at the time.
    const created = pending();
    const authorised = authorise(created, NOW + 30);
    const revoked = revoke(authorised, NOW + 500);

    assert.equal(created.statusUpdatedAt, NOW);
    assert.equal(authorised.statusUpdatedAt, NOW + 30);
    assert.equal(revoked.statusUpdatedAt, NOW + 500);
    assert.equal(revoked.createdAt, NOW, "creation time never moves");
  });

  it("transitions do not mutate the consent they came from", () => {
    // The audit trail depends on the earlier states still being what they were.
    const created = pending();
    authorise(created, NOW + 30);
    assert.equal(created.status, "AWAITING_AUTHORISATION");
  });
});
