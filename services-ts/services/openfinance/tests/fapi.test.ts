import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  AUDIENCE,
  DIRECTORY,
  isRegistrationValid,
  MAX_REQUEST_LIFETIME_SECONDS,
  register,
  RegistrationError,
  verifyClientAuthentication,
  verifyRequestObject,
  type RegisteredClient,
  type RequestObject,
  type SoftwareStatement,
} from "../src/fapi.ts";

const NOW = 1_772_000_000;
const CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

const STATEMENT: SoftwareStatement = {
  softwareId: "sw-4417",
  organisationId: "org-9921",
  redirectUris: ["https://app.fintech.example/callback"],
  scopes: ["openid", "accounts", "resources"],
  issuedBy: DIRECTORY,
  issuedAt: NOW - 86_400,
  expiresAt: NOW + 86_400 * 30,
};

const CLIENT: RegisteredClient = register(
  STATEMENT,
  { tokenEndpointAuthMethod: "private_key_jwt", signingAlg: "PS256", jwks: [{ kid: "k1", alg: "PS256", use: "sig" }] },
  NOW,
);

function request(overrides: Partial<RequestObject> = {}): RequestObject {
  return {
    iss: CLIENT.clientId,
    aud: AUDIENCE,
    nbf: NOW,
    exp: NOW + 300,
    jti: "jti-0001",
    alg: "PS256",
    redirectUri: "https://app.fintech.example/callback",
    scope: "openid accounts",
    codeChallenge: CHALLENGE,
    codeChallengeMethod: "S256",
    consentId: "urn:numeraire:consent:8812",
    ...overrides,
  };
}

function refusal(overrides: Partial<RequestObject>, at: number = NOW) {
  const result = verifyRequestObject(request(overrides), CLIENT, at);
  assert.equal(result.ok, false, "expected a refusal");
  return result as { ok: false; code: string; reason: string };
}

function caught(run: () => unknown): RegistrationError {
  try {
    run();
  } catch (error) {
    assert.ok(error instanceof RegistrationError, `expected a RegistrationError, got ${error}`);
    return error;
  }
  throw new assert.AssertionError({ message: "expected a RegistrationError and nothing was thrown" });
}

describe("FAPI request objects", () => {
  it("accepts a request that satisfies the profile", () => {
    assert.deepEqual(verifyRequestObject(request(), CLIENT, NOW), { ok: true });
  });

  it("refuses alg none outright", () => {
    // An unsigned request object is not a signed one, and the classic JWT attack is to say so.
    assert.equal(refusal({ alg: "none" }).code, "ALG_NONE");
    assert.equal(refusal({ alg: "NONE" }).code, "ALG_NONE");
  });

  it("takes the algorithm from the registration, not from the token", () => {
    // The heart of it: a verifier that reads the algorithm out of the header it is verifying will
    // accept whatever the attacker chose. ES256 is a permitted algorithm and still wrong here.
    const result = refusal({ alg: "ES256" });
    assert.equal(result.code, "ALG_MISMATCH");
    assert.match(result.reason, /from the registration, not from the token/);
  });

  it("refuses a symmetric algorithm even though it is a real one", () => {
    assert.equal(refusal({ alg: "HS256" }).code, "ALG_NOT_PERMITTED");
    assert.equal(refusal({ alg: "RS256" }).code, "ALG_NOT_PERMITTED");
  });

  it("refuses a request addressed to another institution", () => {
    // Same client, same valid signature, different intended recipient. Without the audience check
    // a request object captured at one bank is replayable at every other bank in the ecosystem.
    const result = refusal({ aud: "https://auth.outrobanco.example/token" });
    assert.equal(result.code, "AUD_MISMATCH");
    assert.match(result.reason, /replays here without this check/);
  });

  it("checks the lifetime window, not just that it is present", () => {
    // Present is not enough: a window of a year is a request replayable for a year.
    const result = refusal({ nbf: NOW, exp: NOW + MAX_REQUEST_LIFETIME_SECONDS + 1 });
    assert.equal(result.code, "LIFETIME_TOO_LONG");

    // Exactly the maximum is allowed; one second more is not.
    assert.deepEqual(
      verifyRequestObject(request({ exp: NOW + MAX_REQUEST_LIFETIME_SECONDS }), CLIENT, NOW),
      { ok: true },
    );
  });

  it("refuses an expired and a not-yet-valid request", () => {
    assert.equal(refusal({ exp: NOW - 1 }, NOW).code, "EXPIRED");
    // Expiry is exclusive: at exactly exp the request is gone.
    assert.equal(refusal({ nbf: NOW - 300, exp: NOW }, NOW).code, "EXPIRED");
    assert.equal(refusal({ nbf: NOW + 60, exp: NOW + 300 }, NOW).code, "NOT_YET_VALID");
  });

  it("refuses an unregistered redirect URI", () => {
    // How an authorisation code reaches the attacker: a redirect one character away from the real
    // one, on a host the attacker controls.
    assert.equal(
      refusal({ redirectUri: "https://app.fintech.example.evil/callback" }).code,
      "REDIRECT_NOT_REGISTERED",
    );
  });

  it("requires PKCE with S256", () => {
    // `plain` is not a code challenge, it is the code.
    const result = refusal({ codeChallengeMethod: "plain" });
    assert.equal(result.code, "PKCE_METHOD");
    assert.match(result.reason, /not a challenge, it is the code/);

    assert.equal(refusal({ codeChallenge: "short" }).code, "PKCE_TOO_SHORT");
  });

  it("refuses a scope the client was never registered for", () => {
    // The registration bounds what the client can ask for, so a client registered to read balances
    // cannot ask to initiate payments by editing its own request.
    const result = refusal({ scope: "openid accounts payments" });
    assert.equal(result.code, "SCOPE_NOT_REGISTERED");
    assert.match(result.reason, /payments/);
  });

  it("refuses an issuer that is not the client", () => {
    assert.equal(refusal({ iss: "client-someone-else" }).code, "ISS_MISMATCH");
  });

  it("requires the consent the request exercises", () => {
    // Without it the request authorises nothing in particular, which is the whole difference
    // between Open Finance and plain OAuth.
    assert.equal(refusal({ consentId: "   " }).code, "NO_CONSENT");
  });
});

