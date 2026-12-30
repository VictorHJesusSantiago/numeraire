import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import { HttpError, Router } from "../../../packages/http/src/router.ts";
import {
  availableBalance,
  createApi,
  requireOwnAccount,
  type Account,
  type Movement,
  type Store,
} from "../src/api.ts";
import { ofMinor } from "../../../packages/kernel/src/money.ts";

const ANA: Account = {
  id: "acc-1",
  customerId: "cus-ana",
  branch: "0001",
  number: "12345678",
  kind: "CURRENT",
  balance: ofMinor(246150, "BRL"),
  held: ofMinor(200000, "BRL"),
  overdraftLimit: ofMinor(50000, "BRL"),
};

const HANS: Account = { ...ANA, id: "acc-2", customerId: "cus-hans", number: "87654321" };

const MOVEMENTS: Movement[] = [
  {
    id: "m1",
    accountId: "acc-1",
    date: "2026-03-01",
    description: "Salário",
    credit: true,
    amount: ofMinor(480000, "BRL"),
  },
  {
    id: "m2",
    accountId: "acc-1",
    date: "2026-03-10",
    description: "Pix — Padaria",
    credit: false,
    amount: ofMinor(3850, "BRL"),
  },
];

const store: Store = {
  accountsOf: (customerId) => [ANA, HANS].filter((a) => a.customerId === customerId),
  account: (id) => [ANA, HANS].find((a) => a.id === id),
  movements: () => MOVEMENTS,
};

const api = createApi(store, (context) => context.headers["x-test-principal"]);

async function call(
  method: string,
  path: string,
  options: { customer?: string; query?: Record<string, string> } = {},
) {
  return api.handle({
    method,
    path,
    query: options.query,
     headers: options.customer === undefined ? {} : { "x-test-principal": options.customer },
  });
}

