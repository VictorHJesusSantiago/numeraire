/**
 * The Open Finance Brasil data APIs: the endpoints that actually hand data over.
 *
 * The consent decides *whether*; these decide *what* and *in what shape*. The shape is heavily
 * prescribed and the prescription is not decorative -- a receiving institution consumes dozens of
 * transmitting institutions, and it can only do that because every one of them answers identically.
 *
 * Three requirements that a hand-rolled endpoint gets wrong:
 *
 * 1. **The envelope is mandatory.** Every response is `{ data, links, meta }`, even when `data` is
 *    a single object and even when there is one page. An endpoint that returns a bare array works
 *    against a hand-written client and fails conformance.
 * 2. **Pagination is by links, not by the caller computing offsets.** The `self`, `first`, `prev`,
 *    `next` and `last` links are absolute URLs the client follows, and `prev` and `next` are absent
 *    -- not null, absent -- at the ends. A client that builds its own URLs breaks when the server
 *    changes its paging.
 * 3. **The permission is checked per endpoint, not per session.** `ACCOUNTS_READ` lets a client
 *    list accounts; reading balances needs `ACCOUNTS_BALANCES_READ` as well, and a client holding
 *    the first and asking for the second is refused. Granting the whole set because the customer
 *    consented to something is the failure that makes consent meaningless.
 */

import {
  authorises,
  type Consent,
  type Permission,
} from "./consent.ts";

export type Page<T> = {
  readonly data: T;
  readonly links: Links;
  readonly meta: Meta;
};

export type Links = {
  readonly self: string;
  readonly first?: string;
  readonly prev?: string;
  readonly next?: string;
  readonly last?: string;
};

export type Meta = {
  readonly totalRecords: number;
  readonly totalPages: number;
  readonly requestDateTime: string;
};

export class ResourceError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = "ResourceError";
    this.status = status;
    this.code = code;
  }
}

/** The page size the standard fixes as the default, and the ceiling a client may ask for. */
export const DEFAULT_PAGE_SIZE = 25;
export const MAXIMUM_PAGE_SIZE = 1000;

/**
 * Builds the envelope every response must carry.
 *
 * `prev` and `next` are omitted rather than set to null at the ends. A client checking
 * `links.next !== undefined` and one checking `links.next !== null` are both common, and the
 * standard's answer is that the key is simply not there.
 */
export function paginate<T>(
  items: readonly T[],
  baseUrl: string,
  page: number,
  pageSize: number,
  at: Date,
): Page<T[]> {
  if (page < 1) {
    throw new ResourceError(400, "INVALID_PAGE", "pages are numbered from one");
  }
  if (pageSize < 1 || pageSize > MAXIMUM_PAGE_SIZE) {
    throw new ResourceError(
      400,
      "INVALID_PAGE_SIZE",
      `a page holds between 1 and ${MAXIMUM_PAGE_SIZE} records`,
    );
  }

  const totalPages = Math.max(1, Math.ceil(items.length / pageSize));
  const start = (page - 1) * pageSize;
  const slice = items.slice(start, start + pageSize);

  const url = (target: number): string =>
    `${baseUrl}?page=${target}&page-size=${pageSize}`;

  const links: Links = {
    self: url(page),
    first: url(1),
    last: url(totalPages),
    ...(page > 1 ? { prev: url(page - 1) } : {}),
    ...(page < totalPages ? { next: url(page + 1) } : {}),
  };

  return {
    data: slice,
    links,
    meta: {
      totalRecords: items.length,
      totalPages,
      requestDateTime: at.toISOString(),
    },
  };
}

/**
 * Checks the consent for one specific permission.
 *
 * Per endpoint, not per session. Granting the whole set because the customer consented to something
 * is the failure that makes consent meaningless.
 */
export function requirePermission(
  consent: Consent,
  permission: Permission,
  now: number,
): void {
  const decision = authorises(consent, permission, now);
  if (!decision.allowed) {
    // 403 rather than 401: the client authenticated fine, and it is the consent that does not
    // cover this. A 401 would send it to re-authenticate, which changes nothing.
    throw new ResourceError(403, `CONSENT_${decision.code}`, decision.reason);
  }
}

