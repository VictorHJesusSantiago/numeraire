/**
 * The FAPI security profile: what makes an Open Finance request trustworthy.
 *
 * Ordinary OAuth was written for a photo-sharing site. FAPI is the profile that makes it safe for
 * money, and every rule it adds closes a specific attack. The theme running through all of them is
 * **binding**: the request is bound to the client that made it, the token to the channel it travels
 * on, and the consent to the request that carries it. Each unbinding is an attack.
 *
 * - **`alg: none` is forbidden, and so is accepting the algorithm the token names.** A verifier that
 *   reads the algorithm out of the header it is verifying will accept whatever the attacker chose,
 *   including none. The algorithm comes from the client's registration.
 * - **The request object is signed and carries `nbf` and `exp`.** Without them a captured request is
 *   replayable forever; with a window of at most an hour, it is replayable for an hour, which is
 *   why the window is checked as well as present.
 * - **`aud` must be this authorisation server.** A request object signed for another bank and
 *   replayed here is otherwise valid — same client, same signature, different intended recipient.
 * - **PKCE with S256.** `plain` is not a code challenge, it is the code.
 * - **The client authenticates with a key, not a secret.** A shared secret is a bearer credential
 *   and every party who has ever held it can be the client.
 *
 * Security boundary: these functions validate policy claims in already-decoded objects. They do
 * not verify compact JWS signatures, TLS client certificates, or the directory's software-statement
 * signature. `register` therefore accepts only a statement already authenticated by a trusted
 * directory adapter. This module is a domain model and must not be used as a production identity
 * boundary by itself.
 */

export type Jwk = {
  readonly kid: string;
  readonly alg: string;
  readonly use: string;
};

export type RegisteredClient = {
  readonly clientId: string;
  readonly organisationId: string;
  readonly redirectUris: readonly string[];
  /** The algorithm this client signs with. Taken from here, never from the token. */
  readonly signingAlg: string;
  readonly jwks: readonly Jwk[];
  readonly tokenEndpointAuthMethod: "private_key_jwt" | "tls_client_auth";
  readonly softwareStatementExpiry: number;
  readonly scopes: readonly string[];
};

export type RequestObject = {
  readonly iss: string;
  readonly aud: string;
  readonly nbf: number;
  readonly exp: number;
  readonly jti: string;
  readonly alg: string;
  readonly redirectUri: string;
  readonly scope: string;
  readonly codeChallenge: string;
  readonly codeChallengeMethod: string;
  readonly consentId: string;
};

export type Verification =
  | { readonly ok: true }
  | { readonly ok: false; readonly code: string; readonly reason: string };

/** The longest a request object may be valid for. */
export const MAX_REQUEST_LIFETIME_SECONDS = 3600;

/** Algorithms a request object may be signed with. */
export const PERMITTED_ALGORITHMS: readonly string[] = ["PS256", "ES256"];

/** This authorisation server's own identifier. */
export const AUDIENCE = "https://auth.numeraire.example/token";

/**
 * Verifies a request object against the client's registration.
 *
 * The registration is the authority on everything an attacker would otherwise control: the
 * algorithm, the redirect URI, the scopes. Reading any of them out of the request being verified is
 * asking the attacker what they should be checked against.
 */
