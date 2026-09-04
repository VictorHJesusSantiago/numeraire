import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  buildRecord,
  CnabError,
  filler,
  formatAmount,
  formatDate,
  padField,
  parseRecord,
  sanitise,
  type FieldSpec,
} from "../src/record.ts";
import {
  buildRemittance,
  readPayments,
  verifyRemittance,
  type Company,
  type Payment,
} from "../src/remittance.ts";

const COMPANY: Company = {
  cnpj: "11222333000181",
  name: "Padaria Aurora ME",
  bankCode: "341",
  branch: "0001",
  branchDigit: "",
  account: "12345678",
  accountDigit: "9",
  agreementNumber: "1234567",
};

const PAYMENTS: Payment[] = [
  {
    payeeName: "Moinho São João Ltda",
    payeeDocument: "11222333000262",
    bankCode: "237",
    branch: "1234",
    account: "567890",
    accountDigit: "1",
    amountMinorUnits: 452390n,
    paymentDate: "2026-03-12",
    ourReference: "NF-4471",
  },
  {
    payeeName: "Distribuidora Central",
    payeeDocument: "11222333000343",
    bankCode: "033",
    branch: "4321",
    account: "987654",
    accountDigit: "3",
    amountMinorUnits: 128900n,
    paymentDate: "2026-03-12",
    ourReference: "NF-4472",
  },
];

function file(): string {
  return buildRemittance({
    company: COMPANY,
    bankName: "Itau Unibanco",
    payments: PAYMENTS,
    generatedDate: "2026-03-10",
    sequenceNumber: 1,
  });
}

describe("fixed-width fields", () => {
  it("numeric pads left with zeros and alphanumeric pads right with spaces", () => {
    // An amount is a number and a name is a label. Swapping the directions turns ten reais into a
    // hundred million.
    const amount: FieldSpec = { name: "amount", start: 1, length: 12, kind: "numeric" };
    const name: FieldSpec = { name: "name", start: 1, length: 10, kind: "alphanumeric" };

    assert.equal(padField(amount, "1000"), "000000001000");
    assert.equal(padField(name, "EMPRESA"), "EMPRESA   ");
  });

  it("a value longer than its field is an error, never a truncation", () => {
    // Silently cutting produces a syntactically valid file with a wrong account number in it,
    // which the bank will happily pay.
    const account: FieldSpec = { name: "account", start: 1, length: 6, kind: "numeric" };
    assert.throws(() => padField(account, "1234567"), CnabError);
  });

  it("a numeric field refuses non-digits", () => {
    const amount: FieldSpec = { name: "amount", start: 1, length: 12, kind: "numeric" };
    assert.throws(() => padField(amount, "1234.56"), CnabError);
    assert.throws(() => padField(amount, "12A4"), CnabError);
  });

  it("an amount carries no decimal point: the position is the separator", () => {
    // A file with a full stop in an amount field is rejected by every bank, and one carrying
    // 123456 where 12345600 was expected pays a hundredth of what was intended.
    assert.equal(formatAmount(123456n), "123456");
    assert.equal(formatAmount(0n), "0");
    assert.throws(() => formatAmount(-1n), CnabError);
  });

  it("dates are DDMMAAAA, not the ISO order", () => {
    assert.equal(formatDate("2026-03-10"), "10032026");
    assert.throws(() => formatDate("10/03/2026"), CnabError);
  });

  it("accents are transliterated, because the readers predate Unicode", () => {
    // A name with an accent either arrives mangled or shifts every subsequent byte, depending on
    // the encoding the bank assumes.
    assert.equal(sanitise("Moinho São João Ltda"), "MOINHO SAO JOAO LTDA");
    assert.equal(sanitise("Açaí & Cia"), "ACAI   CIA");
  });
});

describe("record layouts", () => {
  const specs: readonly FieldSpec[] = [
    { name: "a", start: 1, length: 3, kind: "numeric" },
    { name: "b", start: 4, length: 5, kind: "alphanumeric" },
    filler(9, 2),
  ];

  it("assembles a record of exactly the stated length", () => {
    assert.equal(buildRecord(specs, { a: "1", b: "XY", filler9: "" }, 10), "001XY     ");
  });

  it("a gap in the layout is caught at build time", () => {
    // A transcription error from the manual. Catching it here is the difference between a failed
    // build and a rejected file whose fields are all one place out.
    const withGap: FieldSpec[] = [
      { name: "a", start: 1, length: 3, kind: "numeric" },
      { name: "b", start: 5, length: 5, kind: "alphanumeric" },
    ];
    assert.throws(
      () => buildRecord(withGap, { a: "1", b: "X" }, 9),
      (error: unknown) => error instanceof CnabError && /gap/.test(error.message),
    );
  });

  it("an overlap is caught too", () => {
    const withOverlap: FieldSpec[] = [
      { name: "a", start: 1, length: 3, kind: "numeric" },
      { name: "b", start: 3, length: 5, kind: "alphanumeric" },
    ];
    assert.throws(
      () => buildRecord(withOverlap, { a: "1", b: "X" }, 7),
      (error: unknown) => error instanceof CnabError && /overlap/.test(error.message),
    );
  });

  it("a record that does not come to the total length is refused", () => {
    assert.throws(() => buildRecord(specs, { a: "1", b: "XY", filler9: "" }, 240), CnabError);
  });

  it("fields round-trip through a record", () => {
    const line = buildRecord(specs, { a: "42", b: "HELLO", filler9: "" }, 10);
    const parsed = parseRecord(specs, line);
    assert.equal(parsed.a, "042");
    assert.equal(parsed.b, "HELLO");
  });
});

