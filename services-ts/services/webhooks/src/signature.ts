/**
 * Signing and verifying webhook deliveries.
 *
 * A webhook tells a merchant that a payment settled, and the merchant releases goods on it. So the
 * question the receiver has to answer is not "did this arrive" but "did this come from the bank",
 * and an unsigned webhook cannot answer it: anyone who learns the URL can post a settlement
 * notification for a payment that never happened.
 *
 * Three things make a signature scheme work, and all three are omitted regularly:
 *
 * 1. **The timestamp is inside the signed payload.** Signing only the body means a captured
 *    delivery can be replayed forever -- the signature stays valid because the body has not
 *    changed. With the timestamp signed, a replay is detectable by age.
 * 2. **Comparison is constant-time.** A `===` on the signature leaks, through timing, how many
 *    leading bytes were right, and an attacker can recover a valid signature byte by byte. Node's
 *    `timingSafeEqual` exists for this.
 * 3. **Several keys verify at once.** Rotating a secret otherwise means a window in which every
 *    delivery fails, so in practice nobody rotates.
 */

import { createHmac, randomBytes, timingSafeEqual } from "node:crypto";

export type SignedPayload = {
  readonly timestamp: number;
  readonly signature: string;
  readonly header: string;
};

/** The scheme version, so the format can change without every receiver breaking at once. */
const VERSION = "v1";

/** How old a delivery may be before it is treated as a replay. */
export const DEFAULT_TOLERANCE_SECONDS = 300;

/**
 * Signs a body at a moment.
 *
 * The signed string is `v1:<unix seconds>:<body>`. The version and the timestamp are inside it,
 * not merely alongside it, which is what makes both of them tamper-evident.
 */
export function sign(body: string, secret: string, timestampSeconds: number): SignedPayload {
  const signature = computeSignature(body, secret, timestampSeconds);
  return {
    timestamp: timestampSeconds,
    signature,
    header: `t=${timestampSeconds},${VERSION}=${signature}`,
  };
}

function computeSignature(body: string, secret: string, timestampSeconds: number): string {
  return createHmac("sha256", secret)
    .update(`${VERSION}:${timestampSeconds}:${body}`)
    .digest("hex");
}

export type VerificationResult =
  | { readonly ok: true }
  | { readonly ok: false; readonly reason: VerificationFailure };

export type VerificationFailure =
  | "malformed-header"
  | "no-signature"
  | "signature-mismatch"
  | "too-old"
  | "too-far-in-future";

/**
 * Verifies a delivery against one or more secrets.
 *
 * Several secrets because rotation otherwise has no safe window: the sender switches, and every
 * delivery in flight fails until the receiver switches too. Accepting the old and the new key
 * together for a period is how a rotation actually completes.
 */
export function verify(
  body: string,
  header: string,
  secrets: readonly string[],
  nowSeconds: number,
  toleranceSeconds: number = DEFAULT_TOLERANCE_SECONDS,
): VerificationResult {
  const parsed = parseHeader(header);
  if (parsed === null) {
    return { ok: false, reason: "malformed-header" };
  }
  if (parsed.signatures.length === 0) {
    return { ok: false, reason: "no-signature" };
  }

  // Age is checked before the signature, because an old delivery is rejected regardless and doing
  // the cheap check first means a flood of stale replays costs no HMAC work.
  const age = nowSeconds - parsed.timestamp;
  if (age > toleranceSeconds) {
    return { ok: false, reason: "too-old" };
  }
  if (age < -toleranceSeconds) {
    // A timestamp well in the future is either a badly wrong clock or an attempt to make a
    // delivery valid for longer than the tolerance allows.
    return { ok: false, reason: "too-far-in-future" };
  }

  for (const secret of secrets) {
    const expected = computeSignature(body, secret, parsed.timestamp);
    for (const candidate of parsed.signatures) {
      if (constantTimeEquals(expected, candidate)) {
        return { ok: true };
      }
    }
  }
  return { ok: false, reason: "signature-mismatch" };
}

type ParsedHeader = { timestamp: number; signatures: string[] };

function parseHeader(header: string): ParsedHeader | null {
  let timestamp: number | null = null;
  const signatures: string[] = [];

  for (const part of header.split(",")) {
    const separator = part.indexOf("=");
    if (separator < 0) {
      return null;
    }
    const key = part.slice(0, separator).trim();
    const value = part.slice(separator + 1).trim();

    if (key === "t") {
      const parsed = Number(value);
      if (!Number.isInteger(parsed)) {
        return null;
      }
      timestamp = parsed;
    } else if (key === VERSION) {
      signatures.push(value);
    }
    // Unknown keys are ignored rather than rejected, so a future scheme version can be added
    // without every existing receiver failing on the header it does not recognise.
  }

  return timestamp === null ? null : { timestamp, signatures };
}

/**
 * Compares two hex signatures without leaking where they first differ.
 *
 * A plain `===` returns as soon as it finds a difference, and the time it took says how many bytes
 * matched. Repeated a few thousand times, that recovers a valid signature one byte at a time. The
 * length is checked first and separately -- lengths are not secret, and `timingSafeEqual` throws
 * on a mismatch rather than returning false.
 */
export function constantTimeEquals(left: string, right: string): boolean {
  if (left.length !== right.length) {
    return false;
  }
  try {
    return timingSafeEqual(Buffer.from(left, "utf8"), Buffer.from(right, "utf8"));
  } catch {
    return false;
  }
}

/** A new signing secret. 32 bytes of randomness, hex encoded. */
export function generateSecret(): string {
  return randomBytes(32).toString("hex");
}