/** Validates request-object claims after a separate trusted component verifies its JWS signature. */
export function verifyRequestObject(
  request: RequestObject,
  client: RegisteredClient,
  now: number,
): Verification {
  if (request.alg === "none" || request.alg === "None" || request.alg === "NONE") {
    return {
      ok: false,
      code: "ALG_NONE",
      reason: "an unsigned request object is not a signed one; alg none is forbidden outright",
    };
  }
  if (!PERMITTED_ALGORITHMS.includes(request.alg)) {
    return {
      ok: false,
      code: "ALG_NOT_PERMITTED",
      reason: `${request.alg} is not one of ${PERMITTED_ALGORITHMS.join(", ")}`,
    };
  }
  if (request.alg !== client.signingAlg) {
    // The algorithm comes from the registration. A verifier that reads it out of the token it is
    // verifying will accept whatever the attacker chose.
    return {
      ok: false,
      code: "ALG_MISMATCH",
      reason:
        `the request declares ${request.alg} and the client is registered for ` +
        `${client.signingAlg}; the algorithm comes from the registration, not from the token`,
    };
  }

  if (request.iss !== client.clientId) {
    return { ok: false, code: "ISS_MISMATCH", reason: "the issuer is not the client" };
  }
  if (request.aud !== AUDIENCE) {
    // A request object signed for another bank and replayed here is otherwise valid: same client,
    // same signature, different intended recipient.
    return {
      ok: false,
      code: "AUD_MISMATCH",
      reason:
        `the request is addressed to ${request.aud} and this server is ${AUDIENCE}; a request ` +
        `signed for another institution replays here without this check`,
    };
  }

  if (request.nbf > now) {
    return { ok: false, code: "NOT_YET_VALID", reason: "the request is not yet valid" };
  }
  if (request.exp <= now) {
    return { ok: false, code: "EXPIRED", reason: "the request object has expired" };
  }
  if (request.exp - request.nbf > MAX_REQUEST_LIFETIME_SECONDS) {
    // Present is not enough. A window of a year is a request replayable for a year.
    return {
      ok: false,
      code: "LIFETIME_TOO_LONG",
      reason:
        `the request is valid for ${request.exp - request.nbf} seconds and the maximum is ` +
        `${MAX_REQUEST_LIFETIME_SECONDS}; a long window is a long replay`,
    };
  }

  if (!client.redirectUris.includes(request.redirectUri)) {
    // The registration is the authority. An unregistered redirect is how an authorisation code
    // reaches the attacker.
    return {
      ok: false,
      code: "REDIRECT_NOT_REGISTERED",
      reason: `${request.redirectUri} is not a registered redirect for this client`,
    };
  }

  if (request.codeChallengeMethod !== "S256") {
    // `plain` is not a code challenge, it is the code.
    return {
      ok: false,
      code: "PKCE_METHOD",
      reason: "the code challenge method must be S256; plain is not a challenge, it is the code",
    };
  }
  if (request.codeChallenge.length < 43) {
    return {
      ok: false,
      code: "PKCE_TOO_SHORT",
      reason: "an S256 challenge is 43 characters of base64url",
    };
  }

  const requested = request.scope.split(" ").filter((scope) => scope !== "");
  const beyond = requested.filter((scope) => !client.scopes.includes(scope));
  if (beyond.length > 0) {
    return {
      ok: false,
      code: "SCOPE_NOT_REGISTERED",
      reason: `the client is not registered for ${beyond.join(", ")}`,
    };
  }

  if (request.consentId.trim() === "") {
    // The consent binds the request to what the customer agreed. Without it the request authorises
    // nothing in particular.
    return {
      ok: false,
      code: "NO_CONSENT",
      reason: "a FAPI request carries the consent it is exercising",
    };
  }

  return { ok: true };
}

/**
 * Whether a client may authenticate at the token endpoint.
 *
 * A shared secret is a bearer credential: every party who has ever held it can be the client,
 * including a support engineer with an old ticket attached. FAPI permits only key-based methods.
 */
/** Checks the registered method; it does not verify a private-key JWT or a TLS certificate. */
export function verifyClientAuthentication(
  method: string,
  client: RegisteredClient,
): Verification {
  if (method === "client_secret_basic" || method === "client_secret_post") {
    return {
      ok: false,
      code: "SECRET_AUTH_FORBIDDEN",
      reason:
        "a shared secret is a bearer credential; every party who has ever held it can be the " +
        "client. FAPI permits private_key_jwt and tls_client_auth only",
    };
  }
  if (method !== client.tokenEndpointAuthMethod) {
    return {
      ok: false,
      code: "METHOD_MISMATCH",
      reason: `the client is registered for ${client.tokenEndpointAuthMethod}`,
    };
  }
  return { ok: true };
}

