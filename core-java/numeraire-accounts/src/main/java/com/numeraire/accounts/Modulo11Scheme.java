package com.numeraire.accounts;

/**
 * A modulo-eleven scheme over the account number alone, with configurable weights.
 *
 * <p>Modulo eleven catches more than modulo ten -- every single wrong digit and every transposition
 * of adjacent digits -- at the cost of a remainder that can be ten, which is not a digit. Each
 * institution resolves that differently, which is why the two exceptional remainders are parameters
 * here rather than assumptions.
 *
 * <p>Bradesco writes a P for the remainder that would be ten and a zero for the one that would be
 * eleven. Mapping the P to zero instead -- the obvious shortcut -- collides with the accounts whose
 * digit is genuinely zero, and the collision is silent.
 */
public final class Modulo11Scheme implements CheckDigitScheme {

    private final String institution;
    private final int accountLength;
    private final int firstWeight;
    private final int lastWeight;
    private final String whenRemainderIsOne;
    private final String whenRemainderIsZero;

    public Modulo11Scheme(
            String institution,
            int accountLength,
            int firstWeight,
            int lastWeight,
            String whenRemainderIsOne,
            String whenRemainderIsZero) {
        this.institution = institution;
        this.accountLength = accountLength;
        this.firstWeight = firstWeight;
        this.lastWeight = lastWeight;
        this.whenRemainderIsOne = whenRemainderIsOne;
        this.whenRemainderIsZero = whenRemainderIsZero;
    }

    /** Bradesco: seven digits, weights two to seven, P for a remainder of one. */
    public static Modulo11Scheme bradesco() {
        return new Modulo11Scheme("Bradesco", 7, 2, 7, "P", "0");
    }

    /** Banco do Brasil: eight digits, weights two to nine, X for a remainder of one. */
    public static Modulo11Scheme bancoDoBrasil() {
        return new Modulo11Scheme("Banco do Brasil", 8, 2, 9, "X", "0");
    }

    @Override
    public String institution() {
        return institution;
    }

    @Override
    public String compute(String branch, String account) {
        if (account.length() > accountLength) {
            throw new IllegalArgumentException(
                    institution + " accounts are " + accountLength + " digits: " + account);
        }
        String digits = "0".repeat(accountLength - account.length()) + account;

        int sum = 0;
        int weight = firstWeight;
        for (int i = digits.length() - 1; i >= 0; i--) {
            sum += (digits.charAt(i) - '0') * weight;
            weight = weight == lastWeight ? firstWeight : weight + 1;
        }

        int remainder = 11 - (sum % 11);
        if (remainder == 10) {
            return whenRemainderIsOne;
        }
        if (remainder == 11) {
            return whenRemainderIsZero;
        }
        return String.valueOf(remainder);
    }
}
