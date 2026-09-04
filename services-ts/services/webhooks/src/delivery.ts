/**
 * Delivering a webhook, and giving up on it sensibly.
 *
 * The delivery attempt itself is not here -- that needs a network, and this project runs without
 * one. What is here is the policy that decides when to try again and when to stop, which is the
 * part that is actually hard and the part that is usually wrong.
 *
 * **Retries need a jittered backoff.** A merchant's endpoint goes down; every bank retrying at
 * exactly 1, 2, 4 and 8 seconds means the endpoint comes back up and is immediately knocked over
 * again by the whole retry fleet arriving together. Jitter spreads them, and the cost of leaving it
 * out is paid by the person trying to recover.
 *
 * **Not every failure is worth retrying.** A 500 is transient and a 410 is not, and retrying a
 * permanently gone endpoint for three days is a self-inflicted denial of service against a
 * customer who has already told you they are gone.
 */

export type DeliveryOutcome =
  | { readonly kind: "delivered"; readonly statusCode: number }
  | { readonly kind: "retry"; readonly at: number; readonly attempt: number }
  | { readonly kind: "exhausted"; readonly attempts: number }
  | { readonly kind: "abandoned"; readonly reason: string };

export type RetryPolicy = {
  readonly maxAttempts: number;
  readonly baseDelaySeconds: number;
  readonly maxDelaySeconds: number;
  readonly jitterFraction: number;
};

export const DEFAULT_RETRY_POLICY: RetryPolicy = {
  maxAttempts: 8,
  baseDelaySeconds: 5,
  // Capped rather than doubling forever: eight attempts of pure exponential backoff from five
  // seconds reaches about eleven hours, and a merchant expecting a settlement notice within the
  // day would not get one.
  maxDelaySeconds: 3600,
  jitterFraction: 0.25,
};

/**
 * Whether a status code is worth trying again.
 *
 * 408 and 429 are explicit invitations to retry. 5xx is the endpoint failing rather than refusing.
 * Everything else in the 4xx range is the endpoint saying the request itself is wrong, and sending
 * it again unchanged cannot help.
 */
export function isRetryable(statusCode: number): boolean {
  if (statusCode === 408 || statusCode === 429) {
    return true;
  }
  return statusCode >= 500 && statusCode < 600;
}

/**
 * When to try again, with jitter.
 *
 * The random source is a parameter so the schedule can be tested. A function reaching for
 * `Math.random` internally has behaviour that cannot be asserted, which is how an off-by-one in a
 * backoff survives to production.
 */
export function nextAttemptAt(
  attempt: number,
  nowSeconds: number,
  policy: RetryPolicy = DEFAULT_RETRY_POLICY,
  random: () => number = Math.random,
): number {
  if (attempt < 1) {
    throw new RangeError(`the first attempt is 1, not ${attempt}`);
  }
  const exponential = policy.baseDelaySeconds * 2 ** (attempt - 1);
  const capped = Math.min(exponential, policy.maxDelaySeconds);

  // Jitter both ways around the delay, so retries spread rather than all landing at the cap.
  const jitter = capped * policy.jitterFraction * (random() * 2 - 1);
  return Math.round(nowSeconds + Math.max(1, capped + jitter));
}

/** Decides what to do after an attempt. */
export function afterAttempt(
  attempt: number,
  statusCode: number | null,
  nowSeconds: number,
  policy: RetryPolicy = DEFAULT_RETRY_POLICY,
  random: () => number = Math.random,
): DeliveryOutcome {
  if (statusCode !== null && statusCode >= 200 && statusCode < 300) {
    return { kind: "delivered", statusCode };
  }
  if (statusCode === 410) {
    // Gone, and the endpoint said so. Retrying for three days is a denial of service against a
    // customer who has already told you they are not there.
    return { kind: "abandoned", reason: "the endpoint reported 410 Gone" };
  }
  if (statusCode !== null && !isRetryable(statusCode)) {
    return {
      kind: "abandoned",
      reason: `the endpoint reported ${statusCode}, which sending the same request again cannot fix`,
    };
  }
  if (attempt >= policy.maxAttempts) {
    return { kind: "exhausted", attempts: attempt };
  }
  return { kind: "retry", at: nextAttemptAt(attempt, nowSeconds, policy, random), attempt: attempt + 1 };
}

/** The whole schedule, for showing a customer when their endpoint will next be tried. */
export function schedule(
  startSeconds: number,
  policy: RetryPolicy = DEFAULT_RETRY_POLICY,
  random: () => number = () => 0.5,
): number[] {
  const times: number[] = [];
  let at = startSeconds;
  for (let attempt = 1; attempt < policy.maxAttempts; attempt++) {
    at = nextAttemptAt(attempt, at, policy, random);
    times.push(at);
  }
  return times;
}
