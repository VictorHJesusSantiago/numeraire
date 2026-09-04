import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  BANCO_DO_BRASIL,
  BRADESCO,
  CAIXA,
  carriesCheckDigit,
  isDirectCarteira,
  isValidCedente,
  ITAU,
  layoutFor,
  LayoutError,
  LETTER_CHECK_DIGIT,
  mod10,
  mod11Remainder,
  modalityOf,
  nossoNumeroLengthFor,
  registeredBanks,
  SANTANDER,
  type BankLayout,
} from "../src/banks/index.ts";

function caught(run: () => unknown): LayoutError {
  try {
    run();
  } catch (error) {
    assert.ok(error instanceof LayoutError, `expected a LayoutError, got ${error}`);
    return error;
  }
  throw new assert.AssertionError({ message: "expected a LayoutError and nothing was thrown" });
}

describe("the shared arithmetic", () => {
  it("mod-10 sums the digits of a product above nine", () => {
    // 7 × 2 = 14 contributes 5, not 14. Getting this wrong is right about half the time, which is
    // the worst kind of wrong.
    assert.equal(mod10("7"), 5);

    // Worked by hand, right to left, weights 2,1,2,1: 1×2=2, 2×1=2, 3×2=6, 4×1=4 → 14 → 10-4 = 6.
    assert.equal(mod10("4321"), 6);
    // A sum landing on a multiple of ten gives zero, not ten.
    assert.equal(mod10("0"), 0);
  });

  it("mod-11 returns the raw remainder, because the banks disagree about what to do with it", () => {
    // Resolving it inside the helper would make Bradesco's letter case unreachable.
    for (let value = 0; value < 200; value++) {
      const remainder = mod11Remainder(String(value).padStart(6, "0"), 2, 9);
      assert.ok(remainder >= 0 && remainder <= 10, `${value} gave ${remainder}`);
    }
  });
});

describe("Itaú, 341", () => {
  const context = { agency: "1234", account: "56789", carteira: "109" };

  it("the same nosso número in two accounts has two different digits", () => {
    // The distinguishing fact. A cache keyed on the nosso número alone is wrong the moment a
    // second account exists.
    const first = ITAU.checkDigit(context, "00000001");
    const second = ITAU.checkDigit({ ...context, account: "99999" }, "00000001");

    assert.notEqual(first, second);
    assert.match(first, /^\d$/);
  });

  it("and the agency counts too", () => {
    // Not every change of agency changes the digit -- a mod-10 checksum has ten outcomes and
    // collides freely, so 1234 and 9999 happen to agree. The claim is that the agency is part of
    // the input, which is shown by some agency disagreeing rather than by any particular one.
    const digits = new Set(
      ["1234", "0001", "4321", "7777"].map((agency) =>
        ITAU.checkDigit({ ...context, agency }, "00000001"),
      ),
    );
    assert.ok(digits.size > 1, `every agency gave the same digit: ${[...digits]}`);
  });

  it("the unregistered carteiras ignore the account entirely", () => {
    // 126, 131, 146, 150 and 168 are not registered with the bank, so the account is not part of
    // the title's identity. This is the exception that makes Itaú a module and not a table row.
    const direct = { agency: "1234", account: "56789", carteira: "126" };
    const elsewhere = { agency: "9999", account: "11111", carteira: "126" };

    assert.equal(ITAU.checkDigit(direct, "00000001"), ITAU.checkDigit(elsewhere, "00000001"));
    assert.equal(isDirectCarteira("126"), true);
    assert.equal(isDirectCarteira("109"), false);
  });

  it("every direct carteira is an unregistered one", () => {
    for (const carteira of ITAU.carteiras()) {
      if (isDirectCarteira(carteira.code)) {
        assert.equal(carteira.registered, false, carteira.code);
      }
    }
  });

  it("refuses a carteira Itaú does not offer", () => {
    // The digit would be arithmetically fine and commercially meaningless.
    const error = caught(() => ITAU.checkDigit({ ...context, carteira: "999" }, "00000001"));
    assert.match(error.message, /does not offer carteira 999/);
  });

  it("refuses a nosso número too long for the field rather than truncating it", () => {
    const error = caught(() => ITAU.checkDigit(context, "123456789"));
    assert.match(error.message, /would name a different title/);
  });
});

