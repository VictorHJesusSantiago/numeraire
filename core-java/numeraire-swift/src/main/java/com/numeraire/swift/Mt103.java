package com.numeraire.swift;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * MT103: a single customer credit transfer. The workhorse of cross-border payments.
 *
 * <p>The fields that carry the money and the meaning:
 *
 * <pre>
 *   :20:   the sender's own reference, unique to it
 *   :23B:  the operation code -- CRED for an ordinary transfer
 *   :32A:  the value date, the currency and the amount
 *   :50K:  who is paying
 *   :57A:  the bank holding the beneficiary's account
 *   :59:   who is being paid, account first
 *   :70:   what it is for, which the beneficiary actually reads
 *   :71A:  who pays the charges
 * </pre>
 *
 * <p><b>Field 71A decides who absorbs the correspondent fees</b>, and it is the field customers
 * complain about. OUR means the sender pays them all and the beneficiary receives the full amount;
 * BEN means they come out of the payment, so the beneficiary gets less than the figure in field
 * 32A; SHA splits them. A payment sent SHA when the invoice expected OUR arrives short, the invoice
 * is not settled, and someone has to work out why forty dollars are missing from a chain of three
 * banks.
 */
public record Mt103(MtMessage message) {

    public Mt103 {
        Objects.requireNonNull(message, "message");
        if (!"103".equals(message.messageType())) {
            throw new IllegalArgumentException(
                    "not an MT103: the application header says " + message.messageType());
        }
    }

    /** Who pays the correspondent charges. */
    public enum Charges {
        /** The sender pays everything; the beneficiary receives the full amount. */
        OUR,
        /** The charges come out of the payment; the beneficiary receives less. */
        BEN,
        /** Shared: the sender pays its own bank, the beneficiary pays the rest. */
        SHA;

        public static Charges of(String code) {
            return valueOf(code.trim().toUpperCase());
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String senderBic;
        private String receiverBic;
        private String reference;
        private LocalDate valueDate;
        private Money amount;
        private String orderingCustomer;
        private String beneficiary;
        private String beneficiaryBank;
        private String remittanceInformation;
        private Charges charges = Charges.SHA;
        private char priority = 'N';

        public Builder from(String senderBic) {
            this.senderBic = senderBic;
            return this;
        }

        public Builder to(String receiverBic) {
            this.receiverBic = receiverBic;
            return this;
        }

        /** The sender's reference. Sixteen characters, and it must not start or end with a slash. */
        public Builder reference(String reference) {
            if (reference.length() > 16) {
                throw new IllegalArgumentException(
                        "field 20 holds sixteen characters: " + reference);
            }
            if (reference.startsWith("/") || reference.endsWith("/") || reference.contains("//")) {
                // The slash rules are real and are enforced by the network: a reference breaking
                // them is rejected rather than truncated.
                throw new IllegalArgumentException(
                        "field 20 may not begin or end with a slash, nor contain a double slash: "
                                + reference);
            }
            this.reference = reference;
            return this;
        }

        public Builder valueDate(LocalDate valueDate) {
            this.valueDate = valueDate;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder orderingCustomer(String details) {
            this.orderingCustomer = details;
            return this;
        }

        public Builder beneficiary(String details) {
            this.beneficiary = details;
            return this;
        }

        public Builder beneficiaryBank(String bic) {
            this.beneficiaryBank = bic;
            return this;
        }

        public Builder remittanceInformation(String text) {
            this.remittanceInformation = text;
            return this;
        }

        public Builder charges(Charges charges) {
            this.charges = charges;
            return this;
        }

        public Builder urgent() {
            this.priority = 'U';
            return this;
        }

        public Mt103 build() {
            Objects.requireNonNull(senderBic, "senderBic");
            Objects.requireNonNull(receiverBic, "receiverBic");
            Objects.requireNonNull(reference, "reference");
            Objects.requireNonNull(valueDate, "valueDate");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(beneficiary, "beneficiary");

            MtMessage message = MtMessage.create(senderBic, receiverBic, "103", priority)
                    .field("20", reference)
                    .field("23B", "CRED")
                    .field("32A", SwiftAmount.formatValueDateAmount(valueDate, amount));

            if (orderingCustomer != null) {
                message.field("50K", orderingCustomer);
            }
            if (beneficiaryBank != null) {
                message.field("57A", beneficiaryBank);
            }
            message.field("59", beneficiary);
            if (remittanceInformation != null) {
                message.field("70", remittanceInformation);
            }
            message.field("71A", charges.name());

            return new Mt103(message);
        }
    }

    // ------------------------------------------------------------------ reading

    public static Mt103 parse(String raw) {
        return new Mt103(MtMessage.parse(raw));
    }

    public String reference() {
        return message.requireField("20");
    }

    public LocalDate valueDate() {
        return SwiftAmount.parseValueDateAmount(message.requireField("32A")).valueDate();
    }

    public Money amount() {
        return SwiftAmount.parseValueDateAmount(message.requireField("32A")).amount();
    }

    public Charges charges() {
        return message.field("71A").map(Charges::of).orElse(Charges.SHA);
    }

    public String beneficiary() {
        return message.requireField("59");
    }

    public Optional<String> orderingCustomer() {
        return message.field("50K");
    }

    public Optional<String> remittanceInformation() {
        return message.field("70");
    }

    public Optional<String> beneficiaryBank() {
        return message.field("57A");
    }

    /**
     * Whether the beneficiary receives exactly the amount in field 32A.
     *
     * <p>Only under OUR. Under SHA or BEN the correspondents take their fees out of the payment and
     * the beneficiary gets less, which is the single most common source of "the invoice was not
     * paid in full" in cross-border trade.
     */
    public boolean beneficiaryReceivesFullAmount() {
        return charges() == Charges.OUR;
    }

    public String render() {
        return message.render();
    }

    @Override
    public String toString() {
        return "MT103 " + reference() + " " + amount() + " value " + valueDate()
                + " charges " + charges();
    }
}
