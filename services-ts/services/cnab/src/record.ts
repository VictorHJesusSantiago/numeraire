/**
 * Fixed-width record fields, as CNAB 240 defines them.
 *
 * A CNAB line is exactly 240 characters and every field is at a stated position. There are no
 * delimiters, no lengths on the wire and no way to recover from a field that is one character
 * wrong: everything after it shifts, and the file is either rejected wholesale or -- far worse --
 * accepted with a payment amount that is part of somebody's account number.
 *
 * So the two rules that matter are enforced here rather than trusted to each caller:
 *
 * 1. **Numeric fields pad with zeros on the left; alphanumeric fields pad with spaces on the
 *    right.** An amount is a number and `000000001000` is ten reais; a name is a label and
 *    `EMPRESA   ` is the same company as `EMPRESA`. Swapping the directions turns ten reais into a
 *    hundred million.
 * 2. **A value longer than its field is an error, not a truncation.** Silently cutting a field
 *    produces a syntactically valid file with a wrong account number in it, which the bank will
 *    happily pay.
 *
 * Amounts carry no decimal point. The last two digits are the centavos, by position, so 1234.56
 * is written `000000000123456`. A file with a full stop in an amount field is rejected by every
 * bank.
 */

export type FieldKind = "numeric" | "alphanumeric";

export type FieldSpec = {
  readonly name: string;
  /** One-based, as the CNAB layouts are published -- so a spec can be read against the manual. */
  readonly start: number;
  readonly length: number;
  readonly kind: FieldKind;
};

export class CnabError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "CnabError";
  }
}

/**
 * Pads a value into its field.
 *
 * The one-based positions are checked against each other when the record is assembled, so a spec
 * with a gap or an overlap fails at build time rather than producing a file whose fields are all
 * one place out.
 */
export function padField(spec: FieldSpec, value: string): string {
  if (value.length > spec.length) {
    throw new CnabError(
      `${spec.name} holds ${spec.length} characters and was given ${value.length} ` +
        `(${JSON.stringify(value)}); truncating would produce a valid file with wrong data in it`,
    );
  }
  if (spec.kind === "numeric") {
    if (!/^\d*$/.test(value)) {
      throw new CnabError(`${spec.name} is numeric and was given ${JSON.stringify(value)}`);
    }
    return value.padStart(spec.length, "0");
  }
  return sanitise(value).padEnd(spec.length, " ");
}

/**
 * Strips accents and anything outside the character set CNAB accepts.
 *
 * The files are read by systems that predate Unicode by decades. A name with an accent either
 * arrives mangled or shifts every subsequent byte, depending on the encoding the bank assumes --
 * so the transliteration happens here, deliberately, rather than being discovered downstream.
 */
export function sanitise(value: string): string {
  return value
    .normalize("NFD")
    .replace(/[̀-ͯ]/g, "")
    .toUpperCase()
    .replace(/[^A-Z0-9 .,\-/()]/g, " ");
}

/**
 * Formats an amount in minor units for a CNAB numeric field: digits only, no separator.
 *
 * The decimal point is implied by position. A file carrying `1234.56` in an amount field is
 * rejected, and one carrying `123456` where the layout expected `12345600` pays a hundredth of
 * what was intended.
 */
export function formatAmount(minorUnits: bigint): string {
  if (minorUnits < 0n) {
    throw new CnabError("a CNAB amount is not negative; the operation code carries the direction");
  }
  return minorUnits.toString();
}

/** Formats a date as DDMMAAAA, which is the CNAB order and not the ISO one. */
export function formatDate(isoDate: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (match === null) {
    throw new CnabError(`not an ISO date: ${isoDate}`);
  }
  return `${match[3]}${match[2]}${match[1]}`;
}

/** Formats a time as HHMMSS. */
export function formatTime(hours: number, minutes: number, seconds: number): string {
  const two = (value: number): string => value.toString().padStart(2, "0");
  return `${two(hours)}${two(minutes)}${two(seconds)}`;
}

/**
 * Assembles one 240-character line from a spec and its values.
 *
 * The spec is validated as it is used: fields must start where the previous one ended, with no gap
 * and no overlap, and the whole must come to exactly 240. A layout that does not is a
 * transcription error from the manual, and catching it here is the difference between a failed
 * build and a rejected file.
 */
export function buildRecord(
  specs: readonly FieldSpec[],
  values: Readonly<Record<string, string>>,
  totalLength = 240,
): string {
  let position = 1;
  let line = "";

  for (const spec of specs) {
    if (spec.start !== position) {
      throw new CnabError(
        `${spec.name} starts at ${spec.start} and the previous field ended at ${position - 1}: ` +
          `the layout has a ${spec.start > position ? "gap" : "overlap"}`,
      );
    }
    const value = values[spec.name];
    if (value === undefined) {
      throw new CnabError(`${spec.name} has no value`);
    }
    line += padField(spec, value);
    position += spec.length;
  }

  if (line.length !== totalLength) {
    throw new CnabError(
      `the record came to ${line.length} characters and must be exactly ${totalLength}`,
    );
  }
  return line;
}

/** Reads the fields back out of a line. */
export function parseRecord(
  specs: readonly FieldSpec[],
  line: string,
): Record<string, string> {
  const values: Record<string, string> = {};
  for (const spec of specs) {
    const raw = line.slice(spec.start - 1, spec.start - 1 + spec.length);
    values[spec.name] = spec.kind === "numeric" ? raw : raw.trimEnd();
  }
  return values;
}

/** A filler field: the unused space a layout reserves. */
export function filler(start: number, length: number, name = `filler${start}`): FieldSpec {
  return { name, start, length, kind: "alphanumeric" };
}