describe("Bradesco, 237", () => {
  const context = { agency: "1234", account: "56789", carteira: "09" };

  it("the check digit is sometimes the letter P", () => {
    // The reason a check digit is a string in this codebase. A field typed as a number crashes on
    // roughly one boleto in eleven, or coerces the letter into a wrong digit.
    let found: string | undefined;
    for (let value = 0; value < 200 && found === undefined; value++) {
      const digit = BRADESCO.checkDigit(context, String(value));
      if (digit === LETTER_CHECK_DIGIT) {
        found = String(value);
      }
    }
    assert.notEqual(found, undefined, "no remainder of 1 in the first 200 nossos números");
  });

  it("every digit it produces is a single digit or P", () => {
    for (let value = 0; value < 300; value++) {
      const digit = BRADESCO.checkDigit(context, String(value));
      assert.match(digit, /^[0-9P]$/, `${value} gave '${digit}'`);
    }
  });

  it("the account plays no part, which is the opposite of Itaú's rule", () => {
    // Unreachable by parameterising one shared algorithm: at Itaú the account changes the digit,
    // here it cannot.
    assert.equal(
      BRADESCO.checkDigit(context, "00000000001"),
      BRADESCO.checkDigit({ agency: "9999", account: "11111", carteira: "09" }, "00000000001"),
    );
  });

  it("the carteira does change it", () => {
    assert.notEqual(
      BRADESCO.checkDigit(context, "00000000001"),
      BRADESCO.checkDigit({ ...context, carteira: "02" }, "00000000001"),
    );
  });
});

describe("Banco do Brasil, 001", () => {
  const base = { agency: "1234", account: "56789", carteira: "17" };

  it("the nosso número's shape is decided by the convênio, not by the bank", () => {
    assert.equal(nossoNumeroLengthFor("123456"), 11);
    assert.equal(nossoNumeroLengthFor("1234567"), 17);
    assert.equal(nossoNumeroLengthFor("1234"), 11);
  });

  it("a seventeen-digit nosso número has no check digit, and one is refused rather than invented", () => {
    // The case that breaks "does this bank use a check digit" as a property of the bank. Two
    // companies at the same bank get different answers.
    assert.equal(carriesCheckDigit("123456"), true);
    assert.equal(carriesCheckDigit("1234567"), false);

    const error = caught(() =>
      BANCO_DO_BRASIL.checkDigit({ ...base, convenio: "1234567" }, "12345670000000001"),
    );
    assert.match(error.message, /no check digit/);
    assert.match(error.message, /name a different title/);
  });

  it("computes one for the shorter convênios", () => {
    const digit = BANCO_DO_BRASIL.checkDigit({ ...base, convenio: "123456" }, "12345600001");
    assert.match(digit, /^\d$/);
  });

  it("the convênio is the leading part of the nosso número, not a separate field", () => {
    const error = caught(() =>
      BANCO_DO_BRASIL.checkDigit({ ...base, convenio: "123456" }, "99999900001"),
    );
    assert.match(error.message, /begins with the convênio/);
  });

  it("refuses a convênio of an impossible length", () => {
    assert.match(caught(() => nossoNumeroLengthFor("12345")).message, /4, 6, 7 or 8 digits/);
  });

  it("says so when no convênio was supplied at all", () => {
    const error = caught(() => BANCO_DO_BRASIL.checkDigit(base, "12345600001"));
    assert.match(error.message, /decided by the convênio/);
  });
});

describe("Caixa, 104", () => {
  it("the nosso número declares its own modality in its first two digits", () => {
    assert.equal(modalityOf("14000000000000001")?.registered, true);
    assert.equal(modalityOf("24000000000000001")?.registered, false);
    assert.equal(modalityOf("99000000000000001"), undefined);
  });

  it("catches a nosso número that contradicts its own carteira", () => {
    // A whole class of error a bank with an opaque nosso número cannot detect at all. Caixa
    // rejects it; this catches it before the file is sent.
    const error = caught(() =>
      CAIXA.checkDigit({ agency: "1234", account: "56789", carteira: "RG" }, "24000000000000001"),
    );
    assert.match(error.message, /registrada/);
    assert.match(error.message, /sem registro/);
  });

  it("accepts the consistent pairing", () => {
    const registered = CAIXA.checkDigit(
      { agency: "1234", account: "56789", carteira: "RG" },
      "14000000000000001",
    );
    assert.match(registered, /^\d$/);

    const unregistered = CAIXA.checkDigit(
      { agency: "1234", account: "56789", carteira: "SR" },
      "24000000000000001",
    );
    assert.match(unregistered, /^\d$/);
  });

  it("refuses a prefix Caixa does not use", () => {
    const error = caught(() =>
      CAIXA.checkDigit({ agency: "1234", account: "56789", carteira: "RG" }, "99000000000000001"),
    );
    assert.match(error.message, /begins with 14 or 24/);
  });
});

