/**
 * CNAB 400: the older layout, still in use, and structurally different from 240.
 *
 * The two are not versions of one another. CNAB 240 has batches -- a file header, batch headers,
 * details, batch trailers, a file trailer -- and 400 has none: a file header, a flat run of detail
 * records, and a file trailer. A system that treats 400 as "240 with wider records" produces a file
 * with batch records in it that no bank will read.
 *
 * The record is 400 characters rather than 240, and the extra width is not extra information: it is
 * the same fields laid out less densely, because the layout predates the pressure to fit more into
 * a fixed-length record. What 400 lacks is the segment structure, so a payment needing a payee
 * address or a barcode cannot express it -- which is why 240 exists and why a company sending
 * boletos has to move.
 *
 * The two share their discipline: numeric fields pad left with zeros, alphanumeric right with
 * spaces, a value longer than its field is an error rather than a truncation, and the trailer
 * carries counts the receiving bank checks before processing anything.
 */

import { CnabError, padField, parseRecord, type FieldSpec } from "./record.ts";

/** Every CNAB 400 record is this long. */
export const RECORD_LENGTH_400 = 400;

/** Record type 0: who is sending and to whom. */
const FILE_HEADER_400: readonly FieldSpec[] = [
  { name: "recordType", start: 1, length: 1, kind: "numeric" },
  { name: "operation", start: 2, length: 1, kind: "numeric" },
  { name: "literalOperation", start: 3, length: 7, kind: "alphanumeric" },
  { name: "serviceCode", start: 10, length: 2, kind: "numeric" },
  { name: "literalService", start: 12, length: 15, kind: "alphanumeric" },
  { name: "agreementNumber", start: 27, length: 20, kind: "alphanumeric" },
  { name: "companyName", start: 47, length: 30, kind: "alphanumeric" },
  { name: "bankCode", start: 77, length: 3, kind: "numeric" },
  { name: "bankName", start: 80, length: 15, kind: "alphanumeric" },
  { name: "generatedDate", start: 95, length: 6, kind: "numeric" },
  { name: "filler101", start: 101, length: 294, kind: "alphanumeric" },
  { name: "sequenceNumber", start: 395, length: 6, kind: "numeric" },
];

/** Record type 1: one payment. */
const DETAIL_400: readonly FieldSpec[] = [
  { name: "recordType", start: 1, length: 1, kind: "numeric" },
  { name: "registrationType", start: 2, length: 2, kind: "numeric" },
  { name: "registrationNumber", start: 4, length: 14, kind: "numeric" },
  { name: "agreementNumber", start: 18, length: 20, kind: "alphanumeric" },
  { name: "ourReference", start: 38, length: 25, kind: "alphanumeric" },
  { name: "payeeBankCode", start: 63, length: 3, kind: "numeric" },
  { name: "payeeBranch", start: 66, length: 5, kind: "numeric" },
  { name: "payeeAccount", start: 71, length: 12, kind: "numeric" },
  { name: "payeeAccountDigit", start: 83, length: 1, kind: "alphanumeric" },
  { name: "payeeName", start: 84, length: 40, kind: "alphanumeric" },
  { name: "paymentDate", start: 124, length: 8, kind: "numeric" },
  { name: "currency", start: 132, length: 3, kind: "alphanumeric" },
  { name: "amount", start: 135, length: 15, kind: "numeric" },
  { name: "filler150", start: 150, length: 245, kind: "alphanumeric" },
  { name: "sequenceNumber", start: 395, length: 6, kind: "numeric" },
];

/** Record type 9: the counts. */
const FILE_TRAILER_400: readonly FieldSpec[] = [
  { name: "recordType", start: 1, length: 1, kind: "numeric" },
  { name: "recordCount", start: 2, length: 6, kind: "numeric" },
  { name: "totalAmount", start: 8, length: 17, kind: "numeric" },
  { name: "filler25", start: 25, length: 370, kind: "alphanumeric" },
  { name: "sequenceNumber", start: 395, length: 6, kind: "numeric" },
];

/** Builds one record of the 400 layout. */
function build400(
  specs: readonly FieldSpec[],
  values: Readonly<Record<string, string>>,
): string {
  let position = 1;
  let line = "";

  for (const spec of specs) {
    if (spec.start !== position) {
      throw new CnabError(
        `${spec.name} starts at ${spec.start} and the previous field ended at ${position - 1}`,
      );
    }
    const value = values[spec.name];
    if (value === undefined) {
      throw new CnabError(`${spec.name} has no value`);
    }
    line += padField(spec, value);
    position += spec.length;
  }

  if (line.length !== RECORD_LENGTH_400) {
    throw new CnabError(
      `the record came to ${line.length} characters and must be exactly ${RECORD_LENGTH_400}`,
    );
  }
  return line;
}

export type Payment400 = {
  readonly ourReference: string;
  readonly payeeName: string;
  readonly bankCode: string;
  readonly branch: string;
  readonly account: string;
  readonly accountDigit: string;
  readonly amountMinorUnits: bigint;
  readonly paymentDate: string;
};

