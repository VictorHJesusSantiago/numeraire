/**
 * The registered bank layouts.
 *
 * Importing this module registers all five. The registry is populated by side effect of each bank
 * module loading, so a consumer that imports one bank directly gets that bank and not the others —
 * which is correct, and is why `layoutFor` refuses an unregistered code rather than returning a
 * generic layout that would build a file the bank rejects.
 */

export {
  type AccountContext,
  type BankLayout,
  type Carteira,
  type CheckDigit,
  LayoutError,
  layoutFor,
  mod10,
  mod11Remainder,
  padNumeric,
  registeredBanks,
} from "./layout.ts";

export { BANCO_DO_BRASIL, carriesCheckDigit, nossoNumeroLengthFor } from "./bancodobrasil.ts";
export { BRADESCO, LETTER_CHECK_DIGIT, LETTER_REMAINDER } from "./bradesco.ts";
export { CAIXA, MODALITIES, modalityOf } from "./caixa.ts";
export { CEDENTE_LENGTH, isValidCedente, SANTANDER } from "./santander.ts";
export { isDirectCarteira, ITAU } from "./itau.ts";