describe("the router", () => {
  it("a literal segment beats a parameter, whatever order they were registered in", () => {
    // Otherwise /accounts/me is read as an identifier, and it becomes a question of who registered
    // first.
    const router = new Router()
      .get("/accounts/:id", () => ({ status: 200, body: "by id" }))
      .get("/accounts/me", () => ({ status: 200, body: "me" }));

    const literal = router.match("GET", "/accounts/me");
    assert.notEqual(literal, null);
    assert.deepEqual(literal?.params, {}, "no parameter was captured");

    const parameterised = router.match("GET", "/accounts/acc-1");
    assert.deepEqual(parameterised?.params, { id: "acc-1" });
  });

  it("a parameter is one segment and never a traversal", () => {
    const router = new Router().get("/accounts/:id", () => ({ status: 200 }));

    assert.equal(router.match("GET", "/accounts/../admin"), null);
    assert.equal(router.match("GET", "/accounts/.."), null);
    assert.equal(router.match("GET", "/accounts/%2e%2e"), null);
    assert.equal(router.match("GET", "/accounts/%2fadmin"), null);
    assert.equal(router.match("GET", "/accounts/%5cadmin"), null);
    assert.equal(router.match("GET", "/accounts/%"), null);
    assert.notEqual(router.match("GET", "/accounts/acc-1"), null);
  });

  it("a known path under the wrong method answers 405 with what is allowed", async () => {
    const router = new Router().get("/accounts", () => ({ status: 200 }));
    const response = await router.handle({ method: "POST", path: "/accounts" });

    assert.equal(response.status, 405);
    assert.equal(response.headers?.allow, "GET");
  });

  it("an unknown path answers 404", async () => {
    const response = await new Router().handle({ method: "GET", path: "/nothing" });
    assert.equal(response.status, 404);
  });

  it("every response carries a request identifier, generated if none arrived", async () => {
    const router = new Router().get("/x", () => ({ status: 200 }));

    const generated = await router.handle({ method: "GET", path: "/x" });
    assert.match(generated.headers?.["x-request-id"] ?? "", /^req_/);

    const supplied = await router.handle({
      method: "GET",
      path: "/x",
      headers: { "x-request-id": "abc-123" },
    });
    assert.equal(supplied.headers?.["x-request-id"], "abc-123");
  });

  it("does not echo a malformed or oversized request identifier", async () => {
    const router = new Router().get("/x", () => ({ status: 200 }));
    for (const id of ["bad\r\ninjected: yes", "x".repeat(129)]) {
      const response = await router.handle({
        method: "GET",
        path: "/x",
        headers: { "x-request-id": id },
      });
      assert.match(response.headers?.["x-request-id"] ?? "", /^req_/);
    }
  });

  it("every response carries defensive security headers", async () => {
    const response = await new Router().handle({ method: "GET", path: "/nothing" });

    assert.equal(response.headers?.["cache-control"], "no-store");
    assert.equal(response.headers?.["x-content-type-options"], "nosniff");
    assert.equal(response.headers?.["x-frame-options"], "DENY");
    assert.match(response.headers?.["content-security-policy"] ?? "", /default-src 'none'/);
    assert.equal(response.headers?.["strict-transport-security"], "max-age=31536000; includeSubDomains");
  });

  it("requires a validated CSRF token for cookie-authenticated state changes", async () => {
    const router = new Router().post("/change", () => ({ status: 204 }));

    const rejected = await router.handle({
      method: "POST",
      path: "/change",
      headers: { cookie: "session=abc" },
    });
    assert.equal(rejected.status, 403);
    assert.equal((rejected.body as { code: string }).code, "CSRF_REQUIRED");

    const forged = await router.handle({
      method: "POST",
      path: "/change",
      headers: { cookie: "session=abc", "x-csrf-token": "guess" },
    });
    assert.equal(forged.status, 403);

    const accepted = await router.handle({
      method: "POST",
      path: "/change",
      headers: { cookie: "session=abc", "x-csrf-token": "valid-for-session" },
    }, () => {}, (token, headers) =>
      token === "valid-for-session" && headers.cookie === "session=abc");
    assert.equal(accepted.status, 204);
  });

  it("an unexpected throw becomes a 500 that leaks nothing", async () => {
    // A stack trace in a body tells an attacker the framework, the version and the file layout.
    const logged: Record<string, unknown>[] = [];
    const router = new Router().get("/boom", () => {
      throw new TypeError("cannot read property 'x' of undefined at /srv/app/lib/thing.ts:42");
    });

    const response = await router.handle({ method: "GET", path: "/boom" }, (entry) =>
      logged.push(entry),
    );

    assert.equal(response.status, 500);
    assert.deepEqual(Object.keys(response.body as object).sort(), ["code", "requestId"]);
    assert.ok(!JSON.stringify(response.body).includes("thing.ts"));
    assert.ok(String(logged[0]?.error).includes("thing.ts"), "the detail goes to the log");
  });

  it("a deliberate HttpError keeps its status and message", async () => {
    const router = new Router().get("/x", () => {
      throw HttpError.conflict("ALREADY_EXISTS", "that reference is already used");
    });

    const response = await router.handle({ method: "GET", path: "/x" });
    assert.equal(response.status, 409);
    assert.equal((response.body as { code: string }).code, "ALREADY_EXISTS");
  });
});

