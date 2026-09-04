/**
 * CNAB 240 segments B and J: the records that carry what segment A has no room for.
 *
 * Segment A holds a payment: who, where, how much, when. It has no space for a payee's address and
 * no space for a barcode, and both are needed for particular payment methods — so the layout adds
 * records rather than widening the one it has.
 *
 * <ul>
 *   <li><b>Segment B</b> follows an A and carries the payee's address and document. It is required
 *       for TED above a threshold and for any payment where the receiving bank must identify the
 *       payee independently. A file that omits it for such a payment is accepted and the payment is
 *       returned days later, which is the worst of both.
 *   <li><b>Segment J</b> replaces A entirely for a boleto payment: it carries the 44-digit barcode
 *       and the amounts, because a boleto is identified by its code and not by an account.
 * </ul>
 *
 * <p><b>The order is structural.</b> A segment B belongs to the segment A immediately before it,
 * and a file whose segments are reordered attaches the wrong address to the wrong payment — which
 * is not detected by any total, because the money is right and only the identity is wrong.
 */

import { buildRecord, CnabError, filler, formatAmount, formatDate, type FieldSpec } from "./record.ts";

/** Segment B: the payee's address and document. */
const SEGMENT_B: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  { name: "recordNumber", start: 9, length: 5, kind: "numeric" },
  { name: "segment", start: 14, length: 1, kind: "alphanumeric" },
  filler(15, 3),
  { name: "registrationType", start: 18, length: 1, kind: "numeric" },
  { name: "registrationNumber", start: 19, length: 14, kind: "numeric" },
  { name: "addressStreet", start: 33, length: 30, kind: "alphanumeric" },
  { name: "addressNumber", start: 63, length: 5, kind: "numeric" },
  { name: "addressComplement", start: 68, length: 15, kind: "alphanumeric" },
  { name: "addressDistrict", start: 83, length: 15, kind: "alphanumeric" },
  { name: "addressCity", start: 98, length: 20, kind: "alphanumeric" },
  { name: "addressPostcode", start: 118, length: 8, kind: "numeric" },
  { name: "addressState", start: 126, length: 2, kind: "alphanumeric" },
  { name: "dueDate", start: 128, length: 8, kind: "numeric" },
  { name: "documentAmount", start: 136, length: 15, kind: "numeric" },
  { name: "discount", start: 151, length: 15, kind: "numeric" },
  { name: "surcharge", start: 166, length: 15, kind: "numeric" },
  { name: "fine", start: 181, length: 15, kind: "numeric" },
  { name: "payeeNote", start: 196, length: 15, kind: "alphanumeric" },
  filler(211, 15),
  { name: "paymentPurpose", start: 226, length: 2, kind: "alphanumeric" },
  filler(228, 3),
  { name: "occurrences", start: 231, length: 10, kind: "alphanumeric" },
];

/** Segment J: a boleto payment, identified by its barcode. */
const SEGMENT_J: readonly FieldSpec[] = [
  { name: "bankCode", start: 1, length: 3, kind: "numeric" },
  { name: "batch", start: 4, length: 4, kind: "numeric" },
  { name: "recordType", start: 8, length: 1, kind: "numeric" },
  { name: "recordNumber", start: 9, length: 5, kind: "numeric" },
  { name: "segment", start: 14, length: 1, kind: "alphanumeric" },
  { name: "movementType", start: 15, length: 1, kind: "numeric" },
  { name: "movementInstruction", start: 16, length: 2, kind: "numeric" },
  { name: "barcode", start: 18, length: 44, kind: "numeric" },
  { name: "beneficiaryName", start: 62, length: 30, kind: "alphanumeric" },
  { name: "dueDate", start: 92, length: 8, kind: "numeric" },
  { name: "nominalAmount", start: 100, length: 15, kind: "numeric" },
  { name: "discount", start: 115, length: 15, kind: "numeric" },
  { name: "surcharge", start: 130, length: 15, kind: "numeric" },
  { name: "paymentDate", start: 145, length: 8, kind: "numeric" },
  { name: "paidAmount", start: 153, length: 15, kind: "numeric" },
  filler(168, 15),
  { name: "ourReference", start: 183, length: 20, kind: "alphanumeric" },
  filler(203, 28),
  { name: "occurrences", start: 231, length: 10, kind: "alphanumeric" },
];

