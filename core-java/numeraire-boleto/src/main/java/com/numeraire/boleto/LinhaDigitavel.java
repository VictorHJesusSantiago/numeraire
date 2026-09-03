package com.numeraire.boleto;

import java.util.Objects;

/**
 * The 47 digits printed above a boleto's barcode, for when the scanner will not read it.
 *
 * <p>Split into five fields with dots and spaces, because that is how a person keys it: the
 * grouping is not decoration, it is what makes each field's check digit useful. Type field two
 * wrong and the app can say so before the whole number is submitted.
 *
 * <p>Parsing it back into a barcode is a rearrangement rather than a split, and doing it wrong is
 * the commonest boleto bug there is: the free field is broken across the first three fields while
 * the due-date factor and the amount sit at the end. Code that reads the line in place gets a
 * barcode whose amount is part of somebody's account number.
 */
public record LinhaDigitavel(
        String field1, String field2, String field3, String field4, String field5) {

    public LinhaDigitavel {
        Objects.requireNonNull(field1, "field1");
        Objects.requireNonNull(field2, "field2");
        Objects.requireNonNull(field3, "field3");
        Objects.requireNonNull(field4, "field4");
        Objects.requireNonNull(field5, "field5");
        if (field1.length() != 10 || field2.length() != 11 || field3.length() != 11
                || field4.length() != 1 || field5.length() != 14) {
            throw new IllegalArgumentException("the five fields are 10, 11, 11, 1 and 14 digits");
        }
    }

    /** The 47 digits with nothing between them. */
    public String digits() {
        return field1 + field2 + field3 + field4 + field5;
    }

    /** How it is printed on a bill and shown in an app. */
    public String formatted() {
        return field1.substring(0, 5) + "." + field1.substring(5)
                + " " + field2.substring(0, 5) + "." + field2.substring(5)
                + " " + field3.substring(0, 5) + "." + field3.substring(5)
                + " " + field4
                + " " + field5;
    }

    /** Parses 47 digits, with or without the punctuation a person pastes in. */
    public static LinhaDigitavel parse(String text) {
        Objects.requireNonNull(text, "text");
        StringBuilder digits = new StringBuilder(47);
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }
        String value = digits.toString();
        if (value.length() != 47) {
            throw new IllegalArgumentException(
                    "a linha digitavel is 47 digits, not " + value.length()
                            + "; a 48-digit code is a concessionaria bill, which is a different format");
        }
        return new LinhaDigitavel(
                value.substring(0, 10),
                value.substring(10, 21),
                value.substring(21, 32),
                value.substring(32, 33),
                value.substring(33));
    }

    /** Whether each of the three field check digits is the one its content gives. */
    public boolean checkDigitsAreValid() {
        return CheckDigits.fieldModuloTen(field1.substring(0, 9)) == lastDigitOf(field1)
                && CheckDigits.fieldModuloTen(field2.substring(0, 10)) == lastDigitOf(field2)
                && CheckDigits.fieldModuloTen(field3.substring(0, 10)) == lastDigitOf(field3);
    }

    /**
     * Reassembles the barcode this line came from.
     *
     * <p>The barcode's own general check digit is verified by {@link Barcode}'s constructor, so a
     * line whose fields each check out but which was assembled wrongly still fails here -- which is
     * what makes the two schemes worth having together.
     */
    public Barcode toBarcode() {
        if (!checkDigitsAreValid()) {
            throw new IllegalArgumentException(
                    "a field check digit does not match: the line was mistyped");
        }
        String bankAndCurrency = field1.substring(0, 4);
        String freeField = field1.substring(4, 9) + field2.substring(0, 10) + field3.substring(0, 10);
        return new Barcode(bankAndCurrency + field4 + field5 + freeField);
    }

    private static int lastDigitOf(String field) {
        return field.charAt(field.length() - 1) - '0';
    }

    @Override
    public String toString() {
        return formatted();
    }
}
