package com.numeraire.common.money;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The currencies this platform knows, indexed by both of the codes the outside world uses.
 *
 * <p>The set is deliberately finite and stated here rather than read from the JDK's own currency
 * table. {@link java.util.Currency} follows the host JVM's locale data, which changes between
 * releases and between machines -- a ledger whose interpretation of a stored amount depends on the
 * JDK it is running under is not a ledger. These digit counts are pinned.
 */
public final class Currencies {

    private static final Map<String, CurrencyUnit> BY_CODE = new LinkedHashMap<>();
    private static final Map<Integer, CurrencyUnit> BY_NUMERIC = new LinkedHashMap<>();

    public static final CurrencyUnit BRL = register("BRL", 986, 2, "Brazilian real");
    public static final CurrencyUnit USD = register("USD", 840, 2, "US dollar");
    public static final CurrencyUnit EUR = register("EUR", 978, 2, "Euro");
    public static final CurrencyUnit GBP = register("GBP", 826, 2, "Pound sterling");
    public static final CurrencyUnit JPY = register("JPY", 392, 0, "Japanese yen");
    public static final CurrencyUnit CHF = register("CHF", 756, 2, "Swiss franc");
    public static final CurrencyUnit CAD = register("CAD", 124, 2, "Canadian dollar");
    public static final CurrencyUnit AUD = register("AUD", 36, 2, "Australian dollar");
    public static final CurrencyUnit CNY = register("CNY", 156, 2, "Chinese yuan");
    public static final CurrencyUnit ARS = register("ARS", 32, 2, "Argentine peso");
    public static final CurrencyUnit CLP = register("CLP", 152, 0, "Chilean peso");
    public static final CurrencyUnit COP = register("COP", 170, 2, "Colombian peso");
    public static final CurrencyUnit MXN = register("MXN", 484, 2, "Mexican peso");
    public static final CurrencyUnit PYG = register("PYG", 600, 0, "Paraguayan guarani");
    public static final CurrencyUnit UYU = register("UYU", 858, 2, "Uruguayan peso");
    public static final CurrencyUnit PEN = register("PEN", 604, 2, "Peruvian sol");
    public static final CurrencyUnit ZAR = register("ZAR", 710, 2, "South African rand");
    public static final CurrencyUnit INR = register("INR", 356, 2, "Indian rupee");
    public static final CurrencyUnit KRW = register("KRW", 410, 0, "South Korean won");
    public static final CurrencyUnit SGD = register("SGD", 702, 2, "Singapore dollar");
    public static final CurrencyUnit HKD = register("HKD", 344, 2, "Hong Kong dollar");
    public static final CurrencyUnit NOK = register("NOK", 578, 2, "Norwegian krone");
    public static final CurrencyUnit SEK = register("SEK", 752, 2, "Swedish krona");
    public static final CurrencyUnit DKK = register("DKK", 208, 2, "Danish krone");
    public static final CurrencyUnit PLN = register("PLN", 985, 2, "Polish zloty");
    public static final CurrencyUnit TRY = register("TRY", 949, 2, "Turkish lira");
    public static final CurrencyUnit KWD = register("KWD", 414, 3, "Kuwaiti dinar");
    public static final CurrencyUnit BHD = register("BHD", 48, 3, "Bahraini dinar");
    public static final CurrencyUnit JOD = register("JOD", 400, 3, "Jordanian dinar");
    public static final CurrencyUnit TND = register("TND", 788, 3, "Tunisian dinar");
    public static final CurrencyUnit CLF = register("CLF", 990, 4, "Chilean unidad de fomento");
    public static final CurrencyUnit XAU = register("XAU", 959, 4, "Gold, troy ounce");
    public static final CurrencyUnit XDR = register("XDR", 960, 4, "IMF special drawing rights");

    private Currencies() {
    }

    private static CurrencyUnit register(String code, int numeric, int digits, String name) {
        CurrencyUnit unit = new CurrencyUnit(code, numeric, digits, name);
        BY_CODE.put(code, unit);
        BY_NUMERIC.put(numeric, unit);
        return unit;
    }

    /** @throws IllegalArgumentException if the code is not one this platform settles in. */
    public static CurrencyUnit of(String code) {
        CurrencyUnit unit = BY_CODE.get(code == null ? null : code.toUpperCase());
        if (unit == null) {
            throw new IllegalArgumentException("unknown currency: " + code);
        }
        return unit;
    }

    /** The numeric form, as it arrives in an ISO 8583 field 49 or an ISO 20422 amount. */
    public static CurrencyUnit ofNumeric(int numericCode) {
        CurrencyUnit unit = BY_NUMERIC.get(numericCode);
        if (unit == null) {
            throw new IllegalArgumentException("unknown ISO 4217 numeric code: " + numericCode);
        }
        return unit;
    }

    public static Optional<CurrencyUnit> find(String code) {
        return Optional.ofNullable(code == null ? null : BY_CODE.get(code.toUpperCase()));
    }

    public static boolean isKnown(String code) {
        return code != null && BY_CODE.containsKey(code.toUpperCase());
    }

    public static Collection<CurrencyUnit> all() {
        return List.copyOf(BY_CODE.values());
    }
}
