/**
 * A CNAB 240 remittance file: the batch of payments a company sends its bank.
 *
 * The structure is five kinds of record, and the nesting is what makes the file verifiable:
 *
 * ```
 *   0  file header      one, at the top
 *   1    batch header   one per batch of payments
 *   3      detail       one segment A per payment, plus segment B for the payee's address
 *   5    batch trailer  carries the count and the total of the batch above it
 *   9  file trailer     carries the count of batches and of every record in the file
 * ```
 *
 * **The trailers are the whole point.** Each carries a count and a sum of what came before it, and
 * the bank checks them before processing anything. A file whose trailer says forty payments
 * totalling a million, containing thirty-nine payments totalling nine hundred thousand, is
 * rejected as a unit -- which is exactly the behaviour wanted, because the alternative is a bank
 * paying the thirty-nine and nobody noticing the fortieth is missing until the supplier calls.
 *
 * The counts are computed here from the records actually written, never passed in. A trailer built
 * from a caller's idea of how many payments there were is a check that agrees with the mistake.
 */

import {
  buildRecord,
  CnabError,
  filler,
  formatAmount,
  formatDate,
  formatTime,
  parseRecord,
  type FieldSpec,
} from "./record.ts";

export type Company = {
  readonly cnpj: string;
  readonly name: string;
  readonly bankCode: string;
  readonly branch: string;
  readonly branchDigit: string;
  readonly account: string;
  readonly accountDigit: string;
  readonly agreementNumber: string;
};

export type Payment = {
  readonly payeeName: string;
  readonly payeeDocument: string;
  readonly bankCode: string;
  readonly branch: string;
  readonly account: string;
  readonly accountDigit: string;
  readonly amountMinorUnits: bigint;
  readonly paymentDate: string;
  readonly ourReference: string;
};

// ---------------------------------------------------------------------- layouts

/** Record type 0: who is sending, to which bank, and when. */
const FILE_HEADER: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  filler(9, 9),
  { name: "companyRegistrationType", start: 18, length: 1, kind: "numeric" },
  { name: "companyRegistrationNumber", start: 19, length: 14, kind: "numeric" },
  { name: "agreementNumber", start: 33, length: 20, kind: "alphanumeric" },
  { name: "branch", start: 53, length: 5, kind: "numeric" },
  { name: "branchDigit", start: 58, length: 1, kind: "alphanumeric" },
  { name: "account", start: 59, length: 12, kind: "numeric" },
  { name: "accountDigit", start: 71, length: 1, kind: "alphanumeric" },
  { name: "branchAccountDigit", start: 72, length: 1, kind: "alphanumeric" },
  { name: "companyName", start: 73, length: 30, kind: "alphanumeric" },
  { name: "bankName", start: 103, length: 30, kind: "alphanumeric" },
  filler(133, 10),
  { name: "fileCode", start: 143, length: 1, kind: "numeric" },
  { name: "generatedDate", start: 144, length: 8, kind: "numeric" },
  { name: "generatedTime", start: 152, length: 6, kind: "numeric" },
  { name: "sequenceNumber", start: 158, length: 6, kind: "numeric" },
  { name: "layoutVersion", start: 164, length: 3, kind: "numeric" },
  { name: "recordDensity", start: 167, length: 5, kind: "numeric" },
  { name: "bankReserved", start: 172, length: 20, kind: "alphanumeric" },
  { name: "companyReserved", start: 192, length: 20, kind: "alphanumeric" },
  filler(212, 29),
];

