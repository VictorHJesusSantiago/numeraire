import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  constantTimeEquals,
  DEFAULT_TOLERANCE_SECONDS,
  generateSecret,
  sign,
  verify,
} from "../src/signature.ts";
import {
  afterAttempt,
  DEFAULT_RETRY_POLICY,
  isRetryable,
  nextAttemptAt,
  schedule,
} from "../src/delivery.ts";

const SECRET = "whsec_0123456789abcdef0123456789abcdef";
const NOW = 1_772_000_000;
const BODY = JSON.stringify({ event: "payment.settled", amount: { minorUnits: "3850", currency: "BRL" } });

describe("webhook signatures", () => {
  it("signs and verifies a delivery", () => {
    const signed = sign(BODY, SECRET, NOW);
    assert.match(signed.header, /^t=\d+,v1=[0-9a-f]{64}$/);
    assert.deepEqual(verify(BODY, signed.header, [SECRET], NOW), { ok: true });
  });

  it("a changed body does not verify", () => {
    const signed = sign(BODY, SECRET, NOW);
    const tampered = BODY.replace("3850", "385000");

    const result = verify(tampered, signed.header, [SECRET], NOW);
    assert.equal(result.ok, false);
    assert.equal(result.ok === false && result.reason, "signature-mismatch");
  });

  it("the timestamp is signed, so a replay is detectable and a re-dated one fails", () => {
    // Signing only the body means a captured delivery replays forever: the signature stays valid
    // because the body has not changed.
    const signed = sign(BODY, SECRET, NOW);

    // Replayed later: rejected on age.
    const old = verify(BODY, signed.header, [SECRET], NOW + DEFAULT_TOLERANCE_SECONDS + 1);
    assert.equal(old.ok, false);
    assert.equal(old.ok === false && old.reason, "too-old");

    // Re-dated to look fresh: the signature no longer matches, because the timestamp is inside it.
    const reDated = signed.header.replace(`t=${NOW}`, `t=${NOW + 10_000}`);
    const forged = verify(BODY, reDated, [SECRET], NOW + 10_000);
    assert.equal(forged.ok, false);
    assert.equal(forged.ok === false && forged.reason, "signature-mismatch");
  });

  it("a timestamp far in the future is refused", () => {
    // Either a badly wrong clock or an attempt to make a delivery valid for longer than the
    // tolerance allows.
    const signed = sign(BODY, SECRET, NOW + 10_000);
    const result = verify(BODY, signed.header, [SECRET], NOW);

    assert.equal(result.ok, false);
    assert.equal(result.ok === false && result.reason, "too-far-in-future");
  });

  it("verifies against several secrets, which is what makes rotation possible", () => {
    // Without it, the sender switches and every delivery in flight fails until the receiver
    // switches too -- so in practice nobody rotates.
    const oldSecret = SECRET;
    const newSecret = generateSecret();

    const signedWithOld = sign(BODY, oldSecret, NOW);
    assert.deepEqual(verify(BODY, signedWithOld.header, [newSecret, oldSecret], NOW), { ok: true });

    const signedWithNew = sign(BODY, newSecret, NOW);
    assert.deepEqual(verify(BODY, signedWithNew.header, [newSecret, oldSecret], NOW), { ok: true });
  });

  it("a malformed header is rejected rather than half-parsed", () => {
    for (const header of ["", "nonsense", "t=abc,v1=deadbeef", "v1=deadbeef"]) {
      const result = verify(BODY, header, [SECRET], NOW);
      assert.equal(result.ok, false, `accepted ${header}`);
    }
  });

  it("an unknown scheme version in the header is ignored, not fatal", () => {
    // So a future version can be added without every existing receiver failing on it.
    const signed = sign(BODY, SECRET, NOW);
    const withFutureVersion = `${signed.header},v2=0000`;
    assert.deepEqual(verify(BODY, withFutureVersion, [SECRET], NOW), { ok: true });
  });

  it("comparison does not leak where two signatures first differ", () => {
    assert.equal(constantTimeEquals("abcdef", "abcdef"), true);
    assert.equal(constantTimeEquals("abcdef", "abcdeg"), false);
    assert.equal(constantTimeEquals("abcdef", "abcde"), false, "different lengths");
    assert.equal(constantTimeEquals("", ""), true);
  });

  it("generates secrets that are not each other", () => {
    const secrets = new Set<string>();
    for (let i = 0; i < 1000; i++) {
      secrets.add(generateSecret());
    }
    assert.equal(secrets.size, 1000);
    assert.equal(generateSecret().length, 64);
  });
});

