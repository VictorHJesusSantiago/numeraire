package com.numeraire.common.money;

import java.util.Objects;

/**
 * An ISO 4217 currency, and specifically the number of digits its minor unit has.
 *
 * <p>That last number is the whole reason this type exists rather than a bare string. A great deal
 * of banking software assumes two decimal places, and the assumption is wrong often enough to
 * matter: the Japanese yen has none, so 100 JPY is one hundred yen and not one yen; the Kuwaiti
 * dinar has three, so a 1,000 minor-unit amount is one dinar and not ten. A system that stores
 * amounts in minor units -- which every correct system does, because binary floating point cannot
 * represent a tenth -- cannot interpret a single stored amount without knowing this digit count.
 *
 * <p>The numeric code is carried because the payment rails use it rather than the letters. ISO 8583
 * field 49 and ISO 20022 both accept it, and a card message arriving with 986 has to become BRL
 * somewhere.
 */
public record CurrencyUnit(String code, int numericCode, int minorUnitDigits, String displayName)
        implements Comparable<CurrencyUnit> {

    public CurrencyUnit {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(displayName, "displayName");
        if (code.length() != 3) {
            throw new IllegalArgumentException("an ISO 4217 code has three letters: " + code);
        }
        for (int i = 0; i < 3; i++) {
            char character = code.charAt(i);
            if (character < 'A' || character > 'Z') {
                throw new IllegalArgumentException("an ISO 4217 code is upper case letters: " + code);
            }
        }
        if (numericCode < 0 || numericCode > 999) {
            throw new IllegalArgumentException("an ISO 4217 numeric code has three digits: " + numericCode);
        }
        // Four is the largest in use: the Chilean unidad de fomento, an inflation-indexed unit of
        // account that is quoted to four places.
        if (minorUnitDigits < 0 || minorUnitDigits > 4) {
            throw new IllegalArgumentException("unsupported minor unit digits: " + minorUnitDigits);
        }
    }

    /** 10^minorUnitDigits: how many minor units make one major unit. */
    public long minorUnitsPerMajor() {
        long factor = 1;
        for (int i = 0; i < minorUnitDigits; i++) {
            factor *= 10;
        }
        return factor;
    }

    @Override
    public int compareTo(CurrencyUnit other) {
        return code.compareTo(other.code);
    }

    @Override
    public String toString() {
        return code;
    }
}
