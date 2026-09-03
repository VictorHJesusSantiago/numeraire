package com.numeraire.boleto;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.util.Objects;

/**
 * The 44-digit boleto barcode, and the 47-digit line a person types when the scanner fails.
 *
 * <p>The barcode's layout is fixed by FEBRABAN:
 *
 * <pre>
 *   positions  1-3   the bank's COMPE code
 *              4     the currency, always 9 for the real
 *              5     the general check digit
 *              6-9   the due-date factor
 *              10-19 the amount, in centavos, right-aligned and zero-filled
 *              20-44 the free field, whose meaning each bank defines for itself
 * </pre>
 *
 * <p>The linha digitavel is the same 44 digits rearranged into five fields with three extra check
 * digits, and the rearrangement is not a simple split: the free field is broken across the first
 * three fields while the factor and the amount move to the end. Reading a linha digitavel therefore
 * means reassembling the barcode, not parsing the line in place, and the two must round-trip.
 *
 * <p>The amount occupies ten digits, so the largest boleto that can exist is 99,999,999.99. That is
 * a real limit rather than a theoretical one -- a larger payment has to be split or sent another
 * way.
 */
public record Barcode(String digits) {

    private static final int LENGTH = 44;

    public Barcode {
        Objects.requireNonNull(digits, "digits");
        if (digits.length() != LENGTH) {
            throw new IllegalArgumentException(
                    "a boleto barcode is 44 digits, not " + digits.length());
        }
        for (int i = 0; i < LENGTH; i++) {
            char character = digits.charAt(i);
            if (character < '0' || character > '9') {
                throw new IllegalArgumentException("a barcode is digits only: " + digits);
            }
        }
        int computed = CheckDigits.barcodeGeneral(withoutGeneralDigit(digits));
        int stated = digits.charAt(4) - '0';
        if (computed != stated) {
            throw new IllegalArgumentException("the general check digit is " + stated
                    + " and the content gives " + computed + "; this barcode was misread");
        }
    }

    // ------------------------------------------------------------------ building

    /**
     * Assembles a barcode and computes its general check digit.
     *
     * <p>The free field is the bank's own, and its 25 digits usually carry the agency, the wallet
     * and the nosso numero. This class does not interpret it, because there is no national layout to
     * interpret it against -- each bank publishes its own, and a parser that assumes one silently
     * misreads the others.
     */
    public static Barcode of(String bankCode, DueDateFactor factor, Money amount, String freeField) {
        Objects.requireNonNull(bankCode, "bankCode");
        Objects.requireNonNull(factor, "factor");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(freeField, "freeField");

        if (bankCode.length() != 3) {
            throw new IllegalArgumentException("a COMPE bank code is three digits: " + bankCode);
        }
        if (freeField.length() != 25) {
            throw new IllegalArgumentException(
                    "the free field is 25 digits, not " + freeField.length());
        }
        if (!amount.currency().equals(Currencies.BRL)) {
            throw new IllegalArgumentException("a boleto is in reais: " + amount);
        }
        if (amount.isNegative()) {
            throw new IllegalArgumentException("a boleto amount is not negative: " + amount);
        }
        if (amount.minorUnits() > 9_999_999_999L) {
            throw new IllegalArgumentException("the amount field holds ten digits, so the largest "
                    + "boleto is 99999999.99; this one is " + amount);
        }

        String withoutDigit = bankCode + "9" + factor.digits()
                + String.format("%010d", amount.minorUnits()) + freeField;
        int general = CheckDigits.barcodeGeneral(withoutDigit);

        // withoutDigit already excludes the general digit, so its position 4 is the factor's first
        // digit -- the tail resumes there, not one further on.
        return new Barcode(bankCode + "9" + general + withoutDigit.substring(4));
    }

    /** The 43 digits the general check digit is computed over: everything but itself. */
    private static String withoutGeneralDigit(String barcode) {
        return barcode.substring(0, 4) + barcode.substring(5);
    }

    // ------------------------------------------------------------------ reading

    public String bankCode() {
        return digits.substring(0, 3);
    }

    public String currencyCode() {
        return digits.substring(3, 4);
    }

    public int generalCheckDigit() {
        return digits.charAt(4) - '0';
    }

    public DueDateFactor dueDateFactor() {
        return new DueDateFactor(Integer.parseInt(digits.substring(5, 9)));
    }

    public Money amount() {
        return Money.ofMinor(Long.parseLong(digits.substring(9, 19)), Currencies.BRL);
    }

    /** The bank's own 25 digits. Not interpreted here: there is no national layout. */
    public String freeField() {
        return digits.substring(19);
    }

    /** Whether the boleto states an amount. Zero means the payer enters one. */
    public boolean hasAmount() {
        return !amount().isZero();
    }

    // ------------------------------------------------------------------ the typed line

    /**
     * The 47-digit linha digitavel, with its three modulo-ten check digits.
     *
     * <p>The fields are:
     *
     * <pre>
     *   field 1  bank, currency, free field digits 1-5,   plus a check digit  (10)
     *   field 2  free field digits 6-15,                  plus a check digit  (11)
     *   field 3  free field digits 16-25,                 plus a check digit  (11)
     *   field 4  the barcode's general check digit                            (1)
     *   field 5  the due-date factor and the amount                           (14)
     * </pre>
     */
    public LinhaDigitavel toLinhaDigitavel() {
        String free = freeField();

        String field1 = bankCode() + currencyCode() + free.substring(0, 5);
        String field2 = free.substring(5, 15);
        String field3 = free.substring(15, 25);

        return new LinhaDigitavel(
                field1 + CheckDigits.fieldModuloTen(field1),
                field2 + CheckDigits.fieldModuloTen(field2),
                field3 + CheckDigits.fieldModuloTen(field3),
                String.valueOf(generalCheckDigit()),
                digits.substring(5, 19));
    }

    @Override
    public String toString() {
        return digits;
    }
}
