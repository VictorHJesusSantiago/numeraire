package com.numeraire.cards;

/**
 * The card network a PAN belongs to, worked out from its leading digits and its length.
 *
 * <p>Detection matters because the scheme decides where the message is routed, what interchange
 * applies, and how many digits the security code has. Getting it wrong routes an authorisation to a
 * network that has never heard of the card.
 *
 * <p>The order of the checks is load-bearing. Elo and Hipercard issue ranges inside what looks like
 * Visa and Mastercard space, so a naive "starts with 4 means Visa" claims cards that are not Visa's
 * -- which is exactly the bug that sends a domestic Elo transaction to Visa and has it declined.
 * The Brazilian schemes are therefore tested first.
 */
public enum CardScheme {

    VISA("Visa", 3),
    MASTERCARD("Mastercard", 3),
    AMERICAN_EXPRESS("American Express", 4),
    ELO("Elo", 3),
    HIPERCARD("Hipercard", 3),
    DINERS_CLUB("Diners Club", 3),
    DISCOVER("Discover", 3),
    JCB("JCB", 3),
    UNIONPAY("UnionPay", 3),
    UNKNOWN("unknown", 3);

    private final String displayName;
    private final int securityCodeLength;

    CardScheme(String displayName, int securityCodeLength) {
        this.displayName = displayName;
        this.securityCodeLength = securityCodeLength;
    }

    public String displayName() {
        return displayName;
    }

    /** Three digits for everyone except American Express, whose code is four. */
    public int securityCodeLength() {
        return securityCodeLength;
    }

    /** Whether the scheme is a domestic Brazilian one. */
    public boolean isDomesticBrazilian() {
        return this == ELO || this == HIPERCARD;
    }

    /** Works out the scheme, with the Brazilian ranges checked before the global ones. */
    public static CardScheme of(Pan pan) {
        String digits = pan.value();
        int length = digits.length();

        if (isElo(digits)) {
            return ELO;
        }
        if (digits.startsWith("606282") || digits.startsWith("3841")) {
            return HIPERCARD;
        }
        if (digits.charAt(0) == '4' && (length == 13 || length == 16 || length == 19)) {
            return VISA;
        }
        if (length == 16 && (between(digits, 4, "5100", "5599") || between(digits, 6, "222100", "272099"))) {
            return MASTERCARD;
        }
        if (length == 15 && (digits.startsWith("34") || digits.startsWith("37"))) {
            return AMERICAN_EXPRESS;
        }
        if (length == 14 && (between(digits, 3, "300", "305") || digits.startsWith("36")
                || digits.startsWith("38"))) {
            return DINERS_CLUB;
        }
        if (length == 16 && (digits.startsWith("6011") || between(digits, 6, "622126", "622925")
                || between(digits, 3, "644", "649") || digits.startsWith("65"))) {
            return DISCOVER;
        }
        if (length >= 16 && between(digits, 4, "3528", "3589")) {
            return JCB;
        }
        if (digits.startsWith("62") || digits.startsWith("81")) {
            return UNIONPAY;
        }
        return UNKNOWN;
    }

    /**
     * Elo's ranges, which sit inside Visa and Mastercard space and must be tested first.
     *
     * <p>The list is a subset of the published table. An Elo card outside it is read as Visa or
     * Mastercard, which is the honest failure mode for a table that cannot be exhaustive -- and the
     * reason routing in a real issuer comes from a maintained BIN file rather than from code.
     */
    private static boolean isElo(String digits) {
        String[] prefixes = {
            "401178", "401179", "431274", "438935", "451416", "457393", "457631", "457632",
            "504175", "627780", "636297", "636368", "650031", "650033", "650035", "650405",
            "650485", "650538", "650541", "650598", "650700", "650720", "650901", "651652",
            "651679", "655000", "655021", "655058"
        };
        for (String prefix : prefixes) {
            if (digits.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean between(String digits, int length, String low, String high) {
        if (digits.length() < length) {
            return false;
        }
        String prefix = digits.substring(0, length);
        return prefix.compareTo(low) >= 0 && prefix.compareTo(high) <= 0;
    }
}
