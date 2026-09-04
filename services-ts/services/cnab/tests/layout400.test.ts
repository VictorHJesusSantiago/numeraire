import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import { CnabError } from "../src/record.ts";
import {
  build400File,
  read400Payments,
  RECORD_LENGTH_400,
  verify400,
  type File400Options,
} from "../src/layout400.ts";
import {
  buildSegmentB,
  buildSegmentJ,
  verifySegmentOrder,
  type PayeeAddress,
} from "../src/segments.ts";

const OPTIONS: File400Options = {
  companyName: "Padaria Aurora ME",
  cnpj: "11222333000181",
  bankCode: "341",
  bankName: "Itau",
  agreementNumber: "1234567",
  generatedDate: "2026-03-10",
  payments: [
    {
      ourReference: "NF-4471",
      payeeName: "Moinho Sao Joao Ltda",
      bankCode: "237",
      branch: "1234",
      account: "567890",
      accountDigit: "1",
      amountMinorUnits: 452390n,
      paymentDate: "2026-03-12",
    },
    {
      ourReference: "NF-4472",
      payeeName: "Distribuidora Central",
      bankCode: "033",
      branch: "4321",
      account: "987654",
      accountDigit: "3",
      amountMinorUnits: 128900n,
      paymentDate: "2026-03-12",
    },
  ],
};

const ADDRESS: PayeeAddress = {
  document: "11222333000262",
  isCompany: true,
  street: "Rua das Farinhas",
  number: "1420",
  district: "Centro",
  city: "Sao Paulo",
  postcode: "01310100",
  state: "SP",
};

describe("CNAB 400", () => {
  it("every record is exactly 400 characters", () => {
    const lines = build400File(OPTIONS).split("\r\n").filter((line) => line.length > 0);

    assert.equal(lines.length, 4, "header, two details, trailer");
    for (const [index, line] of lines.entries()) {
      assert.equal(line.length, RECORD_LENGTH_400, `record ${index + 1}`);
    }
  });

  it("there are no batch records, because the 400 layout has no batches", () => {
    // A system that treats 400 as "240 with wider records" produces a file with batch records that
    // no bank will read.
    const types = build400File(OPTIONS)
      .split("\r\n")
      .filter((line) => line.length > 0)
      .map((line) => line.charAt(0));

    assert.deepEqual(types, ["0", "1", "1", "9"]);
    assert.ok(!types.includes("5"), "no batch trailer");
  });

  it("a batch record in a 400 file is caught and named", () => {
    const lines = build400File(OPTIONS).split("\r\n").filter((line) => line.length > 0);
    lines.splice(3, 0, "5" + " ".repeat(399));

    const problems = verify400(lines.join("\r\n") + "\r\n");
    assert.ok(
      problems.some((problem) => problem.includes("240 writer")),
      JSON.stringify(problems),
    );
  });

  it("the trailer totals what the details come to", () => {
    const file = build400File(OPTIONS);
    assert.deepEqual(verify400(file), []);

    const lines = file.split("\r\n").filter((line) => line.length > 0);
    const detail = lines[1] ?? "";
    lines[1] = detail.slice(0, 134) + "000000000999999" + detail.slice(149);

    const problems = verify400(lines.join("\r\n") + "\r\n");
    assert.ok(problems.some((problem) => problem.includes("details come to")), problems.toString());
  });

  it("the payments read back", () => {
    const read = read400Payments(build400File(OPTIONS));

    assert.equal(read.length, 2);
    assert.equal(read[0]?.payeeName, "MOINHO SAO JOAO LTDA");
    assert.equal(read[0]?.amountMinorUnits, 452390n);
  });

  it("a file with no payments instructs nothing", () => {
    assert.throws(() => build400File({ ...OPTIONS, payments: [] }), CnabError);
  });

  it("a record of the wrong length stops the check", () => {
    assert.equal(verify400("short\r\n").length, 1);
  });
});

