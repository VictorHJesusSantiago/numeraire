/**
 * OFX 1.0.2: the statement format every personal finance application still reads.
 *
 * The thing to know before writing one is that **OFX 1.x is SGML, not XML**. It looks like XML and
 * it is not: tags are not closed, there is no declaration, and the header is a block of
 * colon-separated key-value pairs before any markup at all. Generating it with an XML writer
 * produces a file that is valid XML and that no OFX reader accepts, which is a confusing afternoon.
 *
 * OFX 2.x *is* XML, and almost nothing consumes it. The banks that offer download offer 1.0.2,
 * because that is what Quicken and Money read, and personal finance software is the entire audience
 * for the format.
 *
 * Three details decide whether a file imports:
 *
 * 1. **`FITID` must be stable and unique per account.** It is how the reader recognises a
 *    transaction it has already imported. An identifier that changes between downloads duplicates
 *    every transaction in the customer's own records, and they will not thank anyone for it.
 * 2. **Dates carry a timezone suffix** — `20260310120000[-3:BRT]` — and a reader that gets a bare
 *    date applies its own zone, moving transactions across day boundaries.
 * 3. **The amount sign carries the direction.** Unlike every internal format here, OFX has no
 *    debit-credit flag: a debit is a negative number. Sending positive amounts for both makes every
 *    withdrawal look like a deposit.
 */

export type OfxTransaction = {
  /** Stable across downloads. The reader deduplicates on it. */
  readonly fitId: string;
  /** CREDIT, DEBIT, XFER, PAYMENT, FEE, INT. */
  readonly type: string;
  readonly postedAt: Date;
  /** Minor units. Negative for a debit — OFX has no direction flag. */
  readonly amountMinorUnits: bigint;
  readonly name: string;
  readonly memo?: string;
  readonly checkNumber?: string;
};

export type OfxAccount = {
  readonly bankId: string;
  readonly accountId: string;
  /** CHECKING, SAVINGS, MONEYMRKT, CREDITLINE. */
  readonly accountType: string;
  readonly currency: string;
};

export type OfxStatement = {
  readonly account: OfxAccount;
  readonly from: Date;
  readonly to: Date;
  readonly closingBalanceMinorUnits: bigint;
  readonly transactions: readonly OfxTransaction[];
  readonly generatedAt: Date;
  /** Minutes east of UTC. Brazil is -180. */
  readonly timezoneOffsetMinutes: number;
  readonly timezoneName: string;
};

export class OfxError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "OfxError";
  }
}

/**
 * Formats a date the way OFX wants it, with the zone suffix.
 *
 * A reader given a bare date applies its own timezone, which moves transactions across day
 * boundaries and makes a statement fail to reconcile against itself.
 */
export function formatDate(
  date: Date,
  offsetMinutes: number,
  zoneName: string,
): string {
  const shifted = new Date(date.getTime() + offsetMinutes * 60_000);
  const pad = (value: number, width = 2): string => String(value).padStart(width, "0");

  const stamp =
    `${shifted.getUTCFullYear()}${pad(shifted.getUTCMonth() + 1)}${pad(shifted.getUTCDate())}` +
    `${pad(shifted.getUTCHours())}${pad(shifted.getUTCMinutes())}${pad(shifted.getUTCSeconds())}`;

  const hours = offsetMinutes / 60;
  const sign = hours < 0 ? "-" : "+";
  const absolute = Math.abs(hours);
  const rendered = Number.isInteger(absolute) ? String(absolute) : absolute.toFixed(2);

  return `${stamp}[${sign}${rendered}:${zoneName}]`;
}

/** Formats an amount: a plain decimal with a full stop, signed. */
export function formatAmount(minorUnits: bigint, digits = 2): string {
  const negative = minorUnits < 0n;
  const absolute = (negative ? -minorUnits : minorUnits).toString().padStart(digits + 1, "0");
  const whole = absolute.slice(0, absolute.length - digits);
  const fraction = digits === 0 ? "" : `.${absolute.slice(absolute.length - digits)}`;
  return `${negative ? "-" : ""}${whole}${fraction}`;
}

/**
 * Escapes the characters SGML reserves.
 *
 * Only three, and the ampersand goes first — escaping it after the others turns the ampersand of
 * an escaped bracket into markup again.
 */