export type PayeeAddress = {
  readonly document: string;
  readonly isCompany: boolean;
  readonly street: string;
  readonly number: string;
  readonly complement?: string;
  readonly district: string;
  readonly city: string;
  readonly postcode: string;
  readonly state: string;
};

/**
 * Builds a segment B for the payment in the segment A before it.
 *
 * <p>The record number ties it to that payment, and it is the caller's job to pass the same one.
 * A file whose segments are reordered attaches the wrong address to the wrong payment, and no total
 * detects it — the money is right and only the identity is wrong.
 */
export function buildSegmentB(
  bankCode: string,
  batch: string,
  recordNumber: number,
  address: PayeeAddress,
  dueDate: string,
  amountMinorUnits: bigint,
): string {
  return buildRecord(SEGMENT_B, {
    bankCode,
    batch,
    recordType: "3",
    recordNumber: String(recordNumber),
    segment: "B",
    filler15: "",
    registrationType: address.isCompany ? "2" : "1",
    registrationNumber: address.document,
    addressStreet: address.street,
    addressNumber: address.number,
    addressComplement: address.complement ?? "",
    addressDistrict: address.district,
    addressCity: address.city,
    addressPostcode: address.postcode,
    addressState: address.state,
    dueDate: formatDate(dueDate),
    documentAmount: formatAmount(amountMinorUnits),
    discount: "0",
    surcharge: "0",
    fine: "0",
    payeeNote: "",
    filler211: "",
    paymentPurpose: "",
    filler228: "",
    occurrences: "",
  });
}

export type BoletoPayment = {
  readonly barcode: string;
  readonly beneficiaryName: string;
  readonly dueDate: string;
  readonly nominalMinorUnits: bigint;
  readonly discountMinorUnits: bigint;
  readonly surchargeMinorUnits: bigint;
  readonly paymentDate: string;
  readonly ourReference: string;
};

/**
 * Builds a segment J: a boleto payment.
 *
 * <p>The amount actually paid is derived from the nominal amount plus surcharge less discount
 * rather than supplied, because a segment J whose paid amount does not follow from its own three
 * figures is rejected — and computing it here means the three and the total cannot disagree.
 */
export function buildSegmentJ(
  bankCode: string,
  batch: string,
  recordNumber: number,
  payment: BoletoPayment,
): string {
  if (payment.barcode.length !== 44) {
    throw new CnabError(
      `a boleto barcode is 44 digits and this is ${payment.barcode.length}; segment J carries the ` +
        `code because a boleto is identified by it and not by an account`,
    );
  }

  const paid =
    payment.nominalMinorUnits + payment.surchargeMinorUnits - payment.discountMinorUnits;
  if (paid < 0n) {
    throw new CnabError("a discount larger than the nominal amount plus surcharge");
  }

  return buildRecord(SEGMENT_J, {
    bankCode,
    batch,
    recordType: "3",
    recordNumber: String(recordNumber),
    segment: "J",
    movementType: "0",
    movementInstruction: "0",
    barcode: payment.barcode,
    beneficiaryName: payment.beneficiaryName,
    dueDate: formatDate(payment.dueDate),
    nominalAmount: formatAmount(payment.nominalMinorUnits),
    discount: formatAmount(payment.discountMinorUnits),
    surcharge: formatAmount(payment.surchargeMinorUnits),
    paymentDate: formatDate(payment.paymentDate),
    paidAmount: formatAmount(paid),
    filler168: "",
    ourReference: payment.ourReference,
    filler203: "",
    occurrences: "",
  });
}

/**
 * Checks that every segment B follows a segment A.
 *
 * <p>The structural rule. A file whose segments are reordered attaches the wrong address to the
 * wrong payment, and it passes every total.
 */
export function verifySegmentOrder(records: readonly string[]): string[] {
  const problems: string[] = [];
  let previousSegment: string | null = null;

  records.forEach((record, index) => {
    if (record.charAt(7) !== "3") {
      previousSegment = null;
      return;
    }
    const segment = record.charAt(13);

    if (segment === "B" && previousSegment !== "A") {
      problems.push(
        `record ${index + 1} is a segment B and the record before it is ` +
          `${previousSegment === null ? "not a detail" : `a segment ${previousSegment}`}; ` +
          `a B belongs to the A immediately before it`,
      );
    }
    previousSegment = segment;
  });
  return problems;
}
