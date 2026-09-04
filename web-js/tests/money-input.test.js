import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  backspace,
  clear,
  createState,
  isEmpty,
  isWithin,
  paste,
  render,
  setMinorUnits,
  toWireValue,
  typeCharacter,
} from "../src/money-input.js";

/** Types a whole string, one character at a time, the way a person does. */
function type(state, text) {
  let next = state;
  for (const character of text) {
    next = typeCharacter(next, character);
  }
  return next;
}

describe("the money field fills from the right", () => {
  it("shows centavos first, as every Brazilian banking app does", () => {
    // The behaviour people expect: 1, then 2, then 3 gives 0,01 then 0,12 then 1,23. The decimal
    // separator is never typed, because there is nowhere for the cursor to go.
    let state = createState();
    assert.equal(render(state), "R$ 0,00");

    state = typeCharacter(state, "1");
    assert.equal(render(state), "R$ 0,01");

    state = typeCharacter(state, "2");
    assert.equal(render(state), "R$ 0,12");

    state = typeCharacter(state, "3");
    assert.equal(render(state), "R$ 1,23");

    state = typeCharacter(state, "4");
    assert.equal(render(state), "R$ 12,34");
  });

  it("groups thousands with full stops and separates decimals with a comma", () => {
    // The Brazilian convention, and the opposite of the English one. Built by hand rather than
    // through Intl, so the field looks the same on every machine.
    assert.equal(render(type(createState(), "123456")), "R$ 1.234,56");
    assert.equal(render(type(createState(), "100000000")), "R$ 1.000.000,00");
    assert.equal(render(type(createState(), "1234567890")), "R$ 12.345.678,90");
  });

  it("ignores a typed comma or full stop instead of erroring", () => {
    // A person types the separator out of habit. Nothing should happen; the separator appears on
    // its own.
    let state = type(createState(), "12");
    state = typeCharacter(state, ",");
    state = typeCharacter(state, ".");
    state = typeCharacter(state, "a");
    assert.equal(render(state), "R$ 0,12");

    state = typeCharacter(state, "3");
    assert.equal(render(state), "R$ 1,23");
  });

  it("backspace drops the rightmost digit, which is why the state is an integer", () => {
    // With a string as state, backspace over the comma either does nothing, deletes the comma, or
    // moves the cursor somewhere surprising -- and all three ship regularly.
    let state = type(createState(), "123456");
    assert.equal(render(state), "R$ 1.234,56");

    state = backspace(state);
    assert.equal(render(state), "R$ 123,45");

    state = backspace(state);
    assert.equal(render(state), "R$ 12,34");
  });

  it("backspace on an empty field is not an error", () => {
    const state = backspace(backspace(createState()));
    assert.equal(render(state), "R$ 0,00");
    assert.ok(isEmpty(state));
  });

  it("typing then deleting everything returns exactly to empty", () => {
    let state = type(createState(), "987654321");
    for (let i = 0; i < 9; i++) {
      state = backspace(state);
    }
    assert.equal(render(state), "R$ 0,00");
    assert.equal(toWireValue(state), "0");
  });
});

describe("pasting", () => {
  it("every form of the same amount pastes to the same value", () => {
    // R$ 1.234,56 and 1234.56 and 1234,56 all have the digits 123456 in order, and that is the
    // amount in centavos. The same answer for each, which is why this is not a special case.
    const forms = ["R$ 1.234,56", "1.234,56", "1234,56", "1234.56", "123456"];
    for (const form of forms) {
      assert.equal(render(paste(createState(), form)), "R$ 1.234,56", `pasting ${form}`);
    }
  });

  it("pasting replaces rather than appends", () => {
    const state = paste(type(createState(), "999"), "50,00");
    assert.equal(render(state), "R$ 50,00");
  });

  it("pasting rubbish leaves the field empty rather than half-filled", () => {
    assert.equal(render(paste(createState(), "abc")), "R$ 0,00");
    assert.equal(render(paste(createState(), "")), "R$ 0,00");
  });
});

describe("limits and currencies", () => {
  it("refuses to grow past fifteen digits", () => {
    // An unbounded field lets someone paste four hundred digits and hand a bigint of that size to
    // whatever is downstream.
    let state = createState();
    for (let i = 0; i < 40; i++) {
      state = typeCharacter(state, "9");
    }
    assert.equal(state.minorUnits.toString().length, 15);
    assert.equal(render(state), "R$ 9.999.999.999.999,99");
  });

  it("a currency with no decimals has no comma at all", () => {
    // The yen. A field hardcoded to two decimals shows 100 yen as 1,00.
    const state = type(createState(0, "JPY "), "100");
    assert.equal(render(state), "JPY 100");
  });

  it("a currency with three decimals fills three places first", () => {
    const state = type(createState(3, "KWD "), "1234");
    assert.equal(render(state), "KWD 1,234");
  });

  it("rejects an impossible number of decimals", () => {
    assert.throws(() => createState(5), RangeError);
    assert.throws(() => createState(-1), RangeError);
  });

  it("checks an amount against a limit without leaving bigint", () => {
    const state = type(createState(), "150000");
    assert.ok(isWithin(state, 200000n));
    assert.ok(isWithin(state, 150000n), "the limit itself is allowed");
    assert.equal(isWithin(state, 149999n), false);
  });
});

describe("populating from the server", () => {
  it("sets from minor units and sends them back unchanged", () => {
    const state = setMinorUnits(createState(), "123456789012345");
    assert.equal(render(state), "R$ 1.234.567.890.123,45");
    assert.equal(toWireValue(state), "123456789012345");
  });

  it("the wire value is a string, never a JSON number", () => {
    // 123456789012345678 as a JSON number does not survive the round trip, and the failure depends
    // on the size of the amount -- so it passes every test written with small ones.
    const state = setMinorUnits(createState(), 999999999999999n);
    assert.equal(typeof toWireValue(state), "string");
    assert.equal(toWireValue(state), "999999999999999");
  });

  it("refuses a negative amount", () => {
    assert.throws(() => setMinorUnits(createState(), -1), RangeError);
  });

  it("clear empties the field", () => {
    assert.ok(isEmpty(clear(type(createState(), "12345"))));
  });
});
