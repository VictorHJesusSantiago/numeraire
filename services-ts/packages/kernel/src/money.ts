/**
 * Money, as the Java core holds it: a whole number of minor units and a currency.
 *
 * The service layer needs its own implementation rather than a translation of amounts at the
 * boundary, because the boundary is exactly where amounts get corrupted. A number arriving as JSON
 * has already been through a double: `JSON.parse('{"amount":0.1}')` gives 0.1000000000000000055,
 * and a service that adds a few of those and sends the total back to the ledger has produced a
 * figure the ledger will reject or, worse, accept.
 *
 * So amounts cross the boundary as a string of minor units and a currency code, never as a JSON
 * number, and this type is what they become on arrival.
 *
 * `bigint` rather than `number`, because JavaScript's safe integer range ends at about 9.007e15.
 * In centavos that is ninety trillion reais -- comfortable for a customer balance and not
 * comfortable for a settlement total across a day's payments in a currency with three decimals.
 * The failure at that boundary is silent: the arithmetic simply stops being exact.
 */

import { currencyByCode, type Currency } from "./currency.ts";

export type Money = {
  readonly minorUnits: bigint;
  readonly currency: Currency;
};

export class CurrencyMismatchError extends Error {
  readonly left: string;
  readonly right: string;

  constructor(left: string, right: string) {
    super(`cannot combine ${left} with ${right}: convert explicitly through a quoted rate`);
    this.name = "CurrencyMismatchError";
    this.left = left;
    this.right = right;
  }
}

export function ofMinor(minorUnits: bigint | number | string, currencyCode: string): Money {
  const currency = currencyByCode(currencyCode);
  return { minorUnits: BigInt(minorUnits), currency };
}

/** A whole number of major units: `major(5, "BRL")` is five reais. */
export function major(majorUnits: bigint | number, currencyCode: string): Money {
  const currency = currencyByCode(currencyCode);
  return {
    minorUnits: BigInt(majorUnits) * 10n ** BigInt(currency.minorUnitDigits),
    currency,
  };
}

/**
 * Parses a decimal string, which must land exactly on a minor unit.
 *
 * A string rather than a number, and it refuses rather than rounds. Both for the same reason: by
 * the time a value is a JavaScript number the information needed to know whether rounding was
 * appropriate is already gone.
 */
export function parseMoney(amount: string, currencyCode: string): Money {
  const currency = currencyByCode(currencyCode);
  const match = /^(-?)(\d+)(?:\.(\d+))?$/.exec(amount.trim());
  if (match === null) {
    throw new RangeError(`not a decimal amount: ${amount}`);
  }

  const sign = match[1] === "-" ? -1n : 1n;
  const whole = match[2] ?? "0";
  const fraction = match[3] ?? "";

  if (fraction.length > currency.minorUnitDigits) {
    throw new RangeError(
      `${amount} has ${fraction.length} decimal places and ${currency.code} has ` +
        `${currency.minorUnitDigits}; round it deliberately before it gets here`,
    );
  }

  const padded = fraction.padEnd(currency.minorUnitDigits, "0");
  return { minorUnits: sign * BigInt(whole + padded), currency };
}

export function zero(currencyCode: string): Money {
  return { minorUnits: 0n, currency: currencyByCode(currencyCode) };
}

// ---------------------------------------------------------------------- arithmetic

function requireSameCurrency(left: Money, right: Money): void {
  if (left.currency.code !== right.currency.code) {
    throw new CurrencyMismatchError(left.currency.code, right.currency.code);
  }
}

export function plus(left: Money, right: Money): Money {
  requireSameCurrency(left, right);
  return { minorUnits: left.minorUnits + right.minorUnits, currency: left.currency };
}

export function minus(left: Money, right: Money): Money {
  requireSameCurrency(left, right);
  return { minorUnits: left.minorUnits - right.minorUnits, currency: left.currency };
}

export function negate(amount: Money): Money {
  return { minorUnits: -amount.minorUnits, currency: amount.currency };
}

export function times(amount: Money, factor: bigint | number): Money {
  return { minorUnits: amount.minorUnits * BigInt(factor), currency: amount.currency };
}

export function isZero(amount: Money): boolean {
  return amount.minorUnits === 0n;
}

export function isNegative(amount: Money): boolean {
  return amount.minorUnits < 0n;
}

export function isPositive(amount: Money): boolean {
  return amount.minorUnits > 0n;
}

