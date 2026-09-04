/**
 * Itaú, bank 341.
 *
 * The distinguishing fact: **the nosso número's check digit depends on the account it was issued
 * from.** Itaú runs mod-10 over the agency, the account, the carteira and the nosso número
 * concatenated, so nosso número `00000001` issued from one account and from another produce
 * different digits. A system that caches "the check digit for 00000001" is wrong the moment a
 * second account exists.
 *
 * Two of Itaú's carteiras are exceptions to even that. For 126, 131, 146, 150 and 168 — the
 * "sem registro" direct carteiras — the digit is computed over the carteira and nosso número only,
 * without the agency and account. The bank is not being capricious: those carteiras are not
 * registered with the bank at all, so the account is not part of the boleto's identity.
 *
 * That exception is the reason this is a module and not a row in a configuration table.
 */

import {
  type AccountContext,
  type BankLayout,
  type Carteira,
  LayoutError,
  mod10,
  padNumeric,
  register,
} from "./layout.ts";

const CODE = "341";

/** The carteiras whose check digit ignores the agency and account. */
const DIRECT_CARTEIRAS = new Set(["126", "131", "146", "150", "168"]);

const CARTEIRAS: readonly Carteira[] = [
  { code: "109", description: "Direta eletrônica com registro", registered: true },
  { code: "112", description: "Escritural eletrônica com registro", registered: true },
  { code: "115", description: "Direta eletrônica com registro (dólar)", registered: true },
  { code: "126", description: "Direta eletrônica sem registro", registered: false },
  { code: "131", description: "Cobrança escritural sem registro", registered: false },
  { code: "146", description: "Direta eletrônica sem registro (emissão parcial)", registered: false },
  { code: "150", description: "Direta eletrônica sem registro (emissão integral)", registered: false },
  { code: "168", description: "Cobrança direta sem registro", registered: false },
  { code: "175", description: "Direta eletrônica sem emissão", registered: true },
  { code: "180", description: "Direta eletrônica emissão integral", registered: true },
  { code: "188", description: "Escritural eletrônica sem emissão", registered: true },
  { code: "198", description: "Direta eletrônica sem emissão (dólar)", registered: true },
];

const BY_CODE = new Map(CARTEIRAS.map((carteira) => [carteira.code, carteira]));

export const ITAU: BankLayout = {
  code: CODE,
  name: "Itaú Unibanco",
  nossoNumeroLength: 8,
  hasNossoNumeroCheckDigit: true,

  checkDigit(context: AccountContext, nossoNumero: string): string {
    const carteira = padNumeric(context.carteira, 3, CODE, "carteira");
    if (!BY_CODE.has(carteira)) {
      // A carteira Itaú does not offer produces a boleto the bank will not register, and the
      // check digit would be arithmetically fine and commercially meaningless.
      throw new LayoutError(CODE, `Itaú does not offer carteira ${carteira}`);
    }
    const number = padNumeric(nossoNumero, 8, CODE, "nosso número");

    if (DIRECT_CARTEIRAS.has(carteira)) {
      // Not registered with the bank, so the account is not part of the title's identity.
      return String(mod10(carteira + number));
    }

    const agency = padNumeric(context.agency, 4, CODE, "agência");
    const account = padNumeric(context.account, 5, CODE, "conta");
    return String(mod10(agency + account + carteira + number));
  },

  carteiras(): readonly Carteira[] {
    return CARTEIRAS;
  },

  carteira(code: string): Carteira | undefined {
    return BY_CODE.get(code.padStart(3, "0"));
  },
};

/**
 * Whether this carteira's check digit ignores the agency and account.
 *
 * Exposed because it is the fact most likely to be got wrong by anyone integrating, and a silent
 * difference in a check digit is a boleto nobody can pay.
 */
export function isDirectCarteira(code: string): boolean {
  return DIRECT_CARTEIRAS.has(code.padStart(3, "0"));
}

register(ITAU);
