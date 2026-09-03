package com.numeraire.cards.iso8583;

import java.util.Optional;

/**
 * Field 22: how the card reached the terminal, and who is liable when it was not really there.
 *
 * <p>Three digits, and they are two separate facts glued together: the first two say how the PAN
 * was read, the third says whether the terminal can take a PIN. Reading it as one number is the
 * usual mistake — {@code 051} and {@code 050} are the same entry method with and without a keypad,
 * and they are not two unrelated codes.
 *
 * <p><b>Why this table decides money.</b> Entry mode is the field that determines whether a
 * transaction is card-present, and card-present is what moves chargeback liability from the
 * merchant to the issuer. A chip read with a PIN is the strongest position a merchant can be in. A
 * keyed-in number is the weakest: the merchant is asserting a card they never saw.
 *
 * <p><b>Fallback is the interesting case.</b> Code 80 means the terminal tried the chip, the chip
 * did not respond, and it fell back to the magnetic stripe. That is a legitimate thing for a
 * damaged card to do — and it is also exactly what a counterfeit stripe copied from a stolen chip
 * card looks like, because the fraudster has the stripe data and cannot clone the chip. So fallback
 * is card-present for the purposes of the message and <b>does not carry the chip's liability
 * shift</b>, and a terminal producing a lot of it is a terminal worth looking at.
 */
public record PosEntryMode(int panEntry, int pinCapability) {

    /** How the primary account number was read. */
    public enum PanEntry {
        /** 00 — unknown. */
        UNKNOWN(0, "Desconhecido", false),
        /** 01 — keyed in by hand. The merchant never saw a card. */
        MANUAL(1, "Digitado", false),
        /** 02 — magnetic stripe, track data unreliable. */
        MAGNETIC_STRIPE(2, "Tarja magnética", true),
        /** 03 — bar code. */
        BAR_CODE(3, "Código de barras", true),
        /** 05 — chip, read from the integrated circuit. The strongest read there is. */
        CHIP(5, "Chip", true),
        /** 07 — contactless chip. Full EMV over the air. */
        CONTACTLESS_CHIP(7, "Aproximação (chip)", true),
        /** 10 — credential on file. A stored card being reused, not a card at a terminal. */
        CREDENTIAL_ON_FILE(10, "Credencial armazenada", false),
        /** 80 — chip failed and the terminal fell back to the stripe. */
        FALLBACK_TO_STRIPE(80, "Fallback para tarja", true),
        /** 81 — electronic commerce. */
        ECOMMERCE(81, "Comércio eletrônico", false),
        /** 90 — full track read from the stripe, and it is trustworthy. */
        MAGNETIC_STRIPE_FULL(90, "Tarja magnética (trilha completa)", true),
        /** 91 — contactless magnetic stripe. */
        CONTACTLESS_STRIPE(91, "Aproximação (tarja)", true);

        private final int code;
        private final String description;
        private final boolean cardPresent;

        PanEntry(int code, String description, boolean cardPresent) {
            this.code = code;
            this.description = description;
            this.cardPresent = cardPresent;
        }

        public int code() {
            return code;
        }

        public String description() {
            return description;
        }

        /** Whether the plastic was physically at the terminal. */
        public boolean isCardPresent() {
            return cardPresent;
        }

        /**
         * Whether the read carries the EMV liability shift.
         *
         * <p>Only a real chip read does. Fallback is card-present and is deliberately excluded:
         * the fraudster who copied a stripe cannot clone the chip, so a stripe presented after a
         * chip "failure" is the shape counterfeit takes.
         */
        public boolean carriesLiabilityShift() {
            return this == CHIP || this == CONTACTLESS_CHIP;
        }

        public static Optional<PanEntry> of(int code) {
            for (PanEntry value : values()) {
                if (value.code == code) {
                    return Optional.of(value);
                }
            }
            return Optional.empty();
        }
    }

