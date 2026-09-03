package com.numeraire.accounts;

/**
 * The modulo-ten scheme computed over the branch and the account together, as Itau uses.
 *
 * <p>Weights alternate two and one from the right, and each product is reduced by adding its own
 * digits -- so a product of 14 contributes 5, not 14. That digit-sum step is the part that gets
 * dropped in reimplementations, and dropping it produces a digit that is right for roughly one
 * account in ten, which is far worse than being wrong for all of them because it passes a casual
 * test.
 *
 * <p>Covering the branch as well as the account is what makes this scheme catch a payment sent to
 * the right account number at the wrong branch. A scheme over the account alone cannot.
 */
public final class Modulo10Scheme implements CheckDigitScheme {

    private final String institution;
    private final int accountLength;

    public Modulo10Scheme(String institution, int accountLength) {
        this.institution = institution;
        this.accountLength = accountLength;
    }

    /** Itau: a four-digit branch and a five-digit account. */
    public static Modulo10Scheme itau() {
        return new Modulo10Scheme("Itau Unibanco", 5);
    }

    @Override
    public String institution() {
        return institution;
    }

    @Override
    public String compute(String branch, String account) {
        String digits = pad(branch, 4) + pad(account, accountLength);

        int sum = 0;
        int weight = 2;
        for (int i = 0; i < digits.length(); i++) {
            int product = (digits.charAt(i) - '0') * weight;
            // Reduce the product to a single digit: 14 becomes 1 + 4.
            sum += product > 9 ? product - 9 : product;
            weight = weight == 2 ? 1 : 2;
        }

        int digit = (10 - (sum % 10)) % 10;
        return String.valueOf(digit);
    }

    private static String pad(String value, int length) {
        if (value.length() > length) {
            throw new IllegalArgumentException(
                    "expected at most " + length + " digits, got " + value);
        }
        return "0".repeat(length - value.length()) + value;
    }
}