describe("segments B and J", () => {
  it("a segment B is 240 characters and carries the address", () => {
    const record = buildSegmentB("341", "1", 1, ADDRESS, "2026-03-12", 452390n);

    assert.equal(record.length, 240);
    assert.equal(record.charAt(7), "3");
    assert.equal(record.charAt(13), "B");
    assert.ok(record.includes("RUA DAS FARINHAS"));
    assert.ok(record.includes("01310100"));
  });

  it("a segment J carries the barcode, because a boleto is identified by it", () => {
    const record = buildSegmentJ("341", "1", 1, {
      barcode: "34191234567890123456789012345678901234567890",
      beneficiaryName: "Fornecedor Ltda",
      dueDate: "2026-03-12",
      nominalMinorUnits: 100000n,
      discountMinorUnits: 0n,
      surchargeMinorUnits: 0n,
      paymentDate: "2026-03-12",
      ourReference: "NF-4473",
    });

    assert.equal(record.length, 240);
    assert.equal(record.charAt(13), "J");
    assert.ok(record.includes("34191234567890123456789012345678901234567890"));
  });

  it("the paid amount is derived from the three figures rather than supplied", () => {
    // A segment J whose paid amount does not follow from its own figures is rejected, and computing
    // it here means the three and the total cannot disagree.
    const record = buildSegmentJ("341", "1", 1, {
      barcode: "3".repeat(44),
      beneficiaryName: "X",
      dueDate: "2026-03-01",
      nominalMinorUnits: 100000n,
      discountMinorUnits: 5000n,
      surchargeMinorUnits: 2000n,
      paymentDate: "2026-03-12",
      ourReference: "R",
    });

    // 100000 + 2000 - 5000 = 97000, in the paid-amount field at position 153.
    assert.equal(record.slice(152, 167), "000000000097000");
  });

  it("a barcode of the wrong length is refused", () => {
    assert.throws(
      () =>
        buildSegmentJ("341", "1", 1, {
          barcode: "123",
          beneficiaryName: "X",
          dueDate: "2026-03-01",
          nominalMinorUnits: 100n,
          discountMinorUnits: 0n,
          surchargeMinorUnits: 0n,
          paymentDate: "2026-03-12",
          ourReference: "R",
        }),
      CnabError,
    );
  });

  it("a discount larger than the amount is refused", () => {
    assert.throws(
      () =>
        buildSegmentJ("341", "1", 1, {
          barcode: "3".repeat(44),
          beneficiaryName: "X",
          dueDate: "2026-03-01",
          nominalMinorUnits: 1000n,
          discountMinorUnits: 5000n,
          surchargeMinorUnits: 0n,
          paymentDate: "2026-03-12",
          ourReference: "R",
        }),
      CnabError,
    );
  });

  it("a segment B must follow a segment A", () => {
    // A file whose segments are reordered attaches the wrong address to the wrong payment, and it
    // passes every total: the money is right and only the identity is wrong.
    const segmentA = "341" + "0001" + "3" + "00001" + "A" + " ".repeat(226);
    const segmentB = buildSegmentB("341", "1", 1, ADDRESS, "2026-03-12", 452390n);

    assert.deepEqual(verifySegmentOrder([segmentA, segmentB]), []);

    const problems = verifySegmentOrder([segmentB, segmentA]);
    assert.equal(problems.length, 1);
    assert.ok(problems[0]?.includes("immediately before it"), problems[0]);
  });

  it("two segment Bs in a row are caught", () => {
    const segmentA = "341" + "0001" + "3" + "00001" + "A" + " ".repeat(226);
    const segmentB = buildSegmentB("341", "1", 1, ADDRESS, "2026-03-12", 452390n);

    const problems = verifySegmentOrder([segmentA, segmentB, segmentB]);
    assert.equal(problems.length, 1);
    assert.ok(problems[0]?.includes("segment B"), problems[0]);
  });
});
