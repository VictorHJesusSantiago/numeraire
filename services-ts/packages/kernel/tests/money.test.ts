import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  allocate,
  compare,
  CurrencyMismatchError,
  equals,
  formatBrazilian,
  fromWire,
  isZero,
  major,
  minus,
  ofMinor,
  parseMoney,
  plus,
  sum,
  toDecimalString,
  toWire,
  zero,
} from "../src/money.ts";
import { allCurrencies, currencyByCode, currencyByNumeric } from "../src/currency.ts";

describe("money", () => {
  it("holds amounts as bigint, past where a double stops being exact", () => {
    // JavaScript's safe integer range ends near 9.007e15. In centavos that is ninety trillion
    // reais -- fine for a balance, not fine for a day's settlement total. The failure there is
    // silent: the arithmetic simply stops being exact.
    const huge = ofMinor("9007199254740993", "BRL");
    assert.equal(huge.minorUnits, 9007199254740993n);

    // Two different amounts, one centavo apart, collapse onto the same double -- so a service
    // holding them as numbers cannot tell them apart, and neither can a test that writes the
    // literal, because the literal is rounded too.
    assert.equal(Number("9007199254740993"), Number("9007199254740992"));
    assert.notEqual(BigInt("9007199254740993"), BigInt("9007199254740992"));

    const bigger = plus(huge, ofMinor(1, "BRL"));
    assert.equal(bigger.minorUnits, 9007199254740994n);
  });

  it("parses a decimal string and refuses one that is not a whole minor unit", () => {
    assert.equal(parseMoney("1234.56", "BRL").minorUnits, 123456n);
    assert.equal(parseMoney("-10.01", "BRL").minorUnits, -1001n);
    assert.equal(parseMoney("1000", "JPY").minorUnits, 1000n);

    assert.throws(() => parseMoney("10.005", "BRL"), RangeError);
    assert.throws(() => parseMoney("10.5", "JPY"), RangeError);
    assert.throws(() => parseMoney("ten", "BRL"), RangeError);
  });

  it("follows each currency's own minor unit", () => {
    assert.equal(toDecimalString(major(5, "BRL")), "5.00");
    assert.equal(toDecimalString(major(5, "JPY")), "5");
    assert.equal(toDecimalString(major(5, "KWD")), "5.000");

    // The same stored number means different amounts. A hundredfold difference in a live payment.
    assert.equal(toDecimalString(ofMinor(100, "JPY")), "100");
    assert.equal(toDecimalString(ofMinor(100, "BRL")), "1.00");
  });

  it("refuses to mix currencies", () => {
    assert.throws(
      () => plus(major(10, "BRL"), major(10, "USD")),
      (error: unknown) => error instanceof CurrencyMismatchError,
    );
    assert.throws(() => compare(major(10, "BRL"), major(10, "USD")), CurrencyMismatchError);
    assert.equal(equals(major(10, "BRL"), major(10, "USD")), false);
  });

  it("allocates without losing a minor unit, over twenty thousand random cases", () => {
    // The same property the Java core is held to. Truncation passes a 3:7 example by accident
    // often enough that one case proves nothing.
    let seed = 20260310;
    const next = (limit: number): number => {
      seed = (seed * 1103515245 + 12345) % 2147483648;
      return seed % limit;
    };

    for (let trial = 0; trial < 20_000; trial++) {
      const amount = ofMinor(BigInt(next(2_000_000) - 1_000_000), "BRL");
      const count = 1 + next(8);
      const weights: number[] = [];
      for (let i = 0; i < count; i++) {
        weights.push(next(1000));
      }
      if (weights.every((weight) => weight === 0)) {
        weights[0] = 1;
      }

      const parts = allocate(amount, weights);
      assert.equal(
        sum(parts, "BRL").minorUnits,
        amount.minorUnits,
        `allocation of ${amount.minorUnits} by ${weights.join(",")}`,
      );
    }
  });

  it("allocates the canonical five-in-three-to-seven case exactly", () => {
    const parts = allocate(ofMinor(5, "BRL"), [3, 7]);
    assert.equal(parts.length, 2);
    assert.equal(parts[0]?.minorUnits, 2n);
    assert.equal(parts[1]?.minorUnits, 3n);
  });

  it("crosses a boundary as a string, because JSON has one number type and it is a double", () => {
    // 123456789012345678 sent as a JSON number does not survive; sent as a string it does. The
    // failure depends on the size of the amount, so it passes every test written with small ones.
    const amount = ofMinor("123456789012345678", "BRL");
    const wire = toWire(amount);

    assert.equal(wire.minorUnits, "123456789012345678");
    assert.equal(fromWire(JSON.parse(JSON.stringify(wire))).minorUnits, amount.minorUnits);

    const asJsonNumber = JSON.parse('{"minorUnits":123456789012345678}') as { minorUnits: number };
    assert.notEqual(BigInt(asJsonNumber.minorUnits), amount.minorUnits);
  });

  it("formats the way a Brazilian statement does", () => {
    assert.equal(formatBrazilian(parseMoney("1234.56", "BRL")), "R$ 1.234,56");
    assert.equal(formatBrazilian(parseMoney("1000000.00", "BRL")), "R$ 1.000.000,00");
    assert.equal(formatBrazilian(parseMoney("-45.90", "BRL")), "-R$ 45,90");
    assert.equal(formatBrazilian(major(100, "JPY")), "JPY 100");
  });

  it("adds up an empty list to zero of a stated currency", () => {
    assert.ok(isZero(sum([], "BRL")));
    assert.ok(equals(sum([], "BRL"), zero("BRL")));
  });

  it("subtracts and compares", () => {
    assert.equal(toDecimalString(minus(major(10, "BRL"), parseMoney("3.50", "BRL"))), "6.50");
    assert.equal(compare(major(1, "BRL"), major(2, "BRL")), -1);
    assert.equal(compare(major(2, "BRL"), major(1, "BRL")), 1);
    assert.equal(compare(major(1, "BRL"), major(1, "BRL")), 0);
  });
});

describe("currency", () => {
  it("pins the minor-unit digits rather than reading the runtime's locale data", () => {
    // Intl follows the ICU data in the Node build. A stored amount whose meaning depends on the
    // container image is not an amount.
    assert.equal(currencyByCode("BRL").minorUnitDigits, 2);
    assert.equal(currencyByCode("JPY").minorUnitDigits, 0);
    assert.equal(currencyByCode("KWD").minorUnitDigits, 3);
    assert.equal(currencyByCode("CLF").minorUnitDigits, 4);
  });

  it("resolves the numeric code the payment rails carry", () => {
    assert.equal(currencyByNumeric(986).code, "BRL");
    assert.equal(currencyByNumeric(840).code, "USD");
    assert.throws(() => currencyByNumeric(999), RangeError);
  });

  it("is case insensitive on the code and refuses an unknown one", () => {
    assert.equal(currencyByCode("brl").code, "BRL");
    assert.throws(() => currencyByCode("XYZ"), RangeError);
  });

  it("carries no duplicate codes or numeric codes", () => {
    const codes = new Set(allCurrencies().map((currency) => currency.code));
    const numerics = new Set(allCurrencies().map((currency) => currency.numericCode));
    assert.equal(codes.size, allCurrencies().length);
    assert.equal(numerics.size, allCurrencies().length);
  });
});
