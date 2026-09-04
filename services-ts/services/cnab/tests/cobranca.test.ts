import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  allMotives,
  allMovements,
  isFinancial,
  isRetriable,
  isSuccess,
  lookupMotive,
  lookupMovement,
  parseMotives,
  readLine,
  settlementDifference,
  summariseRejections,
} from "../src/cobranca.ts";

describe("cobranca return movements", () => {
  it("a registration is a success and is not money", () => {
    // The most expensive way to read this file wrong: marking an invoice settled that nobody has
    // paid. So the two questions are asked separately.
    const registered = lookupMovement("02");
    assert.equal(registered.kind, "registration");
    assert.equal(isSuccess(registered), true);
    assert.equal(isFinancial(registered), false);

    const paid = lookupMovement("06");
    assert.equal(isSuccess(paid), true);
    assert.equal(isFinancial(paid), true);
  });

  it("does not share a table with the payment return, despite the codes overlapping", () => {
    // `02` in a payment return is a cancellation by the payer; here it is the bank confirming a
    // registration. Same two characters, opposite implications.
    assert.equal(lookupMovement("02").description, "Entrada confirmada");
    assert.equal(lookupMovement("03").kind, "rejection");
  });

  it("every settlement is financial and nothing else is", () => {
    for (const movement of allMovements()) {
      assert.equal(
        movement.financial,
        movement.kind === "settlement",
        `${movement.code} ${movement.description}`,
      );
    }
  });

  it("payment after a write-off is still a payment", () => {
    // Code 17. A boleto written off and then paid anyway credits the account, and a system that
    // stopped tracking it at the write-off loses the money.
    const late = lookupMovement("17");
    assert.equal(late.kind, "settlement");
    assert.equal(isFinancial(late), true);
  });

  it("an unrecognised movement is never financial", () => {
    // Banks extend the list. Guessing a code as payment marks an invoice paid on no evidence.
    const unknown = lookupMovement("99");
    assert.equal(unknown.kind, "unknown");
    assert.equal(isFinancial(unknown), false);
    assert.equal(isSuccess(unknown), false);
    assert.match(unknown.description, /não reconhecido/);
  });
});

describe("rejection motives", () => {
  it("keeps motives only when the movement is a refusal", () => {
    // A settlement line's motive field carries padding or the bank's housekeeping, and surfacing
    // that as a rejection against a boleto somebody paid destroys the report's credibility.
    const rejected = readLine("03", "0916      ");
    assert.equal(rejected.motives.length, 2);
    assert.deepEqual(rejected.motives.map((motive) => motive.code), ["09", "16"]);

    const settled = readLine("06", "0916      ");
    assert.equal(settled.motives.length, 0);
  });

  it("packs several two-character codes with no separator", () => {
    const motives = parseMotives("064510    ");
    assert.deepEqual(motives.map((motive) => motive.code), ["06", "45", "10"]);

    // Padding is not three phantom rejections.
    assert.equal(parseMotives("          ").length, 0);
    // And the filler zeros are not a motive either.
    assert.equal(parseMotives("0000000000").length, 0);
  });

  it("says who has to change something", () => {
    // Four hundred rejections on the beneficiary's own export is an afternoon's work. Four hundred
    // on the payers is four hundred phone calls.
    assert.equal(lookupMotive("08").fault, "beneficiary");
    assert.equal(lookupMotive("46").fault, "payer");
    assert.equal(lookupMotive("72").fault, "payer");
  });

  it("a duplicate nosso número is permanent and a limit is not", () => {
    assert.equal(lookupMotive("09").retriable, false);
    assert.equal(lookupMotive("65").retriable, true);
    assert.equal(lookupMotive("72").retriable, true);
  });

  it("an unrecognised motive is not retriable", () => {
    const unknown = lookupMotive("ZZ");
    assert.equal(unknown.fault, "unknown");
    assert.equal(unknown.retriable, false);
  });
});

describe("what to do with a rejected line", () => {
  it("one permanent cause makes the whole resubmission pointless", () => {
    // 65 alone is worth retrying; 65 together with 09, a duplicate, never is.
    assert.equal(isRetriable(readLine("03", "65        ")), true);
    assert.equal(isRetriable(readLine("03", "6509      ")), false);
  });

  it("a rejection with no stated cause is not retried blind", () => {
    // Nobody diagnosed it, so retrying is exactly the loop this table exists to break.
    assert.equal(isRetriable(readLine("03", "          ")), false);
  });

  it("a line that is not a rejection is not retriable either", () => {
    assert.equal(isRetriable(readLine("06", "          ")), false);
    assert.equal(isRetriable(readLine("02", "          ")), false);
  });

  it("groups rejections by cause, commonest first", () => {
    const lines = [
      readLine("03", "46        "),
      readLine("03", "46        "),
      readLine("03", "0946      "),
      readLine("03", "08        "),
      readLine("06", "          "),
    ];

    const summary = summariseRejections(lines);
    assert.equal(summary[0].motive.code, "46");
    assert.equal(summary[0].count, 3);
    // The settled line contributes nothing.
    assert.equal(summary.reduce((total, row) => total + row.count, 0), 5);
    // Ties break on the code so the report is stable between runs.
    assert.deepEqual(summary.slice(1).map((row) => row.motive.code), ["08", "09"]);
  });
});

describe("the credited amount", () => {
  it("is not the boleto's amount, and the difference is the point", () => {
    // Paid late: interest and a fine were added.
    assert.equal(settlementDifference(10_000n, 10_450n), 450n);
    // Paid with a discount: less arrived.
    assert.equal(settlementDifference(10_000n, 9_500n), -500n);
    // Paid exactly.
    assert.equal(settlementDifference(10_000n, 10_000n), 0n);
  });
});

describe("the tables themselves", () => {
  it("no two movements and no two motives collide", () => {
    const movements = new Set<string>();
    for (const movement of allMovements()) {
      assert.equal(movement.code.length, 2, movement.code);
      assert.equal(movements.has(movement.code), false, `duplicate ${movement.code}`);
      movements.add(movement.code);
      assert.equal(lookupMovement(movement.code).description, movement.description);
    }

    const motives = new Set<string>();
    for (const motive of allMotives()) {
      assert.equal(motive.code.length, 2, motive.code);
      assert.equal(motives.has(motive.code), false, `duplicate ${motive.code}`);
      motives.add(motive.code);
      assert.equal(lookupMotive(motive.code).description, motive.description);
    }
  });

  it("looks up case-insensitively and ignores surrounding space", () => {
    // Fixed-width fields arrive padded, and banks are inconsistent about case in the letter codes.
    assert.equal(lookupMotive(" aa ").description, "Serviço não contratado");
    assert.equal(lookupMovement(" 06 ").kind, "settlement");
  });
});
