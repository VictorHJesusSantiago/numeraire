package com.numeraire.swift;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * How an amount is written in a SWIFT MT message, which is not how it is written anywhere else.
 *
 * <p>Three rules, and each one has caused real losses:
 *
 * <ul>
 *   <li><b>The decimal separator is a comma.</b> Always, in every field, regardless of the
 *       currency or the country. A parser using the platform's locale reads {@code 1234,56} as
 *       1,234 in a country that groups with commas -- the amount is a hundred times too small and
 *       it looks like a plausible payment.
 *   <li><b>There is no thousands separator.</b> None at all, so a million is {@code 1000000,}.
 *   <li><b>The comma is mandatory even when there are no decimals.</b> A whole amount ends with a
 *       trailing comma: one million yen is {@code 1000000,} and not {@code 1000000}.
 * </ul>
 *
 * <p>The number of decimal places must also match what the currency actually has. A yen amount with
 * two decimal places is rejected by the network rather than rounded, and the payment is returned
 * days later.
 *
 * <p>The whole field is at most fifteen characters including the comma, which caps a single MT103
 * at around 99,999,999,999,99 in a two-decimal currency. Larger payments are split or sent as an
 * MT202 between institutions.
 */
public record SwiftAmount(Money money) {

    private static final int MAX_LENGTH = 15;

    public SwiftAmount {
        Objects.requireNonNull(money, "money");
        if (money.isNegative()) {
            throw new IllegalArgumentException(
                    "an MT amount is never negative; the message type carries the direction");
        }
    }

    public static SwiftAmount of(Money money) {
        return new SwiftAmount(money);
    }

    /** Formats the amount the way field 32A carries it. */
    public String format() {
        String plain = money.toDecimal().toPlainString();
        String formatted = plain.indexOf('.') >= 0
                ? plain.replace('.', ',')
                : plain + ",";

        if (formatted.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("the amount " + formatted + " is "
                    + formatted.length() + " characters and the field holds " + MAX_LENGTH
                    + "; a payment this size goes as an MT202 or is split");
        }
        return formatted;
    }

    /**
     * Reads an amount written the SWIFT way, in the given currency.
     *
     * <p>The currency has to be supplied because the text alone does not say how many decimals are
     * meaningful, and {@code 1000,} is a thousand yen or a thousand dollars depending on it.
     */
    public static SwiftAmount parse(String text, CurrencyUnit currency) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(currency, "currency");

        if (text.indexOf('.') >= 0) {
            throw new IllegalArgumentException(
                    "an MT amount separates decimals with a comma, not a full stop: " + text);
        }
        int comma = text.indexOf(',');
        if (comma < 0) {
            throw new IllegalArgumentException(
                    "an MT amount always carries its comma, even with no decimals: " + text);
        }
        if (comma != text.lastIndexOf(',')) {
            throw new IllegalArgumentException(
                    "an MT amount has no thousands separator: " + text);
        }

        String decimals = text.substring(comma + 1);
        if (decimals.length() > currency.minorUnitDigits()) {
            throw new IllegalArgumentException(text + " has " + decimals.length()
                    + " decimal places and " + currency.code() + " has "
                    + currency.minorUnitDigits() + "; the network rejects this rather than rounding");
        }

        String normalised = text.substring(0, comma)
                + (decimals.isEmpty() ? "" : "." + decimals);
        return new SwiftAmount(Money.of(new BigDecimal(normalised), currency));
    }

    /** Parses field 32A: six date digits, a three-letter currency, then the amount. */
    public static ValueDateAmount parseValueDateAmount(String field32A) {
        Objects.requireNonNull(field32A, "field32A");
        if (field32A.length() < 10) {
            throw new IllegalArgumentException("field 32A is a date, a currency and an amount: "
                    + field32A);
        }
        String date = field32A.substring(0, 6);
        CurrencyUnit currency = Currencies.of(field32A.substring(6, 9));
        SwiftAmount amount = parse(field32A.substring(9), currency);

        // YYMMDD, with the century inferred. SWIFT has no room for it, so a two-digit year is read
        // as this century -- correct until 2100 and stated here rather than assumed silently.
        int year = 2000 + Integer.parseInt(date.substring(0, 2));
        int month = Integer.parseInt(date.substring(2, 4));
        int day = Integer.parseInt(date.substring(4, 6));

        return new ValueDateAmount(java.time.LocalDate.of(year, month, day), amount.money());
    }

    /** Formats field 32A from a value date and an amount. */
    public static String formatValueDateAmount(java.time.LocalDate valueDate, Money money) {
        return String.format("%02d%02d%02d",
                        valueDate.getYear() % 100, valueDate.getMonthValue(), valueDate.getDayOfMonth())
                + money.currency().code()
                + new SwiftAmount(money).format();
    }

    /** What field 32A carries: when it settles and how much. */
    public record ValueDateAmount(java.time.LocalDate valueDate, Money amount) {
    }

    @Override
    public String toString() {
        return money.currency().code() + format();
    }
}