/** Record type 1: the batch, its purpose and its payment method. */
const BATCH_HEADER: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  { name: "operation", start: 9, length: 1, kind: "alphanumeric" },
  { name: "serviceType", start: 10, length: 2, kind: "numeric" },
  { name: "paymentMethod", start: 12, length: 2, kind: "numeric" },
  { name: "layoutVersion", start: 14, length: 3, kind: "numeric" },
  filler(17, 1),
  { name: "companyRegistrationType", start: 18, length: 1, kind: "numeric" },
  { name: "companyRegistrationNumber", start: 19, length: 14, kind: "numeric" },
  { name: "agreementNumber", start: 33, length: 20, kind: "alphanumeric" },
  { name: "branch", start: 53, length: 5, kind: "numeric" },
  { name: "branchDigit", start: 58, length: 1, kind: "alphanumeric" },
  { name: "account", start: 59, length: 12, kind: "numeric" },
  { name: "accountDigit", start: 71, length: 1, kind: "alphanumeric" },
  { name: "branchAccountDigit", start: 72, length: 1, kind: "alphanumeric" },
  { name: "companyName", start: 73, length: 30, kind: "alphanumeric" },
  { name: "message", start: 103, length: 40, kind: "alphanumeric" },
  { name: "addressStreet", start: 143, length: 30, kind: "alphanumeric" },
  { name: "addressNumber", start: 173, length: 5, kind: "numeric" },
  { name: "addressComplement", start: 178, length: 15, kind: "alphanumeric" },
  { name: "addressCity", start: 193, length: 20, kind: "alphanumeric" },
  { name: "addressPostcode", start: 213, length: 8, kind: "numeric" },
  { name: "addressState", start: 221, length: 2, kind: "alphanumeric" },
  filler(223, 8),
  { name: "occurrences", start: 231, length: 10, kind: "alphanumeric" },
];

/** Record type 3, segment A: one payment. */
const SEGMENT_A: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  { name: "recordNumber", start: 9, length: 5, kind: "numeric" },
  { name: "segment", start: 14, length: 1, kind: "alphanumeric" },
  { name: "movementType", start: 15, length: 1, kind: "numeric" },
  { name: "movementInstruction", start: 16, length: 2, kind: "numeric" },
  { name: "chamber", start: 18, length: 3, kind: "numeric" },
  { name: "payeeBankCode", start: 21, length: 3, kind: "numeric" },
  { name: "payeeBranch", start: 24, length: 5, kind: "numeric" },
  { name: "payeeBranchDigit", start: 29, length: 1, kind: "alphanumeric" },
  { name: "payeeAccount", start: 30, length: 12, kind: "numeric" },
  { name: "payeeAccountDigit", start: 42, length: 1, kind: "alphanumeric" },
  { name: "payeeBranchAccountDigit", start: 43, length: 1, kind: "alphanumeric" },
  { name: "payeeName", start: 44, length: 30, kind: "alphanumeric" },
  { name: "ourReference", start: 74, length: 20, kind: "alphanumeric" },
  { name: "paymentDate", start: 94, length: 8, kind: "numeric" },
  { name: "currency", start: 102, length: 3, kind: "alphanumeric" },
  { name: "currencyAmount", start: 105, length: 15, kind: "numeric" },
  { name: "amount", start: 120, length: 15, kind: "numeric" },
  { name: "bankReference", start: 135, length: 20, kind: "alphanumeric" },
  { name: "actualDate", start: 155, length: 8, kind: "numeric" },
  { name: "actualAmount", start: 163, length: 15, kind: "numeric" },
  { name: "otherInformation", start: 178, length: 40, kind: "alphanumeric" },
  { name: "purposeCode", start: 218, length: 2, kind: "alphanumeric" },
  { name: "purposeComplement", start: 220, length: 5, kind: "alphanumeric" },
  filler(225, 6),
  { name: "occurrences", start: 231, length: 10, kind: "alphanumeric" },
];

/** Record type 5: the batch's count and total. */
const BATCH_TRAILER: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  filler(9, 9),
  { name: "recordCount", start: 18, length: 6, kind: "numeric" },
  { name: "totalAmount", start: 24, length: 18, kind: "numeric" },
  { name: "totalQuantity", start: 42, length: 18, kind: "numeric" },
  { name: "debitNoticeNumber", start: 60, length: 6, kind: "numeric" },
  filler(66, 165),
  { name: "occurrences", start: 231, length: 10, kind: "alphanumeric" },
];