describe("delivery policy", () => {
  it("retries what is transient and gives up on what is not", () => {
    assert.equal(isRetryable(500), true);
    assert.equal(isRetryable(503), true);
    assert.equal(isRetryable(408), true, "a timeout is an invitation to retry");
    assert.equal(isRetryable(429), true, "so is being rate limited");

    assert.equal(isRetryable(400), false);
    assert.equal(isRetryable(401), false);
    assert.equal(isRetryable(404), false);
    assert.equal(isRetryable(200), false);
  });

  it("stops immediately on 410 Gone", () => {
    // Retrying a permanently gone endpoint for three days is a denial of service against a
    // customer who has already said they are not there.
    const outcome = afterAttempt(1, 410, NOW);
    assert.equal(outcome.kind, "abandoned");
    assert.match(outcome.kind === "abandoned" ? outcome.reason : "", /410/);
  });

  it("treats a 2xx as delivered and everything else by its class", () => {
    assert.equal(afterAttempt(1, 200, NOW).kind, "delivered");
    assert.equal(afterAttempt(1, 204, NOW).kind, "delivered");
    assert.equal(afterAttempt(1, 500, NOW).kind, "retry");
    assert.equal(afterAttempt(1, 400, NOW).kind, "abandoned");
    assert.equal(afterAttempt(1, null, NOW).kind, "retry", "a connection failure is transient");
  });

  it("gives up after the last attempt", () => {
    const outcome = afterAttempt(DEFAULT_RETRY_POLICY.maxAttempts, 500, NOW);
    assert.equal(outcome.kind, "exhausted");
    assert.equal(outcome.kind === "exhausted" ? outcome.attempts : 0, 8);
  });

  it("backs off exponentially and stops doubling at the cap", () => {
    // Eight attempts of pure exponential backoff from five seconds reaches about eleven hours, and
    // a merchant expecting a settlement notice within the day would not get one.
    const noJitter = () => 0.5;
    assert.equal(nextAttemptAt(1, 0, DEFAULT_RETRY_POLICY, noJitter), 5);
    assert.equal(nextAttemptAt(2, 0, DEFAULT_RETRY_POLICY, noJitter), 10);
    assert.equal(nextAttemptAt(3, 0, DEFAULT_RETRY_POLICY, noJitter), 20);
    assert.equal(nextAttemptAt(12, 0, DEFAULT_RETRY_POLICY, noJitter), DEFAULT_RETRY_POLICY.maxDelaySeconds);
  });

  it("jitters both ways, so a recovering endpoint is not knocked over by the retry fleet", () => {
    // Every sender retrying at exactly 1, 2, 4 and 8 seconds means the endpoint comes back up and
    // is immediately flattened by all of them arriving together.
    const earliest = nextAttemptAt(4, 0, DEFAULT_RETRY_POLICY, () => 0);
    const middle = nextAttemptAt(4, 0, DEFAULT_RETRY_POLICY, () => 0.5);
    const latest = nextAttemptAt(4, 0, DEFAULT_RETRY_POLICY, () => 1);

    assert.equal(middle, 40);
    assert.ok(earliest < middle, `${earliest} should be before ${middle}`);
    assert.ok(latest > middle, `${latest} should be after ${middle}`);
    assert.equal(earliest, 30);
    assert.equal(latest, 50);
  });

  it("never schedules a retry in the past, even with the worst jitter", () => {
    for (let attempt = 1; attempt <= 8; attempt++) {
      assert.ok(
        nextAttemptAt(attempt, NOW, DEFAULT_RETRY_POLICY, () => 0) > NOW,
        `attempt ${attempt} was scheduled at or before now`,
      );
    }
  });

  it("the whole schedule increases and the first attempt is 1", () => {
    const times = schedule(NOW);
    assert.equal(times.length, DEFAULT_RETRY_POLICY.maxAttempts - 1);
    for (let i = 1; i < times.length; i++) {
      assert.ok((times[i] ?? 0) > (times[i - 1] ?? 0));
    }
    assert.throws(() => nextAttemptAt(0, NOW), RangeError);
  });
});