export function escapeSgml(value: string): string {
  return value.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

/**
 * Writes the statement.
 *
 * The header is colon-separated key-value pairs, then a blank line, then unclosed SGML tags. It is
 * not XML and an XML writer produces a file no reader accepts.
 */
export function writeOfx(statement: OfxStatement): string {
  const seen = new Set<string>();
  for (const transaction of statement.transactions) {
    if (transaction.fitId.trim() === "") {
      throw new OfxError("a transaction with no FITID cannot be deduplicated by the reader");
    }
    if (seen.has(transaction.fitId)) {
      // Two transactions sharing an identifier means the reader silently drops one.
      throw new OfxError(
        `the FITID ${transaction.fitId} appears twice; a reader deduplicates on it and would ` +
          `drop one of the two`,
      );
    }
    seen.add(transaction.fitId);
  }

  const { timezoneOffsetMinutes: offset, timezoneName: zone } = statement;
  const date = (value: Date): string => formatDate(value, offset, zone);

  const lines: string[] = [
    "OFXHEADER:100",
    "DATA:OFXSGML",
    "VERSION:102",
    "SECURITY:NONE",
    "ENCODING:USASCII",
    "CHARSET:1252",
    "COMPRESSION:NONE",
    "OLDFILEUID:NONE",
    "NEWFILEUID:NONE",
    "",
    "<OFX>",
    "<SIGNONMSGSRSV1>",
    "<SONRS>",
    "<STATUS>",
    "<CODE>0",
    "<SEVERITY>INFO",
    "</STATUS>",
    `<DTSERVER>${date(statement.generatedAt)}`,
    "<LANGUAGE>POR",
    "</SONRS>",
    "</SIGNONMSGSRSV1>",
    "<BANKMSGSRSV1>",
    "<STMTTRNRS>",
    "<TRNUID>1",
    "<STATUS>",
    "<CODE>0",
    "<SEVERITY>INFO",
    "</STATUS>",
    "<STMTRS>",
    `<CURDEF>${statement.account.currency}`,
    "<BANKACCTFROM>",
    `<BANKID>${statement.account.bankId}`,
    `<ACCTID>${statement.account.accountId}`,
    `<ACCTTYPE>${statement.account.accountType}`,
    "</BANKACCTFROM>",
    "<BANKTRANLIST>",
    `<DTSTART>${date(statement.from)}`,
    `<DTEND>${date(statement.to)}`,
  ];

  for (const transaction of statement.transactions) {
    lines.push("<STMTTRN>");
    lines.push(`<TRNTYPE>${transaction.type}`);
    lines.push(`<DTPOSTED>${date(transaction.postedAt)}`);
    lines.push(`<TRNAMT>${formatAmount(transaction.amountMinorUnits)}`);
    lines.push(`<FITID>${escapeSgml(transaction.fitId)}`);
    if (transaction.checkNumber !== undefined) {
      lines.push(`<CHECKNUM>${escapeSgml(transaction.checkNumber)}`);
    }
    lines.push(`<NAME>${escapeSgml(transaction.name).slice(0, 32)}`);
    if (transaction.memo !== undefined) {
      lines.push(`<MEMO>${escapeSgml(transaction.memo).slice(0, 255)}`);
    }
    lines.push("</STMTTRN>");
  }

  lines.push("</BANKTRANLIST>");
  lines.push("<LEDGERBAL>");
  lines.push(`<BALAMT>${formatAmount(statement.closingBalanceMinorUnits)}`);
  lines.push(`<DTASOF>${date(statement.to)}`);
  lines.push("</LEDGERBAL>");
  lines.push("</STMTRS>");
  lines.push("</STMTTRNRS>");
  lines.push("</BANKMSGSRSV1>");
  lines.push("</OFX>");

  return lines.join("\r\n") + "\r\n";
}

/**
 * The closing balance implied by the transactions, for checking the file against itself.
 *
 * A statement whose transactions do not reach its stated balance will not reconcile in the
 * customer's software, and they will report it as the bank's error — which it is.
 */
export function impliedClosingBalance(
  openingMinorUnits: bigint,
  transactions: readonly OfxTransaction[],
): bigint {
  return transactions.reduce(
    (running, transaction) => running + transaction.amountMinorUnits,
    openingMinorUnits,
  );
}