    /** Whether the terminal can accept a PIN. */
    public enum PinCapability {
        /** 0 — unknown. */
        UNKNOWN(0, "Desconhecida"),
        /** 1 — the terminal can take a PIN. */
        CAN_ACCEPT_PIN(1, "Aceita senha"),
        /** 2 — the terminal cannot. */
        CANNOT_ACCEPT_PIN(2, "Não aceita senha"),
        /** 8 — the terminal has a pad but it is out of service. */
        PIN_PAD_INOPERATIVE(8, "Pinpad inoperante");

        private final int code;
        private final String description;

        PinCapability(int code, String description) {
            this.code = code;
            this.description = description;
        }

        public int code() {
            return code;
        }

        public String description() {
            return description;
        }

        public static Optional<PinCapability> of(int code) {
            for (PinCapability value : values()) {
                if (value.code == code) {
                    return Optional.of(value);
                }
            }
            return Optional.empty();
        }
    }

    public PosEntryMode {
        if (panEntry < 0 || panEntry > 99) {
            throw new IllegalArgumentException("the PAN entry mode is two digits: " + panEntry);
        }
        if (pinCapability < 0 || pinCapability > 9) {
            throw new IllegalArgumentException("the PIN capability is one digit: " + pinCapability);
        }
    }

    /**
     * Parses the three digits as they arrive in field 22.
     *
     * <p>Two digits then one, not one number. The leading zero matters and is why this takes a
     * string: {@code 051} read as an integer is 51, which is a different entry mode entirely.
     */
    public static PosEntryMode parse(String field22) {
        if (field22 == null || field22.length() != 3) {
            throw new IllegalArgumentException(
                    "field 22 is exactly three digits and this is '" + field22 + "'");
        }
        for (int i = 0; i < 3; i++) {
            if (!Character.isDigit(field22.charAt(i))) {
                throw new IllegalArgumentException("field 22 is digits and this is '" + field22 + "'");
            }
        }
        return new PosEntryMode(
                Integer.parseInt(field22.substring(0, 2)),
                Integer.parseInt(field22.substring(2, 3)));
    }

    /** The three digits, zero-padded, as they travel. */
    public String render() {
        return String.format("%02d%d", panEntry, pinCapability);
    }

    public Optional<PanEntry> entry() {
        return PanEntry.of(panEntry);
    }

    public Optional<PinCapability> pin() {
        return PinCapability.of(pinCapability);
    }

    /**
     * Whether the card was at the terminal.
     *
     * <p>An entry mode this table does not know is treated as card-not-present, which is the
     * conservative answer: it declines to grant a liability shift on evidence it cannot read.
     */
    public boolean isCardPresent() {
        return entry().map(PanEntry::isCardPresent).orElse(false);
    }

    /** Whether this read shifts chargeback liability to the issuer. */
    public boolean carriesLiabilityShift() {
        return entry().map(PanEntry::carriesLiabilityShift).orElse(false);
    }

    /**
     * Whether the terminal fell back from chip to stripe.
     *
     * <p>Legitimate for a damaged card and the signature of a counterfeit stripe, which is why it
     * is asked about separately rather than folded into "card present".
     */
    public boolean isFallback() {
        return panEntry == PanEntry.FALLBACK_TO_STRIPE.code();
    }

    /**
     * Whether a PIN could have been entered.
     *
     * <p>A pad that exists and is broken is not a pad, which is why {@code PIN_PAD_INOPERATIVE} is
     * a separate value rather than being folded into "cannot".
     */
    public boolean canVerifyPin() {
        return pinCapability == PinCapability.CAN_ACCEPT_PIN.code();
    }

    /** A short account of the read, for an operator looking at a declined transaction. */
    public String describe() {
        String how = entry().map(PanEntry::description).orElse("Modo " + panEntry);
        String keypad = pin().map(PinCapability::description).orElse("Capacidade " + pinCapability);
        return how + ", " + keypad.toLowerCase();
    }

    @Override
    public String toString() {
        return render() + " (" + describe() + ")";
    }
}