export type AccountResource = {
  readonly accountId: string;
  readonly brandName: string;
  readonly companyCnpj: string;
  readonly type: string;
  readonly compeCode: string;
  readonly branchCode: string;
  readonly number: string;
  readonly checkDigit: string;
  readonly currency: string;
};

export type BalanceResource = {
  readonly availableAmount: { readonly amount: string; readonly currency: string };
  readonly blockedAmount: { readonly amount: string; readonly currency: string };
  readonly automaticallyInvestedAmount: {
    readonly amount: string;
    readonly currency: string;
  };
  readonly updateDateTime: string;
};

export type TransactionResource = {
  readonly transactionId: string;
  readonly completedAuthorisedPaymentType: string;
  readonly creditDebitType: "CREDITO" | "DEBITO";
  readonly transactionName: string;
  readonly type: string;
  readonly amount: { readonly amount: string; readonly currency: string };
  readonly transactionDateTime: string;
};

export type ResourceStore = {
  accounts(consentId: string): readonly AccountResource[];
  balance(accountId: string): BalanceResource | undefined;
  transactions(
    accountId: string,
    from: string,
    to: string,
  ): readonly TransactionResource[];
};

/**
 * The transaction endpoint's own limit.
 *
 * The standard caps a transaction query at twelve months, and a client asking for more is refused
 * rather than silently truncated -- truncation would give a client a partial answer it has no way
 * to detect.
 */
export const MAXIMUM_TRANSACTION_MONTHS = 12;

export function requireValidPeriod(from: string, to: string): void {
  if (from > to) {
    throw new ResourceError(400, "INVALID_PERIOD", "fromBookingDate is after toBookingDate");
  }
  const start = new Date(from);
  const end = new Date(to);
  const months =
    (end.getUTCFullYear() - start.getUTCFullYear()) * 12 +
    (end.getUTCMonth() - start.getUTCMonth());

  if (months > MAXIMUM_TRANSACTION_MONTHS) {
    throw new ResourceError(
      400,
      "PERIOD_TOO_LONG",
      `a transaction query covers at most ${MAXIMUM_TRANSACTION_MONTHS} months and this is ` +
        `${months}; it is refused rather than truncated, because a partial answer is one the ` +
        `client cannot detect`,
    );
  }
}

/** Lists the accounts a consent covers. */
export function listAccounts(
  store: ResourceStore,
  consent: Consent,
  baseUrl: string,
  page: number,
  pageSize: number,
  now: number,
): Page<AccountResource[]> {
  requirePermission(consent, "ACCOUNTS_READ", now);
  return paginate(store.accounts(consent.consentId), baseUrl, page, pageSize, new Date(now * 1000));
}

/**
 * One account's balance.
 *
 * Needs `ACCOUNTS_BALANCES_READ` on top of `ACCOUNTS_READ`. A client holding only the first is
 * refused, and that is the point of having two permissions.
 */
export function readBalance(
  store: ResourceStore,
  consent: Consent,
  accountId: string,
  baseUrl: string,
  now: number,
): Page<BalanceResource> {
  requirePermission(consent, "ACCOUNTS_READ", now);
  requirePermission(consent, "ACCOUNTS_BALANCES_READ", now);

  const balance = store.balance(accountId);
  if (balance === undefined) {
    throw new ResourceError(404, "NOT_FOUND", "no such account");
  }

  return {
    data: balance,
    links: { self: baseUrl },
    meta: {
      totalRecords: 1,
      totalPages: 1,
      requestDateTime: new Date(now * 1000).toISOString(),
    },
  };
}

/** An account's transactions over a period. */
export function listTransactions(
  store: ResourceStore,
  consent: Consent,
  accountId: string,
  from: string,
  to: string,
  baseUrl: string,
  page: number,
  pageSize: number,
  now: number,
): Page<TransactionResource[]> {
  requirePermission(consent, "ACCOUNTS_READ", now);
  requirePermission(consent, "ACCOUNTS_TRANSACTIONS_READ", now);
  requireValidPeriod(from, to);

  return paginate(
    store.transactions(accountId, from, to),
    baseUrl,
    page,
    pageSize,
    new Date(now * 1000),
  );
}