/** Record type 9: the file's counts. */
const FILE_TRAILER: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  filler(9, 9),
  { name: "batchCount", start: 18, length: 6, kind: "numeric" },
  { name: "recordCount", start: 24, length: 6, kind: "numeric" },
  { name: "accountCount", start: 30, length: 6, kind: "numeric" },
  filler(36, 205),
];

// ---------------------------------------------------------------------- building

export type RemittanceOptions = {
  readonly company: Company;
  readonly bankName: string;
  readonly payments: readonly Payment[];
  readonly generatedDate: string;
  readonly sequenceNumber: number;
};

/**
 * Builds the whole file.
 *
 * The counts and totals in the trailers are computed from the records that were actually written.
 * Passing them in would produce a check that agrees with whatever mistake the caller made, which
 * is the same as having no check.
 */
export function buildRemittance(options: RemittanceOptions): string {
  const { company, payments } = options;
  if (payments.length === 0) {
    throw new CnabError("a remittance file with no payments has nothing to instruct");
  }

  const lines: string[] = [];
  const batch = "1";

  lines.push(
    buildRecord(FILE_HEADER, {
      bankCode: company.bankCode,
      batch: "0",
      recordType: "0",
      filler9: "",
      companyRegistrationType: "2",
      companyRegistrationNumber: company.cnpj,
      agreementNumber: company.agreementNumber,
      branch: company.branch,
      branchDigit: company.branchDigit,
      account: company.account,
      accountDigit: company.accountDigit,
      branchAccountDigit: "",
      companyName: company.name,
      bankName: options.bankName,
      filler133: "",
      fileCode: "1",
      generatedDate: formatDate(options.generatedDate),
      generatedTime: formatTime(0, 0, 0),
      sequenceNumber: String(options.sequenceNumber),
      layoutVersion: "103",
      recordDensity: "0",
      bankReserved: "",
      companyReserved: "",
      filler212: "",
    }),
  );

  lines.push(
    buildRecord(BATCH_HEADER, {
      bankCode: company.bankCode,
      batch,
      recordType: "1",
      operation: "C",
      serviceType: "20",
      paymentMethod: "01",
      layoutVersion: "046",
      filler17: "",
      companyRegistrationType: "2",
      companyRegistrationNumber: company.cnpj,
      agreementNumber: company.agreementNumber,
      branch: company.branch,
      branchDigit: company.branchDigit,
      account: company.account,
      accountDigit: company.accountDigit,
      branchAccountDigit: "",
      companyName: company.name,
      message: "",
      addressStreet: "",
      addressNumber: "0",
      addressComplement: "",
      addressCity: "",
      addressPostcode: "0",
      addressState: "",
      filler223: "",
      occurrences: "",
    }),
  );

  let total = 0n;
  payments.forEach((payment, index) => {
    total += payment.amountMinorUnits;
    lines.push(
      buildRecord(SEGMENT_A, {
        bankCode: company.bankCode,
        batch,
        recordType: "3",
        recordNumber: String(index + 1),
        segment: "A",
        movementType: "0",
        movementInstruction: "0",
        chamber: "0",
        payeeBankCode: payment.bankCode,
        payeeBranch: payment.branch,
        payeeBranchDigit: "",
        payeeAccount: payment.account,
        payeeAccountDigit: payment.accountDigit,
        payeeBranchAccountDigit: "",
        payeeName: payment.payeeName,
        ourReference: payment.ourReference,
        paymentDate: formatDate(payment.paymentDate),
        currency: "BRL",
        currencyAmount: "0",
        amount: formatAmount(payment.amountMinorUnits),
        bankReference: "",
        actualDate: "0",
        actualAmount: "0",
        otherInformation: "",
        purposeCode: "",
        purposeComplement: "",
        filler225: "",
        occurrences: "",
      }),
    );
  });

  // The batch trailer counts its own header and trailer as well as the details: header, details,
  // trailer. Counting only the details is the commonest error in a hand-built file, and the bank
  // rejects the whole batch for it.
  const batchRecordCount = payments.length + 2;

  lines.push(
    buildRecord(BATCH_TRAILER, {
      bankCode: company.bankCode,
      batch,
      recordType: "5",
      filler9: "",
      recordCount: String(batchRecordCount),
      totalAmount: total.toString(),
      totalQuantity: "0",
      debitNoticeNumber: "0",
      filler66: "",
      occurrences: "",
    }),
  );

  lines.push(
    buildRecord(FILE_TRAILER, {
      bankCode: company.bankCode,
      batch: "9999",
      recordType: "9",
      filler9: "",
      batchCount: "1",
      recordCount: String(lines.length + 1),
      accountCount: "0",
      filler36: "",
    }),
  );

  // CRLF, and a trailing one. Both are in the specification and both are checked by real banks.
  return lines.join("\r\n") + "\r\n";
}