describe("the remittance file", () => {
  it("every line is exactly 240 characters", () => {
    const lines = file().split("\r\n").filter((line) => line.length > 0);
    assert.equal(lines.length, 6, "header, batch header, two details, batch trailer, file trailer");
    for (const [index, line] of lines.entries()) {
      assert.equal(line.length, 240, `line ${index + 1} is ${line.length} characters`);
    }
  });

  it("the records appear in the order the layout requires", () => {
    const lines = file().split("\r\n").filter((line) => line.length > 0);
    assert.deepEqual(
      lines.map((line) => line.charAt(7)),
      ["0", "1", "3", "3", "5", "9"],
    );
  });

  it("it ends with CRLF, which real banks check", () => {
    assert.ok(file().endsWith("\r\n"));
    assert.ok(file().includes("\r\n"));
  });

  it("the file verifies against its own trailers", () => {
    assert.deepEqual(verifyRemittance(file()), []);
  });

  it("the batch total is computed from the details, not taken from the caller", () => {
    // A trailer built from the caller's idea of the total is a check that agrees with the mistake.
    const total = PAYMENTS.reduce((running, payment) => running + payment.amountMinorUnits, 0n);
    assert.equal(total, 581290n);

    const trailerLine = file()
      .split("\r\n")
      .find((line) => line.charAt(7) === "5");
    assert.ok(trailerLine !== undefined);
    assert.equal(BigInt(trailerLine.slice(23, 41)), total);
  });

  it("the batch record count includes its own header and trailer", () => {
    // Counting only the details is the commonest error in a hand-built file, and the bank rejects
    // the whole batch for it.
    const trailerLine = file()
      .split("\r\n")
      .find((line) => line.charAt(7) === "5");
    assert.ok(trailerLine !== undefined);
    assert.equal(Number(trailerLine.slice(17, 23)), PAYMENTS.length + 2);
  });

  it("a tampered amount is caught by the trailer", () => {
    // The whole point of the trailers: the bank checks them before processing anything, so a file
    // that has been altered or truncated is rejected as a unit.
    const original = file();
    const lines = original.split("\r\n").filter((line) => line.length > 0);
    const detail = lines[2] ?? "";
    const tampered = detail.slice(0, 119) + "000000000999999" + detail.slice(134);
    lines[2] = tampered;

    const problems = verifyRemittance(lines.join("\r\n") + "\r\n");
    assert.equal(problems.length, 1);
    assert.match(problems[0]?.problem ?? "", /the details come to/);
  });

  it("a removed payment is caught by both the count and the total", () => {
    const lines = file().split("\r\n").filter((line) => line.length > 0);
    lines.splice(3, 1);

    const problems = verifyRemittance(lines.join("\r\n") + "\r\n");
    assert.ok(problems.length >= 2, JSON.stringify(problems));
  });

  it("a line of the wrong length is reported before anything else", () => {
    const problems = verifyRemittance("short line\r\n");
    assert.equal(problems.length, 1);
    assert.match(problems[0]?.problem ?? "", /must be exactly 240/);
  });

  it("the payments read back out with their names transliterated", () => {
    const read = readPayments(file());
    assert.equal(read.length, 2);
    assert.equal(read[0]?.payeeName, "MOINHO SAO JOAO LTDA");
    assert.equal(read[0]?.amountMinorUnits, 452390n);
    assert.equal(read[1]?.amountMinorUnits, 128900n);
  });

  it("a file with no payments has nothing to instruct", () => {
    assert.throws(
      () =>
        buildRemittance({
          company: COMPANY,
          bankName: "Itau Unibanco",
          payments: [],
          generatedDate: "2026-03-10",
          sequenceNumber: 1,
        }),
      CnabError,
    );
  });

  it("a payee name too long for its field fails rather than being cut", () => {
    assert.throws(
      () =>
        buildRemittance({
          company: COMPANY,
          bankName: "Itau Unibanco",
          payments: [{ ...(PAYMENTS[0] as Payment), payeeName: "X".repeat(40) }],
          generatedDate: "2026-03-10",
          sequenceNumber: 1,
        }),
      CnabError,
    );
  });
});
