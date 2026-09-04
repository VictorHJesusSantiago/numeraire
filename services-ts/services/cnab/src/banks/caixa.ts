/**
 * Caixa Econômica Federal, bank 104.
 *
 * The distinguishing fact: **the first two digits of the nosso número are not free.** Caixa's
 * seventeen-digit nosso número begins with a two-digit prefix that encodes the modality — whether
 * the boleto is registered and who prints it — and the remaining fifteen digits are the sequence
 * the company controls.
 *
 * That makes the nosso número self-describing, and it makes a whole class of error detectable
 * before the file is sent: a boleto issued under a registered carteira whose nosso número carries
 * the unregistered prefix is inconsistent with itself, and Caixa rejects it. A bank whose nosso
 * número is opaque cannot catch that at all, which is why the check lives here rather than in a
 * shared validator.
 *
 * The check digit is mod-11 over all seventeen digits, weights 2 to 9 cycling from the right, with
 * both out-of-range results folded to zero.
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

const CODE = "104";

/** The two-digit prefixes that begin a Caixa nosso número. */
export const MODALITIES: readonly { prefix: string; description: string; registered: boolean }[] = [
  { prefix: "14", description: "Registrada, emissão pelo beneficiário", registered: true },
  { prefix: "24", description: "Sem registro, emissão pelo beneficiário", registered: false },
];

const MODALITY_BY_PREFIX = new Map(MODALITIES.map((modality) => [modality.prefix, modality]));

const CARTEIRAS: readonly Carteira[] = [
  { code: "RG", description: "Registrada", registered: true },
  { code: "SR", description: "Sem registro", registered: false },
];

const BY_CODE = new Map(CARTEIRAS.map((carteira) => [carteira.code, carteira]));

/** The modality a nosso número declares, or undefined when the prefix is not one Caixa uses. */
export function modalityOf(nossoNumero: string) {
  return MODALITY_BY_PREFIX.get(nossoNumero.trim().padStart(17, "0").slice(0, 2));
}

export const CAIXA: BankLayout = {
  code: CODE,
  name: "Caixa Econômica Federal",
  nossoNumeroLength: 17,
  hasNossoNumeroCheckDigit: true,

  checkDigit(context: AccountContext, nossoNumero: string): string {
    const carteira = context.carteira.trim().toUpperCase();
    const known = BY_CODE.get(carteira);
    if (known === undefined) {
      throw new LayoutError(CODE, `Caixa does not offer carteira ${context.carteira}`);
    }

    const number = padNumeric(nossoNumero, 17, CODE, "nosso número");
    const modality = MODALITY_BY_PREFIX.get(number.slice(0, 2));
    if (modality === undefined) {
      throw new LayoutError(
        CODE,
        `a Caixa nosso número begins with 14 or 24 and '${number.slice(0, 2)}' is neither`,
      );
    }
    if (modality.registered !== known.registered) {
      // The nosso número contradicts the carteira it was issued under, and Caixa rejects it.
      throw new LayoutError(
        CODE,
        `carteira ${carteira} is ${known.registered ? "registrada" : "sem registro"} and the ` +
          `nosso número's prefix ${modality.prefix} says ${modality.description.toLowerCase()}`,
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
    return BY_CODE.get(code.trim().toUpperCase());
  },
};

register(CAIXA);