describe("client authentication", () => {
  it("refuses shared secrets whatever the client is registered for", () => {
    for (const method of ["client_secret_basic", "client_secret_post"]) {
      const result = verifyClientAuthentication(method, CLIENT);
      assert.equal(result.ok, false);
      assert.equal((result as { code: string }).code, "SECRET_AUTH_FORBIDDEN");
    }
  });

  it("holds the client to the method it registered", () => {
    assert.deepEqual(verifyClientAuthentication("private_key_jwt", CLIENT), { ok: true });

    const result = verifyClientAuthentication("tls_client_auth", CLIENT);
    assert.equal(result.ok, false);
    assert.equal((result as { code: string }).code, "METHOD_MISMATCH");
  });
});

describe("dynamic client registration", () => {
  const keys = [{ kid: "k1", alg: "PS256", use: "sig" }];
  const requested = {
    tokenEndpointAuthMethod: "private_key_jwt" as const,
    signingAlg: "PS256",
    jwks: keys,
  };

  it("takes the redirect URIs from the statement, not from the request", () => {
    // The field an attacker most wants to control, so it comes from the party that verified the
    // firm rather than from the firm itself.
    assert.deepEqual(CLIENT.redirectUris, ["https://app.fintech.example/callback"]);
    assert.deepEqual(CLIENT.scopes, ["openid", "accounts", "resources"]);
    assert.equal(CLIENT.organisationId, "org-9921");
  });

  it("refuses a statement that is not the directory's", () => {
    // A self-asserted statement is a registration by anyone.
    const error = caught(() =>
      register({ ...STATEMENT, issuedBy: "https://self.example" }, requested, NOW));
    assert.equal(error.code, "UNTRUSTED_ISSUER");
  });

  it("refuses an expired statement", () => {
    const error = caught(() => register(STATEMENT, requested, STATEMENT.expiresAt));
    assert.equal(error.code, "STATEMENT_EXPIRED");
  });

  it("refuses a redirect that is not https", () => {
    // An authorisation code over plain HTTP is an authorisation code in the clear.
    const error = caught(() =>
      register({ ...STATEMENT, redirectUris: ["http://app.fintech.example/callback"] },
        requested, NOW));
    assert.equal(error.code, "INSECURE_REDIRECT");
  });

  it("refuses a client with no redirect, no keys, or a forbidden algorithm", () => {
    const cases: [Parameters<typeof register>[0], Parameters<typeof register>[1], string][] = [
      [{ ...STATEMENT, redirectUris: [] }, requested, "NO_REDIRECT"],
      [STATEMENT, { ...requested, jwks: [] }, "NO_KEYS"],
      [STATEMENT, { ...requested, signingAlg: "HS256" }, "ALG_NOT_PERMITTED"],
    ];
    for (const [statement, request_, code] of cases) {
      assert.equal(caught(() => register(statement, request_, NOW)).code, code);
    }
  });

  it("lapses the registration when the statement does", () => {
    // Otherwise a firm removed from the directory keeps its access to customer data.
    assert.equal(isRegistrationValid(CLIENT, NOW), true);
    assert.equal(isRegistrationValid(CLIENT, STATEMENT.expiresAt - 1), true);
    assert.equal(isRegistrationValid(CLIENT, STATEMENT.expiresAt), false);
  });

  it("copies the statement's arrays rather than aliasing them", () => {
    // A registration that shares an array with its caller can have its redirect list edited after
    // it was verified.
    const mutable = { ...STATEMENT, redirectUris: ["https://a.example/cb"] };
    const client = register(mutable, requested, NOW);
    mutable.redirectUris.push("https://evil.example/cb");

    assert.deepEqual(client.redirectUris, ["https://a.example/cb"]);
    assert.equal(
      verifyRequestObject(
        request({ iss: client.clientId, redirectUri: "https://evil.example/cb", scope: "openid" }),
        client,
        NOW,
      ).ok,
      false,
    );
  });
});
