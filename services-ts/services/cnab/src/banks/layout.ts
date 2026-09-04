/**
 * What differs between one bank's CNAB and another's.
 *
 * FEBRABAN publishes a layout and every bank deviates from it. The deviations are not arbitrary and
 * they are not cosmetic — a file built to the generic layout is rejected by all five of the banks
 * modelled here, for five different reasons. The three that matter:
 *
 * - **The nosso número is a different length in a different place.** Itaú's is eight digits,
 *   Bradesco's eleven, Caixa's seventeen. A parser reading a fixed window finds a different field
 *   at every bank.
 * - **Its check digit is computed differently.** This is the part that cannot be papered over with
 *   configuration, and it is why each bank is a type rather than a row in a table: Itaú runs mod-10
 *   over the agency, account, carteira and nosso número together, so the same nosso número in two
 *   accounts has two different digits; Bradesco runs mod-11 over the carteira and nosso número and
 *   has a remainder case that produces the letter **P** instead of a digit. A codebase that models
 *   the check digit as one algorithm with parameters cannot express either.
 * - **The carteira decides what the bank will accept.** A carteira is not a free label: each one
 *   permits particular instructions, and 109 at Itaú behaves nothing like 112.
 *
 * Modelling these as one configurable layout is the mistake this package exists to avoid. It ends
 * with a `if (bank === "341")` inside the check-digit routine, and then a second one, and then the
 * routine is unreadable and wrong for the sixth bank nobody tested.
 */

/** What a bank's nosso número check digit came out as. Bradesco can produce a letter. */
export type CheckDigit = string;

export type Carteira = {
  readonly code: string;
  readonly description: string;
  /** Whether the bank registers the boleto, or the beneficiary tracks it themselves. */
  readonly registered: boolean;
};

/**
 * One bank's dialect.
 *
 * The interface is deliberately small: what differs is the identity, the field widths, the check
 * digit and the carteiras. Everything else about CNAB is shared and lives in the layout modules.
 */
export type BankLayout = {
  /** The three-digit code that identifies the bank in every Brazilian payment system. */
  readonly code: string;
  readonly name: string;
  /** How many digits the nosso número has, excluding any check digit. */
  readonly nossoNumeroLength: number;
  /** Whether the nosso número carries a check digit at all. */
  readonly hasNossoNumeroCheckDigit: boolean;

  /**
   * Computes the nosso número's check digit.
   *
   * Takes the whole account context because several banks need it: Itaú's digit depends on the
   * agency and account, so the same nosso número issued from two accounts has two different digits.
   *
   * @throws when the inputs do not fit the bank's own field widths.
   */
  checkDigit(context: AccountContext, nossoNumero: string): CheckDigit;

  /** The carteiras this bank offers. */
  carteiras(): readonly Carteira[];

  /** Looks a carteira up, or undefined when the bank does not have it. */
  carteira(code: string): Carteira | undefined;
};

export type AccountContext = {
  /** Agency, without its check digit. */
  readonly agency: string;
  /** Account number, without its check digit. */
  readonly account: string;
  /** The carteira the boleto is issued under. */
  readonly carteira: string;
  /**
   * The convênio, where the bank uses one. Banco do Brasil's nosso número format depends on its
   * length, which is why this is part of the context rather than a Banco do Brasil detail.
   */
  readonly convenio?: string;
};

export class LayoutError extends Error {
  readonly bank: string;

  constructor(bank: string, message: string) {
    super(message);
    this.name = "LayoutError";
    this.bank = bank;
  }
}

/** Left-pads with zeros, refusing to truncate. */
export function padNumeric(value: string, width: number, bank: string, field: string): string {
  const digits = value.trim();
  if (!/^\d*$/.test(digits)) {
    throw new LayoutError(bank, `${field} must be digits and is '${value}'`);
  }
  if (digits.length > width) {
    // Truncating a nosso número produces a boleto that belongs to a different debt.
    throw new LayoutError(
      bank,
      `${field} holds ${width} digits and '${digits}' has ${digits.length}; ` +
        `truncating it would name a different title`,
    );
  }
  return digits.padStart(width, "0");
}

/**
 * Modulo 10, as the boleto schemes use it.
 *
 * Weights alternate 2 and 1 from the right, and a product above nine has its digits summed rather
 * than being carried whole — 7 × 2 = 14 contributes 5, not 14. Getting that wrong produces digits
 * that are right about half the time, which is the worst kind of wrong because it passes a casual
 * test.
 */
export function mod10(digits: string): number {
  let sum = 0;
  let weight = 2;
  for (let position = digits.length - 1; position >= 0; position--) {
    let product = Number(digits[position]) * weight;
    if (product > 9) {
      product = Math.floor(product / 10) + (product % 10);
    }
    sum += product;
    weight = weight === 2 ? 1 : 2;
  }
  const remainder = sum % 10;
  return remainder === 0 ? 0 : 10 - remainder;
}

/**
 * Modulo 11 with a cycling weight range.
 *
 * The remainder is returned raw rather than resolved into a digit, because what the banks do with
 * it is exactly where they differ: Bradesco turns a remainder of 1 into the letter `P`, and a
 * scheme that resolves the remainder inside this function cannot express that.
 */
export function mod11Remainder(digits: string, minWeight: number, maxWeight: number): number {
  let sum = 0;
  let weight = minWeight;
  for (let position = digits.length - 1; position >= 0; position--) {
    sum += Number(digits[position]) * weight;
    weight = weight === maxWeight ? minWeight : weight + 1;
  }
  return sum % 11;
}

const REGISTRY = new Map<string, BankLayout>();

/** Registers a bank. Called by each bank module as it loads. */
export function register(layout: BankLayout): void {
  const existing = REGISTRY.get(layout.code);
  if (existing !== undefined && existing !== layout) {
    throw new LayoutError(layout.code, `two layouts claim bank ${layout.code}`);
  }
  REGISTRY.set(layout.code, layout);
}

/**
 * Finds a bank's layout.
 *
 * Throws rather than falling back to a generic layout. A generic layout produces a file the bank
 * rejects, and it does so silently at build time and loudly three days later.
 */
export function layoutFor(code: string): BankLayout {
  const layout = REGISTRY.get(code);
  if (layout === undefined) {
    throw new LayoutError(
      code,
      `no layout for bank ${code}; a generic layout produces a file the bank rejects, ` +
        `so this refuses rather than guessing`,
    );
  }
  return layout;
}

/** Every bank with a layout. */
export function registeredBanks(): readonly string[] {
  return [...REGISTRY.keys()].sort();
}
