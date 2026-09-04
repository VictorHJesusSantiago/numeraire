import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import { authorise, createConsent, type Consent, type Permission } from "../src/consent.ts";
import {
  DEFAULT_PAGE_SIZE,
  listAccounts,
  listTransactions,
  MAXIMUM_PAGE_SIZE,
  paginate,
  readBalance,
  requirePermission,
  requireValidPeriod,
  ResourceError,
  type AccountResource,
  type ResourceStore,
  type TransactionResource,
} from "../src/resources.ts";

const NOW = 1_772_000_000;

const ACCOUNT: AccountResource = {
  accountId: "acc-1",
  brandName: "numeraire",
  companyCnpj: "11222333000181",
  type: "CONTA_DEPOSITO_A_VISTA",
  compeCode: "341",
  branchCode: "0001",
  number: "12345678",
  checkDigit: "9",
  currency: "BRL",
};

function transactions(count: number): TransactionResource[] {
  return Array.from({ length: count }, (unused, index) => ({
    transactionId: `tx-${index}`,
    completedAuthorisedPaymentType: "TRANSACAO_EFETIVADA",
    creditDebitType: index % 2 === 0 ? "CREDITO" : "DEBITO",
    transactionName: `Movimento ${index}`,
    type: "PIX",
    amount: { amount: "100.00", currency: "BRL" },
    transactionDateTime: "2026-03-10T14:32:00Z",
  })) as TransactionResource[];
}

const store: ResourceStore = {
  accounts: () => [ACCOUNT],
  balance: (accountId) =>
    accountId === "acc-1"
      ? {
          availableAmount: { amount: "2461.50", currency: "BRL" },
          blockedAmount: { amount: "2000.00", currency: "BRL" },
          automaticallyInvestedAmount: { amount: "0.00", currency: "BRL" },
          updateDateTime: "2026-03-10T14:32:00Z",
        }
      : undefined,
  transactions: () => transactions(60),
};

function consentWith(permissions: Permission[]): Consent {
  return authorise(
    createConsent({
      consentId: "urn:numeraire:1",
      permissions,
      loggedUserDocument: "52998224725",
      now: NOW,
      expiresAt: NOW + 86_400,
    }),
    NOW,
  );
}

describe("the response envelope", () => {
  it("every response carries data, links and meta, even for one record", () => {
    // An endpoint returning a bare array works against a hand-written client and fails
    // conformance.
    const response = readBalance(store, consentWith(["ACCOUNTS_READ", "ACCOUNTS_BALANCES_READ"]),
      "acc-1", "https://api/accounts/acc-1/balances", NOW);

    assert.ok("data" in response);
    assert.ok("links" in response);
    assert.ok("meta" in response);
    assert.equal(response.meta.totalRecords, 1);
    assert.equal(response.meta.totalPages, 1);
  });

  it("prev and next are absent at the ends rather than null", () => {
    // A client checking `!== undefined` and one checking `!== null` are both common, and the
    // standard's answer is that the key is simply not there.
    const first = paginate(transactions(60), "https://api/tx", 1, 25, new Date());
    assert.ok(!("prev" in first.links), JSON.stringify(first.links));
    assert.ok("next" in first.links);

    const last = paginate(transactions(60), "https://api/tx", 3, 25, new Date());
    assert.ok("prev" in last.links);
    assert.ok(!("next" in last.links), JSON.stringify(last.links));
  });

  it("the links are absolute URLs the client follows rather than building", () => {
    const page = paginate(transactions(60), "https://api/tx", 2, 25, new Date());

    assert.equal(page.links.self, "https://api/tx?page=2&page-size=25");
    assert.equal(page.links.first, "https://api/tx?page=1&page-size=25");
    assert.equal(page.links.prev, "https://api/tx?page=1&page-size=25");
    assert.equal(page.links.next, "https://api/tx?page=3&page-size=25");
    assert.equal(page.links.last, "https://api/tx?page=3&page-size=25");
  });

  it("the totals describe the whole result, not the page", () => {
    const page = paginate(transactions(60), "https://api/tx", 2, 25, new Date());

    assert.equal(page.data.length, 25);
    assert.equal(page.meta.totalRecords, 60);
    assert.equal(page.meta.totalPages, 3);
  });

  it("an empty result is one page, not zero", () => {
    const page = paginate([], "https://api/tx", 1, 25, new Date());

    assert.equal(page.meta.totalRecords, 0);
    assert.equal(page.meta.totalPages, 1);
    assert.ok(!("next" in page.links));
  });

  it("a page below one or a size above the ceiling is refused", () => {
    assert.throws(() => paginate([], "https://api/tx", 0, 25, new Date()), ResourceError);
    assert.throws(
      () => paginate([], "https://api/tx", 1, MAXIMUM_PAGE_SIZE + 1, new Date()),
      ResourceError,
    );
    assert.equal(DEFAULT_PAGE_SIZE, 25);
  });
});