export function compare(left: Money, right: Money): number {
  requireSameCurrency(left, right);
  if (left.minorUnits < right.minorUnits) {
    return -1;
  }
  return left.minorUnits > right.minorUnits ? 1 : 0;
}

export function equals(left: Money, right: Money): boolean {
  return left.currency.code === right.currency.code && left.minorUnits === right.minorUnits;
}

export function sum(amounts: readonly Money[], currencyCode: string): Money {
  const currency = currencyByCode(currencyCode);
  let total = 0n;
  for (const amount of amounts) {
    if (amount.currency.code !== currency.code) {
      throw new CurrencyMismatchError(currency.code, amount.currency.code);
    }
    total += amount.minorUnits;
  }
  return { minorUnits: total, currency };
}

/**
 * Splits an amount in the given proportions, losing nothing.
 *
 * The same largest-remainder rule as the Java core, and here for the same reason: dividing a
 * settlement between parties and handing back the truncated shares loses a centavo every time it
 * does not divide evenly, and the missing centavo is a reconciliation break.
 */
export function allocate(amount: Money, weights: readonly number[]): Money[] {
  if (weights.length === 0) {
    throw new RangeError("no weights to allocate by");
  }
  const total = weights.reduce((running, weight) => {
    if (weight < 0) {
      throw new RangeError(`a negative allocation weight: ${weight}`);
    }
    return running + BigInt(weight);
  }, 0n);

  if (total === 0n) {
    throw new RangeError("the allocation weights are all zero");
  }

  const shares: bigint[] = [];
  const remainders: { index: number; remainder: bigint }[] = [];
  let distributed = 0n;

  for (let index = 0; index < weights.length; index++) {
    const numerator = amount.minorUnits * BigInt(weights[index] ?? 0);
    const share = numerator / total;
    shares.push(share);
    remainders.push({ index, remainder: numerator - share * total });
    distributed += share;
  }

  let left = amount.minorUnits - distributed;
  const step = left < 0n ? -1n : 1n;
  remainders.sort((a, b) => {
    const byRemainder = b.remainder > a.remainder ? 1 : b.remainder < a.remainder ? -1 : 0;
    return byRemainder !== 0 ? byRemainder : a.index - b.index;
  });

  let position = 0;
  while (left !== 0n) {
    const target = remainders[position % remainders.length];
    if (target !== undefined) {
      shares[target.index] = (shares[target.index] ?? 0n) + step;
    }
    left -= step;
    position++;
  }

  return shares.map((share) => ({ minorUnits: share, currency: amount.currency }));
}

// ---------------------------------------------------------------------- text

/** The plain decimal, scaled to the currency's minor unit. */
export function toDecimalString(amount: Money): string {
  const digits = amount.currency.minorUnitDigits;
  const negative = amount.minorUnits < 0n;
  const absolute = (negative ? -amount.minorUnits : amount.minorUnits).toString();

  if (digits === 0) {
    return (negative ? "-" : "") + absolute;
  }
  const padded = absolute.padStart(digits + 1, "0");
  const whole = padded.slice(0, padded.length - digits);
  const fraction = padded.slice(padded.length - digits);
  return `${negative ? "-" : ""}${whole}.${fraction}`;
}

/**
 * How an amount crosses a boundary: minor units as a string, and the code.
 *
 * A string because JSON has one number type and it is a double. Sending 12345 as a JSON number
 * survives, sending 123456789012345678 does not, and the failure depends on the size of the
 * amount -- so it passes every test written with small numbers.
 */
export function toWire(amount: Money): { minorUnits: string; currency: string } {
  return { minorUnits: amount.minorUnits.toString(), currency: amount.currency.code };
}

export function fromWire(wire: { minorUnits: string; currency: string }): Money {
  return ofMinor(wire.minorUnits, wire.currency);
}

/** Formats for a person, in the conventions of pt-BR: `R$ 1.234,56`. */
export function formatBrazilian(amount: Money): string {
  const decimal = toDecimalString(amount);
  const negative = decimal.startsWith("-");
  const unsigned = negative ? decimal.slice(1) : decimal;
  const [whole = "0", fraction] = unsigned.split(".");

  const grouped = whole.replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  const symbol = amount.currency.code === "BRL" ? "R$ " : `${amount.currency.code} `;
  return `${negative ? "-" : ""}${symbol}${grouped}${fraction === undefined ? "" : `,${fraction}`}`;
}

export function toString(amount: Money): string {
  return `${toDecimalString(amount)} ${amount.currency.code}`;
}
