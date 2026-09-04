import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  escapeHtml,
  formatAmount,
  formatDate,
  openingBalance,
  renderStatement,
  withRunningBalance,
} from "../src/statement.js";
import { classifyKey, describeKey, isValidCnpj, isValidCpf } from "../src/pix-key.js";

const MOVEMENTS = [
  { date: "2026-03-01", description: "Salário", side: "C", minorUnits: 480000n },
  { date: "2026-03-03", description: "Aluguel", side: "D", minorUnits: 210000n },
  { date: "2026-03-07", description: "Supermercado", side: "D", minorUnits: 23450n },
  { date: "2026-03-10", description: "Pix — Padaria", side: "D", minorUnits: 3850n },
];

// 480000 - 210000 - 23450 - 3850 = 242700, on top of an opening 3450.
const CLOSING = 246150n;

describe("the running balance", () => {
  it("runs backwards from the closing figure, which is the one already on screen", () => {
    const lines = withRunningBalance(MOVEMENTS, CLOSING);

    assert.equal(lines.length, 4);
    assert.equal(lines[0].movement.description, "Pix — Padaria", "newest first");
    assert.equal(lines[0].balanceAfter, 246150n);
    assert.equal(lines[1].balanceAfter, 250000n);
    assert.equal(lines[2].balanceAfter, 273450n);
    assert.equal(lines[3].balanceAfter, 483450n);
  });

  it("each line's balance is the previous line's balance plus that movement", () => {
    // The property. Getting the sign backwards produces lines that are individually plausible and
    // an oldest balance wrong by twice the total movement, which nobody notices until a customer
    // adds it up.
    const lines = withRunningBalance(MOVEMENTS, CLOSING);

    for (let i = 0; i < lines.length - 1; i++) {
      const { movement, balanceAfter } = lines[i];
      const previousBalance = lines[i + 1].balanceAfter;
      const expected = movement.side === "C"
        ? previousBalance + movement.minorUnits
        : previousBalance - movement.minorUnits;
      assert.equal(balanceAfter, expected, `line ${i} does not follow from the one before it`);
    }
  });

  it("the opening balance is the closing balance with every movement undone", () => {
    assert.equal(openingBalance(MOVEMENTS, CLOSING), 3450n);

    const lines = withRunningBalance(MOVEMENTS, CLOSING);
    const oldest = lines[lines.length - 1];
    const impliedOpening = oldest.movement.side === "C"
      ? oldest.balanceAfter - oldest.movement.minorUnits
      : oldest.balanceAfter + oldest.movement.minorUnits;
    assert.equal(impliedOpening, openingBalance(MOVEMENTS, CLOSING));
  });

  it("an empty statement opens where it closes", () => {
    assert.equal(openingBalance([], CLOSING), CLOSING);
    assert.deepEqual(withRunningBalance([], CLOSING), []);
  });

  it("a negative balance renders with its sign", () => {
    assert.equal(formatAmount(-12345n), "-123,45");
    assert.equal(formatAmount(0n), "0,00");
    assert.equal(formatAmount(5n), "0,05");
    assert.equal(formatAmount(100000000n), "1.000.000,00");
  });

  it("dates render as day and month", () => {
    assert.equal(formatDate("2026-03-10"), "10/03");
    assert.equal(formatDate("2026-12-01"), "01/12");
  });
});

describe("rendering", () => {
  it("a description from another party cannot inject markup", () => {
    // A Pix payer chooses what the remittance line says, so this is attacker-controlled text
    // arriving in a page.
    const hostile = [{
      date: "2026-03-10",
      description: '<img src=x onerror="alert(1)">',
      side: "C",
      minorUnits: 100n,
    }];

    const html = renderStatement(hostile, 100n);
    assert.ok(!html.includes("<img"), html);
    assert.ok(html.includes("&lt;img"), html);
    assert.ok(!html.includes("onerror=\""), html);
  });

  it("the ampersand is escaped first, or the markup comes back", () => {
    assert.equal(escapeHtml("Smith & Sons <Ltd>"), "Smith &amp; Sons &lt;Ltd&gt;");
    assert.equal(escapeHtml("&lt;"), "&amp;lt;");
  });

  it("renders one row per movement, newest first, with the sign on the amount", () => {
    const html = renderStatement(MOVEMENTS, CLOSING);
    assert.equal((html.match(/<tr>/g) ?? []).length, 4);
    assert.ok(html.indexOf("Padaria") < html.indexOf("Salário"), "newest first");
    assert.ok(html.includes("- 38,50"));
    assert.ok(html.includes("+ 4.800,00"));
  });
});

describe("the Pix key field", () => {
  it("recognises each kind of key", () => {
    assert.equal(classifyKey("529.982.247-25"), "cpf");
    assert.equal(classifyKey("11.222.333/0001-81"), "cnpj");
    assert.equal(classifyKey("ana@example.com"), "email");
    assert.equal(classifyKey("+5511999999999"), "phone");
    assert.equal(classifyKey("123e4567-e12b-42d1-a456-426655440000"), "random");
  });

  it("eleven digits that fail the CPF check are read as a phone number", () => {
    // The one genuinely ambiguous case. Nothing in the string can do better, which is why the app
    // asks when it matters.
    assert.equal(classifyKey("11999999999"), "phone");
    assert.equal(classifyKey("52998224725"), "cpf");
  });

  it("tells the payer what will happen to a local number", () => {
    assert.match(describeKey(classifyKey("11999999999"), "11999999999"), /\+55/);
    assert.equal(describeKey(classifyKey("+5511999999999"), "+5511999999999"), "Telefone");
  });

  it("refuses what it cannot recognise instead of guessing", () => {
    for (const junk of ["", "   ", "hello", "123", "@nope", "nope@", "a@b"]) {
      assert.equal(classifyKey(junk), "unknown", `accepted ${JSON.stringify(junk)}`);
    }
  });

  it("the check digits agree with the Java core", () => {
    // The duplication is deliberate -- a payer should be told immediately, not after a round trip.
    // These are the same vectors the Java tests use.
    assert.equal(isValidCpf("52998224725"), true);
    assert.equal(isValidCpf("11144477735"), true);
    assert.equal(isValidCpf("10000000108"), true, "a check digit of zero");
    assert.equal(isValidCpf("52998224726"), false);
    assert.equal(isValidCpf("11111111111"), false, "a repdigit passes the arithmetic");

    assert.equal(isValidCnpj("11222333000181"), true);
    assert.equal(isValidCnpj("11222333000182"), false);
    assert.equal(isValidCnpj("11111111111111"), false);
  });
});
