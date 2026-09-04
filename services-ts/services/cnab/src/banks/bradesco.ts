/**
 * Bradesco, bank 237.
 *
 * The distinguishing fact: **the check digit is not always a digit.** Bradesco runs mod-11 over the
 * carteira and the nosso número, and resolves the remainder like this:
 *
 * - remainder 0 → the digit is `0`
 * - remainder 1 → the digit is the letter **`P`**
 * - anything else → the digit is `11 − remainder`
 *
 * That `P` is the whole reason a check digit is modelled as a string in this codebase rather than a
 * number. A field typed as `number` cannot hold it; a system that types it as one either crashes on
 * roughly one boleto in eleven or, worse, coerces it to something numeric and issues a boleto whose
 * digit is wrong. One in eleven is frequent enough to be certain and rare enough to reach
 * production.
 *
 * The second difference from Itaú is that the account plays no part. Bradesco's digit is computed
 * over the carteira and nosso número alone, so the same nosso número has the same digit in every
 * account at the bank — the exact opposite of Itaú's rule, and unreachable by parameterising one
 * shared algorithm.
 */

import {
  type AccountContext,
  type BankLayout,
  type Carteira,
  LayoutError,
  mod11Remainder,
  padNumeric,
  register,
} from "./layout.ts";

const CODE = "237";

const CARTEIRAS: readonly Carteira[] = [
  { code: "02", description: "Com registro", registered: true },
  { code: "03", description: "Caucionada", registered: true },
  { code: "04", description: "Descontada", registered: true },
  { code: "06", description: "Sem registro", registered: false },
  { code: "09", description: "Com registro (padrão)", registered: true },
  { code: "19", description: "Sem registro com emissão pelo banco", registered: false },
  { code: "21", description: "Com registro, escritural", registered: true },
  { code: "22", description: "Sem registro, escritural", registered: false },
  { code: "25", description: "Sem registro, carnê", registered: false },
  { code: "26", description: "Com registro, carnê", registered: true },
];

const BY_CODE = new Map(CARTEIRAS.map((carteira) => [carteira.code, carteira]));

/** The remainder that produces a letter rather than a digit. */
export const LETTER_REMAINDER = 1;

/** What Bradesco puts in the check digit position when the remainder is 1. */
export const LETTER_CHECK_DIGIT = "P";

export const BRADESCO: BankLayout = {
  code: CODE,
  name: "Banco Bradesco",
  nossoNumeroLength: 11,
  hasNossoNumeroCheckDigit: true,

  checkDigit(context: AccountContext, nossoNumero: string): string {
    const carteira = padNumeric(context.carteira, 2, CODE, "carteira");
    if (!BY_CODE.has(carteira)) {
      throw new LayoutError(CODE, `Bradesco does not offer carteira ${carteira}`);
    }
    const number = padNumeric(nossoNumero, 11, CODE, "nosso número");

    // Weights run 2 to 7 from the right, cycling. The account is not part of it.
    const remainder = mod11Remainder(carteira + number, 2, 7);

    if (remainder === 0) {
      return "0";
    }
    if (remainder === LETTER_REMAINDER) {
      // A letter, in a field a great many systems have typed as a number.
      return LETTER_CHECK_DIGIT;
    }
    return String(11 - remainder);
  },

  carteiras(): readonly Carteira[] {
    return CARTEIRAS;
  },

  carteira(code: string): Carteira | undefined {
    return BY_CODE.get(code.padStart(2, "0"));
  },
};

register(BRADESCO);
