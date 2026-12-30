/**
 * The BFF: the API the browser talks to.
 *
 * It exists because the browser and the core want different things. The core's ledger speaks in
 * postings and account codes; a statement screen wants dated lines with a running balance and a
 * description a person can read. Putting that translation in the browser means every client
 * reimplements it and they drift; putting it in the core means the ledger grows presentation
 * concerns. It goes here.
 *
 * Three rules this layer enforces, none of which the core can:
 *
 * 1. **Amounts leave as strings of minor units.** The core is exact and the browser's `JSON.parse`
 *    is not, so the boundary is where an exact amount becomes an inexact one unless something
 *    stops it.
 * 2. **The caller's identity is never taken from the body.** A request that says who it is in its
 *    own payload is a request that can say it is anyone.
 * 3. **A customer only ever sees their own accounts.** Checked on every request against the
 *    authenticated identity, not once at login -- because an identifier in a path is chosen by
 *    whoever sends it.
 */

import { HttpError, Router, type RequestContext, type HttpResponse } from "../../../packages/http/src/router.ts";
import { toWire, type Money } from "../../../packages/kernel/src/money.ts";

export type Account = {
  readonly id: string;
  readonly customerId: string;
  readonly branch: string;
  readonly number: string;
  readonly kind: string;
  readonly balance: Money;
  readonly held: Money;
  readonly overdraftLimit: Money;
};

export type Movement = {
  readonly id: string;
  readonly accountId: string;
  readonly date: string;
  readonly description: string;
  readonly credit: boolean;
  readonly amount: Money;
};

export type Store = {
  accountsOf(customerId: string): readonly Account[];
  account(id: string): Account | undefined;
  movements(accountId: string, from: string, to: string): readonly Movement[];
};

/**
 * Who is calling.
 *
 * The adapter must verify a real credential before providing this identity. A caller-controlled
 * header is not authentication; this repository intentionally does not implement an identity
 * provider or cryptographic credential verification.
 */
export type AuthenticatedIdentityResolver =
  (context: RequestContext) => string | undefined;

function requireAuthenticatedCustomer(
  context: RequestContext,
  resolveIdentity: AuthenticatedIdentityResolver,
): string {
  const customerId = resolveIdentity(context);
  if (customerId === undefined || customerId.trim() === "") {
    throw HttpError.unauthorised(
      "a verified customer identity is required",
    );
  }
  return customerId;
}

/**
 * The available balance: what the customer can actually spend.
 *
 * The same arithmetic as the core, and it is here as well because it is the number the screen
 * shows and the screen must not have to compute it from three fields.
 */
export function availableBalance(account: Account): Money {
  return {
    minorUnits: account.balance.minorUnits - account.held.minorUnits +
      account.overdraftLimit.minorUnits,
    currency: account.balance.currency,
  };
}

function accountView(account: Account): Record<string, unknown> {
  return {
    id: account.id,
    branch: account.branch,
    // Masked. The full number is not needed to display an account and is needed to impersonate it.
    number: `****${account.number.slice(-4)}`,
    kind: account.kind,
    balance: toWire(account.balance),
    available: toWire(availableBalance(account)),
    held: toWire(account.held),
  };
}

/**
 * Loads an account and checks it belongs to the caller.
 *
 * On every request. An identifier in a path is chosen by whoever sends it, so checking ownership
 * once at login is checking nothing.
 *
 * The response for someone else's account is 404 rather than 403: a 403 confirms the account
 * exists, and an attacker enumerating identifiers learns which ones are real.
 */
export function requireOwnAccount(store: Store, customerId: string, accountId: string): Account {
  const account = store.account(accountId);
  if (account === undefined || account.customerId !== customerId) {
    throw HttpError.notFound("no such account");
  }
  return account;
}

/**
 * Builds the API around an identity resolver supplied by a trusted adapter.
 *
 * The resolver must return an identity only after validating the request's credential with the
 * deployment's identity provider. This library has no secure default and deliberately refuses to
 * infer identity from caller-controlled headers.
 */
export function createApi(
  store: Store,
  resolveIdentity: AuthenticatedIdentityResolver,
): Router {
  const router = new Router();

  router.get("/health", (): HttpResponse => ({ status: 200, body: { status: "ok" } }));

  router.get("/accounts", (context): HttpResponse => {
    const customerId = requireAuthenticatedCustomer(context, resolveIdentity);
    return {
      status: 200,
      body: { accounts: store.accountsOf(customerId).map(accountView) },
    };
  });

  router.get("/accounts/:id", (context): HttpResponse => {
    const customerId = requireAuthenticatedCustomer(context, resolveIdentity);
    const account = requireOwnAccount(store, customerId, context.params.id ?? "");
    return { status: 200, body: accountView(account) };
  });

  router.get("/accounts/:id/statement", (context): HttpResponse => {
    const customerId = requireAuthenticatedCustomer(context, resolveIdentity);
    const account = requireOwnAccount(store, customerId, context.params.id ?? "");

    const from = context.query.from;
    const to = context.query.to;
    if (from === undefined || to === undefined) {
      throw HttpError.badRequest("MISSING_PERIOD", "from and to are required");
    }
    if (from > to) {
      throw HttpError.badRequest("INVALID_PERIOD", "from is after to");
    }

    const movements = store.movements(account.id, from, to);

    // The running balance is computed backwards from the closing figure, the same way the browser
    // does it -- and it is done here so every client agrees rather than each computing its own.
    let running = account.balance.minorUnits;
    const lines = [];
    for (let i = movements.length - 1; i >= 0; i--) {
      const movement = movements[i];
      if (movement === undefined) {
        continue;
      }
      lines.push({
        id: movement.id,
        date: movement.date,
        description: movement.description,
        direction: movement.credit ? "CREDIT" : "DEBIT",
        amount: toWire(movement.amount),
        balanceAfter: toWire({ minorUnits: running, currency: account.balance.currency }),
      });
      running = movement.credit
        ? running - movement.amount.minorUnits
        : running + movement.amount.minorUnits;
    }

    return {
      status: 200,
      body: {
        accountId: account.id,
        from,
        to,
        openingBalance: toWire({ minorUnits: running, currency: account.balance.currency }),
        closingBalance: toWire(account.balance),
        lines,
      },
    };
  });

  return router;
}
