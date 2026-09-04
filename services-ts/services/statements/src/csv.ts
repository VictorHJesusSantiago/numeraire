/**
 * CSV export, with the two problems that make it harder than it looks.
 *
 * **Escaping.** A field containing a comma, a quote or a newline has to be quoted, and a quote
 * inside a quoted field is doubled rather than backslashed. A Pix payer chooses the remittance
 * text, so this is attacker-controlled input, and getting it wrong shifts every subsequent column
 * on that row -- which silently moves an amount into a description field in the customer's
 * spreadsheet.
 *
 * **Formula injection.** A field beginning with `=`, `+`, `-` or `@` is evaluated as a formula by
 * Excel, LibreOffice and Sheets when the file is opened. A description of
 * `=HYPERLINK("http://...","Click")` becomes a live link; `=cmd|'/c calc'!A1` has been used to run
 * commands. The customer opened a bank statement and the bank handed the attacker a formula. The
 * fix is to prefix such fields with a tab or an apostrophe, and it has to happen for every
 * user-supplied field rather than for the ones someone remembered.
 *
 * The separator is a decision rather than a constant: Brazilian Excel expects semicolons and a
 * comma decimal, because the locale uses a comma for decimals and cannot then use it as a
 * separator. A file written with commas opens as a single column, and the customer reports the
 * export as broken.
 */

export type CsvDialect = {
  readonly separator: string;
  readonly decimalSeparator: string;
  readonly lineEnding: string;
  readonly includeByteOrderMark: boolean;
};

/**
 * What Brazilian Excel expects: semicolons, a comma decimal, CRLF, and a byte order mark.
 *
 * The mark is what makes Excel read the file as UTF-8. Without it accented names arrive mangled,
 * and it is the single commonest complaint about a CSV export in Brazil.
 */
export const BRAZILIAN_EXCEL: CsvDialect = {
  separator: ";",
  decimalSeparator: ",",
  lineEnding: "\r\n",
  includeByteOrderMark: true,
};

/** The interchange default: commas, a full stop, LF, no mark. */
export const RFC_4180: CsvDialect = {
  separator: ",",
  decimalSeparator: ".",
  lineEnding: "\r\n",
  includeByteOrderMark: false,
};

/**
 * Escapes one field.
 *
 * Quoting when the field contains the separator, a quote or a newline; doubling any quote inside.
 * And neutralising a leading formula character -- but only for text that came from outside.
 *
 * `guardFormulas` is not a convenience flag. A negative amount begins with a minus sign, which is
 * one of the characters the formula guard neutralises, so guarding an amount column turns every
 * debit into the text `'-3850,00` -- which Excel right-aligns as a string, refuses to sum, and
 * displays with a visible apostrophe. Applying the guard to every column is the obvious
 * implementation and it silently breaks every statement containing a withdrawal.
 *
 * So the guard goes where the danger is: descriptions and references, which the payer chooses. Not
 * on values this code formatted itself.
 */
export function escapeField(
  value: string,
  dialect: CsvDialect,
  guardFormulas = true,
): string {
  let field = value;

  // Formula injection. Excel, LibreOffice and Sheets all evaluate a field starting with one of
  // these, and a bank statement is a file customers open without thinking.
  if (guardFormulas && /^[=+\-@\t\r]/.test(field)) {
    field = `'${field}`;
  }

  const needsQuoting =
    field.includes(dialect.separator) ||
    field.includes('"') ||
    field.includes("\n") ||
    field.includes("\r");

  return needsQuoting ? `"${field.replace(/"/g, '""')}"` : field;
}

/** Formats an amount in the dialect's decimal convention. */
export function formatAmount(
  minorUnits: bigint,
  dialect: CsvDialect,
  digits = 2,
): string {
  const negative = minorUnits < 0n;
  const absolute = (negative ? -minorUnits : minorUnits).toString().padStart(digits + 1, "0");
  const whole = absolute.slice(0, absolute.length - digits);
  const fraction = absolute.slice(absolute.length - digits);
  const decimal = digits === 0 ? whole : `${whole}${dialect.decimalSeparator}${fraction}`;
  return `${negative ? "-" : ""}${decimal}`;
}

export type StatementRow = {
  readonly date: string;
  readonly description: string;
  readonly document?: string;
  readonly amountMinorUnits: bigint;
  readonly balanceMinorUnits: bigint;
};

/** Writes a statement as CSV. */
export function writeCsv(
  rows: readonly StatementRow[],
  dialect: CsvDialect = BRAZILIAN_EXCEL,
): string {
  const header = ["Data", "Descricao", "Documento", "Valor", "Saldo"];

  const lines = [
    header.map((field) => escapeField(field, dialect, false)).join(dialect.separator),
  ];

  for (const row of rows) {
    lines.push(
      [
        escapeField(row.date, dialect),
        escapeField(row.description, dialect),
        escapeField(row.document ?? "", dialect),
        // No formula guard on the amounts: they are numbers this code formatted, and guarding
        // them would prefix every negative with an apostrophe.
        escapeField(formatAmount(row.amountMinorUnits, dialect), dialect, false),
        escapeField(formatAmount(row.balanceMinorUnits, dialect), dialect, false),
      ].join(dialect.separator),
    );
  }

  const body = lines.join(dialect.lineEnding) + dialect.lineEnding;
  // The byte order mark is what makes Excel read UTF-8. Without it, accented names arrive mangled.
  return dialect.includeByteOrderMark ? "﻿" + body : body;
}

/**
 * Reads a CSV back, for testing that what was written can be read.
 *
 * A minimal reader: it handles quoting and doubled quotes, which is what the writer produces.
 */
export function parseCsv(text: string, dialect: CsvDialect = BRAZILIAN_EXCEL): string[][] {
  const content = text.startsWith("﻿") ? text.slice(1) : text;
  const rows: string[][] = [];
  let row: string[] = [];
  let field = "";
  let inQuotes = false;
  let position = 0;

  while (position < content.length) {
    const character = content[position];

    if (inQuotes) {
      if (character === '"') {
        if (content[position + 1] === '"') {
          field += '"';
          position += 2;
          continue;
        }
        inQuotes = false;
        position++;
        continue;
      }
      field += character;
      position++;
      continue;
    }

    if (character === '"') {
      inQuotes = true;
      position++;
      continue;
    }
    if (character === dialect.separator) {
      row.push(field);
      field = "";
      position++;
      continue;
    }
    if (character === "\r" || character === "\n") {
      if (character === "\r" && content[position + 1] === "\n") {
        position++;
      }
      row.push(field);
      rows.push(row);
      row = [];
      field = "";
      position++;
      continue;
    }
    field += character;
    position++;
  }

  if (field !== "" || row.length > 0) {
    row.push(field);
    rows.push(row);
  }
  return rows;
}
