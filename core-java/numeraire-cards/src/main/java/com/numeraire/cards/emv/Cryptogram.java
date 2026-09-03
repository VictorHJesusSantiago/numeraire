package com.numeraire.cards.emv;

import java.util.Objects;

/**
 * The EMV application cryptogram, which is not a signature over a decision -- it <b>is</b> the
 * decision.
 *
 * <p>This is the part of EMV that surprises people. The chip does not compute a cryptogram and then
 * separately say whether it approves; the type of cryptogram it returns is the answer:
 *
 * <ul>
 *   <li><b>TC</b>, a transaction certificate -- the card approved the transaction offline, on its
 *       own, without the issuer being asked.
 *   <li><b>ARQC</b>, an authorisation request cryptogram -- the card wants the issuer consulted.
 *   <li><b>AAC</b>, an application authentication cryptogram -- the card declined.
 * </ul>
 *
 * <p>So a terminal reading only the cryptogram bytes and ignoring the type has read the signature
 * and thrown away the verdict. And a card that returns AAC has declined the transaction itself,
 * with no issuer involved and no appeal -- which is why a chip card sometimes declines at a
 * terminal that is plainly online.
 *
 * <p>The cryptogram is computed over the transaction data, so it also binds the amount, the
 * currency, the date and the terminal's own verification results. Changing any of them after the
 * fact invalidates it, which is what makes an EMV transaction non-repudiable in a way a magnetic
 * stripe never was.
 */
public record Cryptogram(Type type, String value, String applicationTransactionCounter,
        String unpredictableNumber, TerminalVerification terminalVerification) {

    /** What the chip decided. */
    public enum Type {
        /** Approved offline by the card itself. */
        TC("00", true, false),
        /** The card wants the issuer asked. */
        ARQC("80", false, true),
        /** Declined by the card. */
        AAC("00", false, false);

        private final String bits;
        private final boolean approvedOffline;
        private final boolean requiresOnline;

        Type(String bits, boolean approvedOffline, boolean requiresOnline) {
            this.bits = bits;
            this.approvedOffline = approvedOffline;
            this.requiresOnline = requiresOnline;
        }

        public String bits() {
            return bits;
        }

        /** The card approved on its own, and the issuer was never asked. */
        public boolean isApprovedOffline() {
            return approvedOffline;
        }

        /** The card wants an online authorisation. */
        public boolean requiresOnlineAuthorisation() {
            return requiresOnline;
        }

        /** The card declined, and there is no appeal at the terminal. */
        public boolean isDeclined() {
            return this == AAC;
        }
    }

    public Cryptogram {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(terminalVerification, "terminalVerification");
        if (value.length() != 16) {
            throw new IllegalArgumentException(
                    "an application cryptogram is eight bytes, sixteen hex characters: " + value);
        }
    }

    /**
     * The terminal's own findings, which the cryptogram binds.
     *
     * <p>Five bytes of flags the terminal sets during the transaction: whether the PIN was entered,
     * whether the card's certificate verified, whether the transaction exceeded a floor limit.
     * They matter because the issuer's decision depends on them and the cryptogram makes them
     * tamper-evident -- a terminal that lied about a PIN cannot make the cryptogram agree.
     */
    public record TerminalVerification(
            boolean offlineDataAuthenticationFailed,
            boolean cardholderVerificationFailed,
            boolean pinEntered,
            boolean exceededFloorLimit,
            boolean cardExpired) {

        public static TerminalVerification clean() {
            return new TerminalVerification(false, false, true, false, false);
        }

        /** Whether anything the terminal checked went wrong. */
        public boolean hasFindings() {
            return offlineDataAuthenticationFailed || cardholderVerificationFailed || cardExpired;
        }

        /**
         * The five bytes as hex, which is how the results travel in field 55.
         *
         * <p>Bit positions matter and are fixed by the specification. Writing them in a different
         * order produces results an issuer reads as a different set of findings entirely.
         */
        public String toHex() {
            int first = 0;
            if (offlineDataAuthenticationFailed) {
                first |= 0x80;
            }
            if (cardExpired) {
                first |= 0x40;
            }
            int second = 0;
            if (cardholderVerificationFailed) {
                second |= 0x80;
            }
            if (!pinEntered) {
                second |= 0x20;
            }
            int fourth = exceededFloorLimit ? 0x80 : 0;

            return String.format("%02X%02X00%02X00", first, second, fourth);
        }
    }

    /**
     * What the terminal should do, from the cryptogram alone.
     *
     * <p>The type is the decision. A terminal that reads the cryptogram bytes and ignores the type
     * has read the signature and thrown away the verdict.
     */
    public Outcome outcome() {
        return switch (type) {
            case TC -> Outcome.APPROVED_OFFLINE;
            case ARQC -> Outcome.GO_ONLINE;
            case AAC -> Outcome.DECLINED_BY_CARD;
        };
    }

    public enum Outcome {
        /** The card approved and the issuer was never asked. */
        APPROVED_OFFLINE,
        /** Ask the issuer. */
        GO_ONLINE,
        /** The card said no, and there is no appeal at the terminal. */
        DECLINED_BY_CARD
    }

    /**
     * Whether the transaction data still matches what was signed.
     *
     * <p>The cryptogram is computed over the amount, the currency, the date and the verification
     * results, so changing any of them afterwards breaks it. That binding is what makes an EMV
     * transaction non-repudiable in a way a magnetic stripe never was.
     */
    public boolean bindsTo(String transactionData, java.util.function.BiPredicate<String, String> verifier) {
        return verifier.test(transactionData, value);
    }

    @Override
    public String toString() {
        return type + " " + value + " ATC=" + applicationTransactionCounter
                + " TVR=" + terminalVerification.toHex();
    }
}
