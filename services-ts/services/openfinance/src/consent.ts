/**
 * Open Finance Brasil consent: the record of what a customer agreed to share, with whom, and
 * until when.
 *
 * The consent is the whole regulatory apparatus in one object. Under the BACEN rules an
 * institution may share a customer's data only against a consent that is currently authorised, has
 * not expired, and carries the specific permission being exercised -- and it must be able to prove
 * all three afterwards. A system that checks the consent exists and not that it still permits this
 * particular request has a data-protection incident it does not know about.
 *
 * Four decisions in the standard are worth stating, because each one is a rule a naive
 * implementation gets wrong:
 *
 * 1. **A consent starts unauthorised.** It is created by the receiving institution and only becomes
 *    usable when the customer authorises it at their own bank. Treating creation as authorisation
 *    means data flows on a consent the customer never saw.
 * 2. **Authorisation expires if the customer never completes it.** Sixty minutes, after which the
 *    consent is dead rather than pending forever.
 * 3. **The maximum validity is twelve months.** A consent cannot be written to last indefinitely,
 *    which is exactly what every party other than the customer would prefer.
 * 4. **Rejection and revocation are terminal.** Neither can be undone by the institution; a new
 *    consent has to be created and authorised afresh.
 */

export type ConsentStatus =
  | "AWAITING_AUTHORISATION"
  | "AUTHORISED"
  | "REJECTED"
  | "CONSUMED";

/** The permission groups a customer can grant. */
export type Permission =
  | "ACCOUNTS_READ"
  | "ACCOUNTS_BALANCES_READ"
  | "ACCOUNTS_TRANSACTIONS_READ"
  | "ACCOUNTS_OVERDRAFT_LIMITS_READ"
  | "CREDIT_CARDS_ACCOUNTS_READ"
  | "CREDIT_CARDS_ACCOUNTS_LIMITS_READ"
  | "CREDIT_CARDS_ACCOUNTS_TRANSACTIONS_READ"
  | "LOANS_READ"
  | "CUSTOMERS_PERSONAL_IDENTIFICATIONS_READ"
  | "CUSTOMERS_PERSONAL_ADDITIONALINFO_READ"
  | "RESOURCES_READ";

export type Consent = {
  readonly consentId: string;
  readonly status: ConsentStatus;
  readonly permissions: readonly Permission[];
  readonly loggedUserDocument: string;
  readonly createdAt: number;
  readonly statusUpdatedAt: number;
  readonly expiresAt: number | null;
  readonly rejectionReason: string | null;
};

/** How long a customer has to complete authorisation before the consent dies. */
export const AUTHORISATION_WINDOW_SECONDS = 60 * 60;

/** The longest a consent may be written to last. */
export const MAXIMUM_VALIDITY_SECONDS = 365 * 24 * 60 * 60;

export class ConsentError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = "ConsentError";
    this.code = code;
  }
}

/**
 * Creates a consent, unauthorised.
 *
 * `expiresAt` of null means the consent runs until it is revoked, which the standard allows for
 * some permission sets and caps at twelve months for the rest. The cap is enforced here rather
 * than trusted to the caller.
 */
export function createConsent(input: {
  consentId: string;
  permissions: readonly Permission[];
  loggedUserDocument: string;
  now: number;
  expiresAt?: number | null;
}): Consent {
  if (input.permissions.length === 0) {
    throw new ConsentError(
      "NO_PERMISSIONS",
      "a consent with no permissions grants nothing and should not be created",
    );
  }
  const unique = new Set(input.permissions);
  if (unique.size !== input.permissions.length) {
    throw new ConsentError("DUPLICATE_PERMISSIONS", "a permission appears twice");
  }

  const expiresAt = input.expiresAt ?? null;
  if (expiresAt !== null) {
    if (expiresAt <= input.now) {
      throw new ConsentError("ALREADY_EXPIRED", "a consent cannot expire before it is created");
    }
    if (expiresAt - input.now > MAXIMUM_VALIDITY_SECONDS) {
      throw new ConsentError(
        "VALIDITY_TOO_LONG",
        `a consent lasts at most twelve months, and this one asks for ` +
          `${Math.round((expiresAt - input.now) / 86400)} days`,
      );
    }
  }

  return {
    consentId: input.consentId,
    status: "AWAITING_AUTHORISATION",
    permissions: [...input.permissions],
    loggedUserDocument: input.loggedUserDocument,
    createdAt: input.now,
    statusUpdatedAt: input.now,
    expiresAt,
    rejectionReason: null,
  };
}