describe("the API", () => {
  it("refuses a request without an identity from a trusted resolver", async () => {
    const response = await call("GET", "/accounts");
    assert.equal(response.status, 401);
  });

  it("does not treat a caller-supplied customer header as authentication", async () => {
    const noIdentity = createApi(store, () => undefined);
    const response = await noIdentity.handle({
      method: "GET",
      path: "/accounts",
      headers: { "x-customer-id": "cus-hans" },
    });
    assert.equal(response.status, 401);
  });

  it("lists only the caller's own accounts", async () => {
    const response = await call("GET", "/accounts", { customer: "cus-ana" });
    const body = response.body as { accounts: { id: string }[] };

    assert.equal(response.status, 200);
    assert.equal(body.accounts.length, 1);
    assert.equal(body.accounts[0]?.id, "acc-1");
  });

  it("someone else's account is 404, not 403", async () => {
    // A 403 confirms the account exists, and an attacker enumerating identifiers learns which ones
    // are real.
    const response = await call("GET", "/accounts/acc-2", { customer: "cus-ana" });
    assert.equal(response.status, 404);

    const missing = await call("GET", "/accounts/acc-999", { customer: "cus-ana" });
    assert.equal(missing.status, 404);

    // The request identifier differs by design -- one per request. What must be identical is
    // everything an attacker could learn from: the status and the code.
    const strip = (body: unknown): unknown => {
      const { requestId, ...rest } = body as Record<string, unknown>;
      void requestId;
      return rest;
    };
    assert.deepEqual(strip(response.body), strip(missing.body),
      "an existing account someone else owns must be indistinguishable from one that does not exist");
  });

  it("the account number is masked", async () => {
    const response = await call("GET", "/accounts/acc-1", { customer: "cus-ana" });
    const body = response.body as { number: string };

    assert.equal(body.number, "****5678");
    assert.ok(!JSON.stringify(response.body).includes("12345678"));
  });

  it("amounts leave as strings of minor units", async () => {
    // The boundary is where an exact amount becomes an inexact one unless something stops it.
    const response = await call("GET", "/accounts/acc-1", { customer: "cus-ana" });
    const body = response.body as { balance: { minorUnits: string } };

    assert.equal(typeof body.balance.minorUnits, "string");
    assert.equal(body.balance.minorUnits, "246150");
  });

  it("the available balance is computed for the screen, not by it", () => {
    // 2461.50 balance, 2000.00 held, 500.00 limit.
    assert.equal(availableBalance(ANA).minorUnits, 96150n);
  });

  it("a statement carries a running balance that reconciles to the closing figure", async () => {
    const response = await call("GET", "/accounts/acc-1/statement", {
      customer: "cus-ana",
      query: { from: "2026-03-01", to: "2026-03-31" },
    });
    const body = response.body as {
      openingBalance: { minorUnits: string };
      closingBalance: { minorUnits: string };
      lines: { balanceAfter: { minorUnits: string } }[];
    };

    assert.equal(response.status, 200);
    assert.equal(body.closingBalance.minorUnits, "246150");
    assert.equal(body.lines[0]?.balanceAfter.minorUnits, "246150", "newest first");
    assert.equal(body.lines[1]?.balanceAfter.minorUnits, "250000");
    // 250000 - 480000 = -230000 opening.
    assert.equal(body.openingBalance.minorUnits, "-230000");
  });

  it("a statement without a period is refused", async () => {
    const response = await call("GET", "/accounts/acc-1/statement", { customer: "cus-ana" });
    assert.equal(response.status, 400);
    assert.equal((response.body as { code: string }).code, "MISSING_PERIOD");
  });

  it("a period the wrong way round is refused", async () => {
    const response = await call("GET", "/accounts/acc-1/statement", {
      customer: "cus-ana",
      query: { from: "2026-03-31", to: "2026-03-01" },
    });
    assert.equal(response.status, 400);
    assert.equal((response.body as { code: string }).code, "INVALID_PERIOD");
  });

  it("health needs no authentication", async () => {
    const response = await call("GET", "/health");
    assert.equal(response.status, 200);
  });

  it("a trusted resolver cannot return a blank identity", async () => {
    const blankIdentity = createApi(store, () => "   ");
    const response = await blankIdentity.handle({ method: "GET", path: "/accounts" });
    assert.equal(response.status, 401);
  });

  it("ownership is checked on the account, not assumed from the path", () => {
    assert.throws(() => requireOwnAccount(store, "cus-ana", "acc-2"), HttpError);
    assert.equal(requireOwnAccount(store, "cus-ana", "acc-1").id, "acc-1");
  });
});