export type File400Options = {
  readonly companyName: string;
  readonly cnpj: string;
  readonly bankCode: string;
  readonly bankName: string;
  readonly agreementNumber: string;
  readonly generatedDate: string;
  readonly payments: readonly Payment400[];
};

function ddmmyy(isoDate: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (match === null) {
    throw new CnabError(`not an ISO date: ${isoDate}`);
  }
  return `${match[3]}${match[2]}${match[1]?.slice(2)}`;
}

function ddmmyyyy(isoDate: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate);
  if (match === null) {
    throw new CnabError(`not an ISO date: ${isoDate}`);
  }
  return `${match[3]}${match[2]}${match[1]}`;
}

/**
 * Builds a CNAB 400 file.
 *
 * <p>No batch records. A file with them in it is a 240 file with wide records and no bank reads it.
 */
export function build400File(options: File400Options): string {
  if (options.payments.length === 0) {
    throw new CnabError("a file with no payments instructs nothing");
  }

  const lines: string[] = [];

  lines.push(
    build400(FILE_HEADER_400, {
      recordType: "0",
      operation: "1",
      literalOperation: "REMESSA",
      serviceCode: "01",
      literalService: "PAGAMENTO",
      agreementNumber: options.agreementNumber,
      companyName: options.companyName,
      bankCode: options.bankCode,
      bankName: options.bankName,
      generatedDate: ddmmyy(options.generatedDate),
      filler101: "",
      sequenceNumber: "1",
    }),
  );

  let total = 0n;
  options.payments.forEach((payment, index) => {
    total += payment.amountMinorUnits;
    lines.push(
      build400(DETAIL_400, {
        recordType: "1",
        registrationType: "02",
        registrationNumber: options.cnpj,
        agreementNumber: options.agreementNumber,
        ourReference: payment.ourReference,
        payeeBankCode: payment.bankCode,
        payeeBranch: payment.branch,
        payeeAccount: payment.account,
        payeeAccountDigit: payment.accountDigit,
        payeeName: payment.payeeName,
        paymentDate: ddmmyyyy(payment.paymentDate),
        currency: "BRL",
        amount: payment.amountMinorUnits.toString(),
        filler150: "",
        sequenceNumber: String(index + 2),
      }),
    );
  });

  lines.push(
    build400(FILE_TRAILER_400, {
      recordType: "9",
      // The count includes the header and the trailer, as it does in the 240 layout.
      recordCount: String(lines.length + 1),
      totalAmount: total.toString(),
      filler25: "",
      sequenceNumber: String(lines.length + 1),
    }),
  );

  return lines.join("\r\n") + "\r\n";
}

/** Checks a 400 file against its own trailer. */
export function verify400(file: string): string[] {
  const problems: string[] = [];
  const lines = file.split("\r\n").filter((line) => line.length > 0);

  lines.forEach((line, index) => {
    if (line.length !== RECORD_LENGTH_400) {
      problems.push(
        `record ${index + 1} is ${line.length} characters and must be exactly ${RECORD_LENGTH_400}`,
      );
    }
  });
  if (problems.length > 0) {
    return problems;
  }

  // A batch record in a 400 file is the mistake this catches: it means a 240 builder produced it.
  for (const [index, line] of lines.entries()) {
    const type = line.charAt(0);
    if (type === "5" || type === "3") {
      problems.push(
        `record ${index + 1} is a type ${type} batch record; the 400 layout has no batches, and a ` +
          `file with them was built by a 240 writer`,
      );
    }
  }

  let total = 0n;
  let details = 0;
  for (const line of lines) {
    if (line.charAt(0) === "1") {
      details++;
      total += BigInt(parseRecord(DETAIL_400, line).amount ?? "0");
    }
  }

  const trailer = lines.find((line) => line.charAt(0) === "9");
  if (trailer !== undefined) {
    const fields = parseRecord(FILE_TRAILER_400, trailer);
    const declaredCount = Number(fields.recordCount ?? "0");
    const declaredTotal = BigInt(fields.totalAmount ?? "0");

    if (declaredCount !== lines.length) {
      problems.push(
        `the trailer declares ${declaredCount} records and the file has ${lines.length}`,
      );
    }
    if (declaredTotal !== total) {
      problems.push(
        `the trailer declares a total of ${declaredTotal} and the ${details} details come to ${total}`,
      );
    }
  }
  return problems;
}

/** The payments a 400 file contains. */
export function read400Payments(
  file: string,
): { payeeName: string; amountMinorUnits: bigint }[] {
  return file
    .split("\r\n")
    .filter((line) => line.length === RECORD_LENGTH_400 && line.charAt(0) === "1")
    .map((line) => {
      const fields = parseRecord(DETAIL_400, line);
      return {
        payeeName: fields.payeeName ?? "",
        amountMinorUnits: BigInt(fields.amount ?? "0"),
      };
    });
}