export type SoftwareStatement = {
  readonly softwareId: string;
  readonly organisationId: string;
  readonly redirectUris: readonly string[];
  readonly scopes: readonly string[];
  readonly issuedBy: string;
  readonly issuedAt: number;
  readonly expiresAt: number;
};

/** The directory that issues software statements. Only its assertions are accepted. */
export const DIRECTORY = "https://directory.openbankingbrasil.org.br";

export class RegistrationError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.name = "RegistrationError";
    this.code = code;
  }
}

/**
 * Registers a client from a software statement.
 *
 * The statement is issued and signed by the central directory, and it is what makes dynamic
 * registration safe: the authorisation server does not have to decide whether to trust a stranger,
 * because the directory already did. A registration built from a self-asserted payload is a
 * registration by anyone.
 *
 * The redirect URIs come from the statement rather than from the request, for the same reason: they
 * are the field an attacker most wants to control.
 */
/**
 * Applies registration policy to a software statement already authenticated by the directory.
 * This function compares the issuer claim but does not validate the statement's signature.
 */
export function register(
  statement: SoftwareStatement,
  requested: {
    tokenEndpointAuthMethod: RegisteredClient["tokenEndpointAuthMethod"];
    signingAlg: string;
    jwks: readonly Jwk[];
  },
  now: number,
): RegisteredClient {
  if (statement.issuedBy !== DIRECTORY) {
    throw new RegistrationError(
      "UNTRUSTED_ISSUER",
      `the software statement is issued by ${statement.issuedBy}; only the directory's ` +
        `assertions are accepted, because a self-asserted statement is a registration by anyone`,
    );
  }
  if (statement.expiresAt <= now) {
    throw new RegistrationError("STATEMENT_EXPIRED", "the software statement has expired");
  }
  if (statement.redirectUris.length === 0) {
    throw new RegistrationError("NO_REDIRECT", "a client with no redirect URI cannot be used");
  }
  for (const uri of statement.redirectUris) {
    if (!uri.startsWith("https://")) {
      // An authorisation code over plain HTTP is an authorisation code in the clear.
      throw new RegistrationError(
        "INSECURE_REDIRECT",
        `${uri} is not https; an authorisation code over plain HTTP is one in the clear`,
      );
    }
  }
  if (requested.tokenEndpointAuthMethod === undefined) {
    throw new RegistrationError("NO_AUTH_METHOD", "the client must state how it authenticates");
  }
  if (!PERMITTED_ALGORITHMS.includes(requested.signingAlg)) {
    throw new RegistrationError(
      "ALG_NOT_PERMITTED",
      `${requested.signingAlg} is not one of ${PERMITTED_ALGORITHMS.join(", ")}`,
    );
  }
  if (requested.jwks.length === 0) {
    throw new RegistrationError("NO_KEYS", "a client authenticating with a key must supply one");
  }

  return {
    clientId: `client-${statement.softwareId}`,
    organisationId: statement.organisationId,
    // From the statement, not from the request: the field an attacker most wants to control.
    redirectUris: [...statement.redirectUris],
    signingAlg: requested.signingAlg,
    jwks: [...requested.jwks],
    tokenEndpointAuthMethod: requested.tokenEndpointAuthMethod,
    softwareStatementExpiry: statement.expiresAt,
    scopes: [...statement.scopes],
  };
}

/**
 * Whether a registration is still good.
 *
 * A client whose software statement has expired is no longer vouched for by the directory, and its
 * registration lapses with it — otherwise a firm removed from the directory keeps its access.
 */
export function isRegistrationValid(client: RegisteredClient, now: number): boolean {
  return client.softwareStatementExpiry > now;
}