describe("permissions are per endpoint", () => {
  it("listing accounts needs ACCOUNTS_READ", () => {
    const response = listAccounts(store, consentWith(["ACCOUNTS_READ"]),
      "https://api/accounts", 1, 25, NOW);

    assert.equal(response.data.length, 1);
    assert.equal(response.data[0]?.accountId, "acc-1");
  });

  it("reading a balance needs the balance permission on top of the account one", () => {
    // Granting the whole set because the customer consented to something is the failure that makes
    // consent meaningless.
    const accountsOnly = consentWith(["ACCOUNTS_READ"]);

    assert.throws(
      () => readBalance(store, accountsOnly, "acc-1", "https://api/b", NOW),
      (error: unknown) =>
        error instanceof ResourceError && error.code === "CONSENT_PERMISSION",
    );

    const both = consentWith(["ACCOUNTS_READ", "ACCOUNTS_BALANCES_READ"]);
    assert.ok(readBalance(store, both, "acc-1", "https://api/b", NOW).data);
  });

  it("a missing permission is 403, not 401", () => {
    // The client authenticated fine and it is the consent that does not cover this. A 401 would
    // send it to re-authenticate, which changes nothing.
    try {
      readBalance(store, consentWith(["ACCOUNTS_READ"]), "acc-1", "https://api/b", NOW);
      assert.fail("should have refused");
    } catch (error) {
      assert.ok(error instanceof ResourceError);
      assert.equal(error.status, 403);
    }
  });

  it("an expired consent stops every endpoint at once", () => {
    const consent = consentWith(["ACCOUNTS_READ", "ACCOUNTS_BALANCES_READ"]);
    const later = NOW + 86_401;

    assert.throws(
      () => requirePermission(consent, "ACCOUNTS_READ", later),
      (error: unknown) => error instanceof ResourceError && error.code === "CONSENT_EXPIRED",
    );
  });

  it("a revoked consent stops them too", () => {
    const consent = consentWith(["ACCOUNTS_READ"]);
    const revoked = { ...consent, status: "REJECTED" } as Consent;

    assert.throws(
      () => requirePermission(revoked, "ACCOUNTS_READ", NOW),
      (error: unknown) => error instanceof ResourceError && error.code === "CONSENT_STATUS",
    );
  });
});

describe("transactions", () => {
  const consent = consentWith([
    "ACCOUNTS_READ",
    "ACCOUNTS_TRANSACTIONS_READ",
  ]);

  it("a period is refused rather than truncated when it is too long", () => {
    // A partial answer is one the client cannot detect.
    assert.throws(
      () => requireValidPeriod("2025-01-01", "2026-06-01"),
      (error: unknown) => error instanceof ResourceError && error.code === "PERIOD_TOO_LONG",
    );
    assert.doesNotThrow(() => requireValidPeriod("2025-04-01", "2026-03-01"));
  });

  it("a period the wrong way round is refused", () => {
    assert.throws(
      () => requireValidPeriod("2026-03-31", "2026-03-01"),
      (error: unknown) => error instanceof ResourceError && error.code === "INVALID_PERIOD",
    );
  });

  it("the transactions paginate like everything else", () => {
    const page = listTransactions(store, consent, "acc-1", "2026-01-01", "2026-03-31",
      "https://api/tx", 1, 25, NOW);

    assert.equal(page.data.length, 25);
    assert.equal(page.meta.totalRecords, 60);
    assert.equal(page.meta.totalPages, 3);
  });

  it("reading transactions needs its own permission", () => {
    assert.throws(
      () =>
        listTransactions(store, consentWith(["ACCOUNTS_READ"]), "acc-1",
          "2026-01-01", "2026-03-31", "https://api/tx", 1, 25, NOW),
      ResourceError,
    );
  });

  it("an unknown account is 404", () => {
    assert.throws(
      () =>
        readBalance(store, consentWith(["ACCOUNTS_READ", "ACCOUNTS_BALANCES_READ"]),
          "acc-999", "https://api/b", NOW),
      (error: unknown) => error instanceof ResourceError && error.status === 404,
    );
  });
});
