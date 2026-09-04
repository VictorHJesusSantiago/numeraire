/**
 * The currency field, which every Brazilian internet banking screen has and most get wrong.
 *
 * The behaviour people expect is not "a text box that accepts numbers". It is a field that fills
 * from the right: typing 1, then 2, then 3 gives R$ 0,01 then R$ 0,12 then R$ 1,23. The decimal
 * separator is never typed, because there is nowhere for the cursor to go -- the field is a count
 * of centavos wearing a mask.
 *
 * That framing is what makes it correct. The state is an integer number of minor units; the
 * displayed string is a rendering of it; every keystroke is a transformation of the integer. The
 * usual implementation instead keeps the string as state and tries to fix it up after each edit,
 * which is where the familiar bugs come from: a cursor that jumps to the end, a comma that can be
 * deleted leaving R$ 12345, a paste that produces R$ 1,2,3.
 *
 * Written as pure functions over a state object so it can be tested without a browser. The DOM
 * wiring is in `attachMoneyInput` at the bottom and is deliberately thin.
 */

/** @typedef {{ minorUnits: bigint, digits: number, symbol: string }} MoneyFieldState */

/**
 * A new field state.
 *
 * @param {number} [digits] how many decimal places the currency has
 * @param {string} [symbol] the prefix shown, `R$ ` by default
 * @returns {MoneyFieldState}
 */
export function createState(digits = 2, symbol = "R$ ") {
  if (!Number.isInteger(digits) || digits < 0 || digits > 4) {
    throw new RangeError(`a currency has between 0 and 4 decimal places, not ${digits}`);
  }
  return { minorUnits: 0n, digits, symbol };
}

/**
 * Types one character.
 *
 * Non-digits are ignored rather than rejected: a person typing a comma or a full stop out of habit
 * should see nothing happen, not an error. The separator appears on its own.
 *
 * @param {MoneyFieldState} state
 * @param {string} character
 * @returns {MoneyFieldState}
 */
export function typeCharacter(state, character) {
  if (character.length !== 1 || character < "0" || character > "9") {
    return state;
  }
  const digit = BigInt(character.charCodeAt(0) - 48);
  const shifted = state.minorUnits * 10n + digit;

  // A cap, because an unbounded field lets someone paste four hundred digits and hand a bigint of
  // that size to whatever is downstream. Fifteen digits is comfortably past any real payment.
  if (shifted >= 10n ** 15n) {
    return state;
  }
  return { ...state, minorUnits: shifted };
}

/**
 * Backspace: drops the rightmost digit.
 *
 * The whole reason for holding an integer. With a string as state, backspace over the comma either
 * does nothing, deletes the comma, or moves the cursor somewhere surprising -- and all three are
 * shipped regularly.
 *
 * @param {MoneyFieldState} state
 * @returns {MoneyFieldState}
 */
export function backspace(state) {
  return { ...state, minorUnits: state.minorUnits / 10n };
}

/**
 * Clears the field.
 *
 * @param {MoneyFieldState} state
 * @returns {MoneyFieldState}
 */
export function clear(state) {
  return { ...state, minorUnits: 0n };
}

/**
 * Pastes text, keeping only its digits.
 *
 * Whatever arrives -- `R$ 1.234,56`, `1234.56`, `1234,56` -- the digits in order are 123456, and
 * that is the amount in centavos. It is the same answer for every one of those forms, which is why
 * this is not the special case it first looks like.
 *
 * @param {MoneyFieldState} state
 * @param {string} text
 * @returns {MoneyFieldState}
 */
export function paste(state, text) {
  let next = clear(state);
  for (const character of text) {
    next = typeCharacter(next, character);
  }
  return next;
}

/**
 * Sets the field from an amount in minor units, as when a screen is populated from the server.
 *
 * @param {MoneyFieldState} state
 * @param {bigint|number|string} minorUnits
 * @returns {MoneyFieldState}
 */
export function setMinorUnits(state, minorUnits) {
  const value = BigInt(minorUnits);
  if (value < 0n) {
    throw new RangeError("a money field holds a non-negative amount");
  }
  return { ...state, minorUnits: value };
}

/**
 * What the field shows.
 *
 * Grouped with full stops and separated with a comma, which is the Brazilian convention and the
 * opposite of the English one. Built by hand rather than through `Intl.NumberFormat`, because that
 * follows the runtime's locale data and the field must look the same on every machine.
 *
 * @param {MoneyFieldState} state
 * @returns {string}
 */
export function render(state) {
  const raw = state.minorUnits.toString().padStart(state.digits + 1, "0");
  const whole = raw.slice(0, raw.length - state.digits);
  const fraction = state.digits === 0 ? "" : raw.slice(raw.length - state.digits);

  let grouped = "";
  for (let i = 0; i < whole.length; i++) {
    if (i > 0 && (whole.length - i) % 3 === 0) {
      grouped += ".";
    }
    grouped += whole[i];
  }

  return state.symbol + grouped + (fraction === "" ? "" : "," + fraction);
}

/**
 * The value to send: minor units as a string, never as a JSON number.
 *
 * @param {MoneyFieldState} state
 * @returns {string}
 */
export function toWireValue(state) {
  return state.minorUnits.toString();
}

/**
 * Whether the field holds anything.
 *
 * @param {MoneyFieldState} state
 * @returns {boolean}
 */
export function isEmpty(state) {
  return state.minorUnits === 0n;
}

/**
 * Whether the amount is within a limit, both expressed in minor units.
 *
 * @param {MoneyFieldState} state
 * @param {bigint|number|string} limitMinorUnits
 * @returns {boolean}
 */
export function isWithin(state, limitMinorUnits) {
  return state.minorUnits <= BigInt(limitMinorUnits);
}

/**
 * Wires the field to an input element.
 *
 * The cursor is forced to the end after every change, which is right here and would be wrong
 * almost anywhere else: the field fills from the right, so there is no meaningful position for the
 * cursor other than the end. Letting the browser place it produces a caret in the middle of a
 * number the next keystroke will reshape entirely.
 *
 * @param {HTMLInputElement} input
 * @param {{ digits?: number, symbol?: string, onChange?: (state: MoneyFieldState) => void }} [options]
 * @returns {{ getState: () => MoneyFieldState, setMinorUnits: (value: bigint|number|string) => void }}
 */
export function attachMoneyInput(input, options = {}) {
  let state = createState(options.digits ?? 2, options.symbol ?? "R$ ");

  const update = (next) => {
    state = next;
    input.value = render(state);
    const end = input.value.length;
    input.setSelectionRange(end, end);
    options.onChange?.(state);
  };

  input.addEventListener("keydown", (event) => {
    if (event.key === "Backspace") {
      event.preventDefault();
      update(backspace(state));
    } else if (event.key === "Delete" || (event.key === "Escape")) {
      event.preventDefault();
      update(clear(state));
    } else if (event.key.length === 1 && !event.ctrlKey && !event.metaKey) {
      event.preventDefault();
      update(typeCharacter(state, event.key));
    }
  });

  input.addEventListener("paste", (event) => {
    event.preventDefault();
    const text = event.clipboardData?.getData("text") ?? "";
    update(paste(state, text));
  });

  // Clicking into the middle of the number would otherwise leave the caret there.
  input.addEventListener("click", () => {
    const end = input.value.length;
    input.setSelectionRange(end, end);
  });

  update(state);

  return {
    getState: () => state,
    setMinorUnits: (value) => update(setMinorUnits(state, value)),
  };
}
