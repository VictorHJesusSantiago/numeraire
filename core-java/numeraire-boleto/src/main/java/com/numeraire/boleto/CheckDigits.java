package com.numeraire.boleto;

/**
 * The two check-digit schemes a boleto uses, which are not the same scheme.
 *
 * <p>The barcode carries one general digit computed modulo eleven; the linha digitavel carries three
 * more, each computed modulo ten over its own field. Both are in the same 47-digit string a person
 * reads off a bill, and implementations routinely apply one where the other belongs.
 *
 * <p>The two exist for different reasons. The modulo-eleven digit protects the barcode, which is
 * read by a machine and either scans or does not. The modulo-ten digits protect the typed line,
 * which a person keys in field by field -- so each field gets its own digit and a mistyped field is
 * caught before the whole number is submitted, rather than after.
 */
public final class CheckDigits {

    private CheckDigits() {
    }

    /**
     * The general check digit of a barcode: modulo eleven, weights cycling two to nine from the
     * right.
     *
     * <p>The exceptional remainders are the trap. A computed digit of 0, 10 or 11 all become 1 --
     * not 0, and not the remainder itself. Writing the natural {@code 11 - remainder} without the
     * exception produces 10 and 11, which are not digits, and mapping them to 0 produces a barcode
     * that every bank rejects.
     */
    public static int barcodeGeneral(String fortyThreeDigits) {
        if (fortyThreeDigits.length() != 43) {
            throw new IllegalArgumentException(
                    "the general digit covers the 43 digits other than itself, not "
                            + fortyThreeDigits.length());
        }
        int sum = 0;
        int weight = 2;
        for (int i = fortyThreeDigits.length() - 1; i >= 0; i--) {
            sum += digitAt(fortyThreeDigits, i) * weight;
            weight = weight == 9 ? 2 : weight + 1;
        }

        int digit = 11 - (sum % 11);
        return (digit == 0 || digit == 10 || digit == 11) ? 1 : digit;
    }

    /**
     * A linha digitavel field's check digit: modulo ten, weights alternating two and one from the
     * right, each product reduced by adding its own digits.
     *
     * <p>Same digit-sum step as the card industry's Luhn, and dropped just as often. Without it the
     * digit is right about one time in ten.
     */
    public static int fieldModuloTen(String digits) {
        int sum = 0;
        int weight = 2;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int product = digitAt(digits, i) * weight;
            sum += product > 9 ? product - 9 : product;
            weight = weight == 2 ? 1 : 2;
        }
        return (10 - (sum % 10)) % 10;
    }

    private static int digitAt(String digits, int index) {
        char character = digits.charAt(index);
        if (character < '0' || character > '9') {
            throw new IllegalArgumentException(
                    "'" + character + "' is not a digit, at position " + index + " of " + digits);
        }
        return character - '0';
    }
}
