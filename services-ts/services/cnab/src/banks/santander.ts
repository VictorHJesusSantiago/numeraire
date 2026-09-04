/**
 * Santander, bank 033.
 *
 * The distinguishing fact: **the boleto is identified by the PSK, not by the account.** Santander
 * issues each company a seven-digit "código do cedente" that identifies the billing agreement, and
 * the nosso número is unique within that code rather than within the account. Two accounts under
 * one cedente share a nosso número range; one account under two cedentes does not.
 *
 * The practical consequence is the opposite of Itaú's. At Itaú the same nosso número in two
 * accounts is two different titles with two different check digits. At Santander the account does
 * not enter into it at all, and a company that reuses a nosso número across its accounts has issued
 * the same boleto twice — which the bank rejects as a duplicate, days later, after the boletos have
 * been sent to customers.
 *
 * The check digit is mod-11 over the twelve-digit nosso número, weights 2 to 9 cycling from the
 * right, with a remainder of zero or one both giving zero.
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

const CODE = "033";

const CARTEIRAS: readonly Carteira[] = [
  { code: "101", description: "Cobrança simples com registro", registered: true },
  { code: "102", description: "Cobrança simples sem registro", registered: false },
  { code: "201", description: "Penhor rápido com registro", registered: true },
];

const BY_CODE = new Map(CARTEIRAS.map((carteira) => [carteira.code, carteira]));

/** The length of the código do cedente, which is what a Santander title belongs to. */
export const CEDENTE_LENGTH = 7;

export const SANTANDER: BankLayout = {
  code: CODE,
  name: "Banco Santander",
  nossoNumeroLength: 12,
  hasNossoNumeroCheckDigit: true,

  checkDigit(context: AccountContext, nossoNumero: string): string {
    const carteira = padNumeric(context.carteira, 3, CODE, "carteira");
    if (!BY_CODE.has(carteira)) {
      throw new LayoutError(CODE, `Santander does not offer carteira ${carteira}`);
    }

    const number = padNumeric(nossoNumero, 12, CODE, "nosso número");
    const remainder = mod11Remainder(number, 2, 9);

    // A remainder of 0 or 1 both give 0; there is no letter case here.
    if (remainder === 0 || remainder === 1) {
      return "0";
    }
    return String(11 - remainder);
  },

  carteiras(): readonly Carteira[] {
    return CARTEIRAS;
  },

  carteira(code: string): Carteira | undefined {
    return BY_CODE.get(code.padStart(3, "0"));
  },
};

/**
 * Whether a código do cedente is well formed.
 *
 * Seven digits. It is checked separately because it is the field that actually identifies the
 * title's owner at this bank, and a wrong one produces boletos credited to somebody else's
 * agreement.
 */
export function isValidCedente(cedente: string): boolean {
  return /^\d{7}$/.test(cedente.trim());
}

register(SANTANDER);