// ---------------------------------------------------------------------- verifying

export type VerificationProblem = {
  readonly line: number;
  readonly problem: string;
};

/**
 * Checks a file against its own trailers.
 *
 * This is what the receiving bank does before it processes anything, and running it before sending
 * is how a company finds out about a bad file while it can still fix it rather than after a
 * rejection two days later.
 */
export function verifyRemittance(file: string): VerificationProblem[] {
  const problems: VerificationProblem[] = [];
  const lines = file.split("\r\n").filter((line) => line.length > 0);

  lines.forEach((line, index) => {
    if (line.length !== 240) {
      problems.push({
        line: index + 1,
        problem: `the line is ${line.length} characters and must be exactly 240`,
      });
    }
  });
  if (problems.length > 0) {
    return problems;
  }

  let declaredTotal: bigint | null = null;
  let declaredBatchRecords: number | null = null;
  let actualTotal = 0n;
  let actualBatchRecords = 0;

  lines.forEach((line, index) => {
    const recordType = line.charAt(7);

    if (recordType === "1" || recordType === "3" || recordType === "5") {
      actualBatchRecords++;
    }
    if (recordType === "3" && line.charAt(13) === "A") {
      actualTotal += BigInt(parseRecord(SEGMENT_A, line).amount ?? "0");
    }
    if (recordType === "5") {
      const trailer = parseRecord(BATCH_TRAILER, line);
      declaredTotal = BigInt(trailer.totalAmount ?? "0");
      declaredBatchRecords = Number(trailer.recordCount ?? "0");
    }
    if (recordType === "9") {
      const trailer = parseRecord(FILE_TRAILER, line);
      const declaredRecords = Number(trailer.recordCount ?? "0");
      if (declaredRecords !== lines.length) {
        problems.push({
          line: index + 1,
          problem: `the file trailer declares ${declaredRecords} records and the file has ${lines.length}`,
        });
      }
    }
  });

  if (declaredTotal !== null && declaredTotal !== actualTotal) {
    problems.push({
      line: lines.length - 1,
      problem:
        `the batch trailer declares a total of ${declaredTotal} and the details come to ` +
        `${actualTotal}; the bank rejects the whole batch for this, which is the behaviour wanted`,
    });
  }
  if (declaredBatchRecords !== null && declaredBatchRecords !== actualBatchRecords) {
    problems.push({
      line: lines.length - 1,
      problem:
        `the batch trailer declares ${declaredBatchRecords} records and the batch has ` +
        `${actualBatchRecords} (the header and trailer count towards it)`,
    });
  }
  return problems;
}

/** The payments a file contains, read back out of it. */
export function readPayments(file: string): { payeeName: string; amountMinorUnits: bigint }[] {
  return file
    .split("\r\n")
    .filter((line) => line.length === 240 && line.charAt(7) === "3" && line.charAt(13) === "A")
    .map((line) => {
      const fields = parseRecord(SEGMENT_A, line);
      return {
        payeeName: fields.payeeName ?? "",
        amountMinorUnits: BigInt(fields.amount ?? "0"),
      };
    });
}