describe("Santander, 033", () => {
  const context = { agency: "1234", account: "56789", carteira: "101" };

  it("the account does not enter into it, so a reused nosso número is a duplicate boleto", () => {
    assert.equal(
      SANTANDER.checkDigit(context, "000000000001"),
      SANTANDER.checkDigit({ ...context, account: "11111" }, "000000000001"),
    );
  });

  it("has no letter case: a remainder of nought or one both give nought", () => {
    for (let value = 0; value < 300; value++) {
      assert.match(SANTANDER.checkDigit(context, String(value)), /^\d$/);
    }
  });

  it("the código do cedente is seven digits and is what a title belongs to", () => {
    assert.equal(isValidCedente("1234567"), true);
    assert.equal(isValidCedente("123456"), false);
    assert.equal(isValidCedente("12345678"), false);
    assert.equal(isValidCedente("123456a"), false);
  });
});

describe("the registry", () => {
  it("holds all five banks", () => {
    assert.deepEqual(registeredBanks(), ["001", "033", "104", "237", "341"]);
  });

  it("finds each by its code", () => {
    const expected: [string, BankLayout][] = [
      ["001", BANCO_DO_BRASIL],
      ["033", SANTANDER],
      ["104", CAIXA],
      ["237", BRADESCO],
      ["341", ITAU],
    ];
    for (const [code, layout] of expected) {
      assert.equal(layoutFor(code), layout);
      assert.equal(layoutFor(code).code, code);
    }
  });

  it("refuses an unregistered bank rather than falling back to a generic layout", () => {
    // A generic layout produces a file the bank rejects, silently at build time and loudly three
    // days later.
    const error = caught(() => layoutFor("999"));
    assert.match(error.message, /refuses rather than guessing/);
  });

  it("the five disagree about the same nosso número, which is the point", () => {
    // If a shared parameterised algorithm could express all five, this package would not need to
    // exist. Two of them cannot even agree on the type of the answer.
    const digits = new Set<string>();
    digits.add(ITAU.checkDigit({ agency: "1234", account: "56789", carteira: "109" }, "00000001"));
    digits.add(BRADESCO.checkDigit({ agency: "1234", account: "56789", carteira: "09" }, "00000001"));
    digits.add(SANTANDER.checkDigit({ agency: "1234", account: "56789", carteira: "101" }, "00000001"));

    assert.ok(digits.size > 1, `all three agreed: ${[...digits]}`);
  });

  it("each bank knows its own carteiras and no others", () => {
    assert.notEqual(ITAU.carteira("109"), undefined);
    assert.equal(ITAU.carteira("02"), undefined, "that is a Bradesco carteira");

    assert.notEqual(BRADESCO.carteira("02"), undefined);
    assert.equal(BRADESCO.carteira("109"), undefined, "that is an Itaú carteira");

    assert.notEqual(CAIXA.carteira("RG"), undefined);
    assert.equal(CAIXA.carteira("101"), undefined, "that is a Santander carteira");
  });

  it("every carteira in every bank is well formed", () => {
    for (const layout of [BANCO_DO_BRASIL, SANTANDER, CAIXA, BRADESCO, ITAU]) {
      const seen = new Set<string>();
      for (const carteira of layout.carteiras()) {
        assert.equal(seen.has(carteira.code), false, `${layout.code} duplicate ${carteira.code}`);
        seen.add(carteira.code);
        assert.notEqual(carteira.description.trim(), "", `${layout.code} ${carteira.code}`);
        assert.equal(layout.carteira(carteira.code)?.code, carteira.code);
      }
      assert.ok(seen.size > 0, layout.code);
    }
  });
});
