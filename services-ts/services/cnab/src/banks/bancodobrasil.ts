/**
 * Banco do Brasil, bank 001.
 *
 * The distinguishing fact: **the nosso número's shape depends on the convênio, and for the longest
 * convênios it has no check digit at all.**
 *
 * The convênio is the agreement number the company holds with the bank, and its length decides the
 * layout:
 *
 * | convênio | nosso número | check digit |
 * | --- | --- | --- |
 * | 4 digits | convênio + 7 free digits = 11 | yes, mod-11 |
 * | 6 digits | convênio + 5 free digits = 11 | yes, mod-11 |
 * | 7 digits | convênio + 10 free digits = 17 | **none** |
 * | 8 digits | convênio + 9 free digits = 17 | **none** |
 *
 * A seventeen-digit nosso número has no room left for a check digit, so there is not one. This is
 * the case that breaks any design treating "does this bank use a check digit" as a property of the
 * bank: at Banco do Brasil it is a property of the *contract*, and two companies at the same bank
 * get different answers.
 *
 * Asking for a check digit on a seventeen-digit convênio is refused rather than answered with a
 * plausible number. A boleto carrying an invented digit in a position the bank does not read is
 * harmless; one carrying it in a position the bank *does* read belongs to a different debt, and the
 * only way to tell the two apart is to not invent it.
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

const CODE = "001";

const CARTEIRAS: readonly Carteira[] = [
  { code: "11", description: "Simples com registro", registered: true },
  { code: "12", description: "Simples sem registro", registered: false },
  { code: "15", description: "Simples com registro (cobrança direta)", registered: true },
  { code: "16", description: "Simples sem registro (carteira 16)", registered: false },
  { code: "17", description: "Simples com registro (carteira 17)", registered: true },
  { code: "18", description: "Simples com registro (carteira 18)", registered: true },
  { code: "31", description: "Caucionada", registered: true },
  { code: "51", description: "Descontada", registered: true },
];

const BY_CODE = new Map(CARTEIRAS.map((carteira) => [carteira.code, carteira]));

/** The convênio lengths whose nosso número leaves no room for a check digit. */
const LENGTHS_WITHOUT_CHECK_DIGIT = new Set([7, 8]);

/** How long the nosso número is, given the convênio. */
export function nossoNumeroLengthFor(convenio: string): number {
  const length = convenio.trim().length;
  switch (length) {
    case 4:
    case 6:
      return 11;
    case 7:
    case 8:
      return 17;
    default:
      throw new LayoutError(
        CODE,
        `a Banco do Brasil convênio has 4, 6, 7 or 8 digits and '${convenio}' has ${length}`,
      );
  }
}

/**
 * Whether this contract's nosso número carries a check digit.
 *
 * A property of the convênio, not of the bank. Two companies at Banco do Brasil get different
 * answers, which is why it takes an argument.
 */
export function carriesCheckDigit(convenio: string): boolean {
  return !LENGTHS_WITHOUT_CHECK_DIGIT.has(convenio.trim().length);
}

export const BANCO_DO_BRASIL: BankLayout = {
  code: CODE,
  name: "Banco do Brasil",
  // The common case. `nossoNumeroLengthFor` is the honest answer for a given contract.
  nossoNumeroLength: 11,
  hasNossoNumeroCheckDigit: true,

  checkDigit(context: AccountContext, nossoNumero: string): string {
    const convenio = context.convenio?.trim();
    if (convenio === undefined || convenio === "") {
      throw new LayoutError(
        CODE,
        "Banco do Brasil's nosso número format is decided by the convênio, and none was given",
      );
    }
    const carteira = padNumeric(context.carteira, 2, CODE, "carteira");
    if (!BY_CODE.has(carteira)) {
      throw new LayoutError(CODE, `Banco do Brasil does not offer carteira ${carteira}`);
    }

    const length = nossoNumeroLengthFor(convenio);
    if (!carriesCheckDigit(convenio)) {
      // Refused rather than invented. A digit in a position the bank reads names another debt.
      throw new LayoutError(
        CODE,
        `a ${convenio.length}-digit convênio gives a ${length}-digit nosso número, which has no ` +
          `check digit; inventing one would name a different title`,
      );
    }

    const number = padNumeric(nossoNumero, length, CODE, "nosso número");
    if (!number.startsWith(convenio)) {
      // The convênio is the leading part of the nosso número, not a separate field.
      throw new LayoutError(
        CODE,
        `the nosso número begins with the convênio; '${number}' does not begin with '${convenio}'`,
      );
    }

    const remainder = mod11Remainder(number, 2, 9);
    const digit = 11 - remainder;
    return digit >= 10 ? "0" : String(digit);
  },

  carteiras(): readonly Carteira[] {
    return CARTEIRAS;
  },

  carteira(code: string): Carteira | undefined {
    return BY_CODE.get(code.padStart(2, "0"));
  },
};

register(BANCO_DO_BRASIL);
