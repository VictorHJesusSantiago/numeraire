/**
 * The currencies this layer knows, with the same minor-unit digits the Java core pins.
 *
 * Pinned in both places rather than fetched from one, and the duplication is deliberate. A service
 * that asks the core for a currency's scale cannot format an amount when the core is unreachable,
 * and formatting an amount is exactly what a statement service does when everything else is down.
 * The two tables must agree, and a test in each keeps them agreeing.
 *
 * `Intl.NumberFormat` is not used to decide the scale. It follows the runtime's ICU data, which
 * differs between Node builds, and a stored amount whose meaning depends on the container image is
 * not an amount.
 */

export type Currency = {
  readonly code: string;
  readonly numericCode: number;
  readonly minorUnitDigits: number;
  readonly name: string;
};

const CURRENCIES: readonly Currency[] = [
  { code: "BRL", numericCode: 986, minorUnitDigits: 2, name: "Brazilian real" },
  { code: "USD", numericCode: 840, minorUnitDigits: 2, name: "US dollar" },
  { code: "EUR", numericCode: 978, minorUnitDigits: 2, name: "Euro" },
  { code: "GBP", numericCode: 826, minorUnitDigits: 2, name: "Pound sterling" },
  { code: "JPY", numericCode: 392, minorUnitDigits: 0, name: "Japanese yen" },
  { code: "CHF", numericCode: 756, minorUnitDigits: 2, name: "Swiss franc" },
  { code: "CAD", numericCode: 124, minorUnitDigits: 2, name: "Canadian dollar" },
  { code: "AUD", numericCode: 36, minorUnitDigits: 2, name: "Australian dollar" },
  { code: "CNY", numericCode: 156, minorUnitDigits: 2, name: "Chinese yuan" },
  { code: "ARS", numericCode: 32, minorUnitDigits: 2, name: "Argentine peso" },
  { code: "CLP", numericCode: 152, minorUnitDigits: 0, name: "Chilean peso" },
  { code: "MXN", numericCode: 484, minorUnitDigits: 2, name: "Mexican peso" },
  { code: "PYG", numericCode: 600, minorUnitDigits: 0, name: "Paraguayan guarani" },
  { code: "UYU", numericCode: 858, minorUnitDigits: 2, name: "Uruguayan peso" },
  { code: "KRW", numericCode: 410, minorUnitDigits: 0, name: "South Korean won" },
  { code: "KWD", numericCode: 414, minorUnitDigits: 3, name: "Kuwaiti dinar" },
  { code: "BHD", numericCode: 48, minorUnitDigits: 3, name: "Bahraini dinar" },
  { code: "JOD", numericCode: 400, minorUnitDigits: 3, name: "Jordanian dinar" },
  { code: "TND", numericCode: 788, minorUnitDigits: 3, name: "Tunisian dinar" },
  { code: "CLF", numericCode: 990, minorUnitDigits: 4, name: "Chilean unidad de fomento" },
];

const BY_CODE = new Map(CURRENCIES.map((currency) => [currency.code, currency]));
const BY_NUMERIC = new Map(CURRENCIES.map((currency) => [currency.numericCode, currency]));

export function currencyByCode(code: string): Currency {
  const currency = BY_CODE.get(code.toUpperCase());
  if (currency === undefined) {
    throw new RangeError(`unknown currency: ${code}`);
  }
  return currency;
}

/** The numeric form, as it arrives from a card message or an ISO 20022 amount. */
export function currencyByNumeric(numericCode: number): Currency {
  const currency = BY_NUMERIC.get(numericCode);
  if (currency === undefined) {
    throw new RangeError(`unknown ISO 4217 numeric code: ${numericCode}`);
  }
  return currency;
}

export function isKnownCurrency(code: string): boolean {
  return BY_CODE.has(code.toUpperCase());
}

export function allCurrencies(): readonly Currency[] {
  return CURRENCIES;
}