/** The customer authorised it at their own bank. */
export function authorise(consent: Consent, now: number): Consent {
  if (consent.status !== "AWAITING_AUTHORISATION") {
    throw new ConsentError(
      "NOT_PENDING",
      `a consent in ${consent.status} cannot be authorised`,
    );
  }
  if (now - consent.createdAt > AUTHORISATION_WINDOW_SECONDS) {
    // Dead rather than pending forever. A consent left open for a week and then completed is not
    // an authorisation the customer would recognise.
    throw new ConsentError(
      "AUTHORISATION_WINDOW_CLOSED",
      "the customer had sixty minutes to authorise and the window has closed",
    );
  }
  return { ...consent, status: "AUTHORISED", statusUpdatedAt: now };
}

/** The customer declined, or the institution refused. Terminal. */
export function reject(consent: Consent, reason: string, now: number): Consent {
  if (consent.status === "CONSUMED") {
    throw new ConsentError("ALREADY_TERMINAL", "a consumed consent cannot be rejected");
  }
  return { ...consent, status: "REJECTED", rejectionReason: reason, statusUpdatedAt: now };
}

/**
 * The customer revoked it.
 *
 * Revocation is a rejection with a particular reason, and it is terminal: an institution cannot
 * reinstate a consent the customer withdrew. A new one has to be created and authorised afresh,
 * which is the point -- withdrawal has to mean something.
 */
export function revoke(consent: Consent, now: number): Consent {
  if (consent.status === "REJECTED") {
    throw new ConsentError("ALREADY_TERMINAL", "the consent is already rejected");
  }
  return {
    ...consent,
    status: "REJECTED",
    rejectionReason: "CUSTOMER_MANUALLY_REVOKED",
    statusUpdatedAt: now,
  };
}

/** A one-off consent that has served its purpose. */
export function consume(consent: Consent, now: number): Consent {
  if (consent.status !== "AUTHORISED") {
    throw new ConsentError("NOT_AUTHORISED", `a consent in ${consent.status} cannot be consumed`);
  }
  return { ...consent, status: "CONSUMED", statusUpdatedAt: now };
}

export type Authorisation =
  | { readonly allowed: true }
  | { readonly allowed: false; readonly code: string; readonly reason: string };

/**
 * The check that has to happen on every single request, not once at the start of a session.
 *
 * All three conditions, every time: authorised, not expired, and carrying this specific
 * permission. Checking only that the consent exists is the data-protection incident nobody
 * notices, because the data flows and nothing errors.
 */
export function authorises(
  consent: Consent,
  permission: Permission,
  now: number,
): Authorisation {
  if (consent.status !== "AUTHORISED") {
    return {
      allowed: false,
      code: "STATUS",
      reason: `the consent is ${consent.status}`,
    };
  }
  if (consent.expiresAt !== null && now >= consent.expiresAt) {
    // Expiry is evaluated on read rather than swept by a job. A consent that expired an hour ago
    // must stop working an hour ago, not when a batch next runs.
    return {
      allowed: false,
      code: "EXPIRED",
      reason: `the consent expired at ${new Date(consent.expiresAt * 1000).toISOString()}`,
    };
  }
  if (!consent.permissions.includes(permission)) {
    return {
      allowed: false,
      code: "PERMISSION",
      reason: `the consent does not carry ${permission}`,
    };
  }
  return { allowed: true };
}

/** Whether the consent has expired, independent of what is being asked of it. */
export function isExpired(consent: Consent, now: number): boolean {
  return consent.expiresAt !== null && now >= consent.expiresAt;
}

/**
 * The status as it should be reported, with expiry taken into account.
 *
 * The stored status is not the whole truth: a consent stored as AUTHORISED whose expiry has passed
 * is not authorised, and reporting the stored value to the customer tells them their data is still
 * being shared when it is not, or the reverse.
 */
export function effectiveStatus(consent: Consent, now: number): ConsentStatus {
  if (consent.status === "AUTHORISED" && isExpired(consent, now)) {
    return "REJECTED";
  }
  return consent.status;
}

/** Seconds until the consent stops working, or null if it has no expiry. */
export function remainingSeconds(consent: Consent, now: number): number | null {
  if (consent.expiresAt === null) {
    return null;
  }
  return Math.max(0, consent.expiresAt - now);
}
