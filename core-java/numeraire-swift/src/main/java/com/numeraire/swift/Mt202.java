package com.numeraire.swift;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * MT202: a transfer between financial institutions, with no customer on either end.
 *
 * <p>The distinction from the MT103 is not a technicality. An MT103 moves a customer's money and
 * carries the customer's name, address and document; an MT202 moves a bank's own money and carries
 * neither. Sending a customer payment as an MT202 hides the originator from every institution in
 * the chain, which is why doing it deliberately -- the "MT202 cover payment" abuse -- was one of the
 * findings that led to the cover-payment rules being rewritten in 2009.
 *
 * <p>The <b>cover payment</b> is the legitimate version and it is what field 21 is for. A customer
 * payment can travel by two routes at once: the MT103 goes directly to the beneficiary's bank
 * carrying the customer details, while an MT202 COV moves the actual funds through the
 * correspondents. The two are tied together by the related reference, and the beneficiary's bank
 * must not release funds until both have arrived.
 *
 * <p>This class marks a cover payment explicitly, because the difference decides what a screening
 * system must look at: a plain MT202 has no customer to screen, and an MT202 COV has the underlying
 * customer details in sequence B and must be screened against them.
 */
public record Mt202(MtMessage message) {

    public Mt202 {
        Objects.requireNonNull(message, "message");
        if (!"202".equals(message.messageType())) {
            throw new IllegalArgumentException(
                    "not an MT202: the application header says " + message.messageType());
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String senderBic;
        private String receiverBic;
        private String reference;
        private String relatedReference;
        private LocalDate valueDate;
        private Money amount;
        private String orderingInstitution;
        private String intermediary;
        private String accountWithInstitution;
        private String beneficiaryInstitution;
        private boolean coverPayment;
        private String underlyingCustomer;
        private String underlyingBeneficiary;
        private char priority = 'N';

        public Builder from(String senderBic) {
            this.senderBic = senderBic;
            return this;
        }

        public Builder to(String receiverBic) {
            this.receiverBic = receiverBic;
            return this;
        }

        public Builder reference(String reference) {
            if (reference.length() > 16) {
                throw new IllegalArgumentException("field 20 holds sixteen characters: " + reference);
            }
            this.reference = reference;
            return this;
        }

        /**
         * Field 21, the related reference.
         *
         * <p>On a cover payment this is the MT103's own reference, and it is the only thing tying
         * the funds to the instruction. A cover payment without it arrives as money the receiving
         * bank cannot match to anything, and it sits in a suspense account until someone
         * telephones.
         */
        public Builder relatedReference(String relatedReference) {
            if (relatedReference.length() > 16) {
                throw new IllegalArgumentException("field 21 holds sixteen characters");
            }
            this.relatedReference = relatedReference;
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

        /** Field 52A: the institution whose money this is, when it is not the sender's. */
        public Builder orderingInstitution(String bic) {
            this.orderingInstitution = bic;
            return this;
        }

        /** Field 56A: a bank in the middle of the chain. */
        public Builder intermediary(String bic) {
            this.intermediary = bic;
            return this;
        }

        /** Field 57A: the bank holding the beneficiary institution's account. */
        public Builder accountWithInstitution(String bic) {
            this.accountWithInstitution = bic;
            return this;
        }

        /** Field 58A: the institution being paid. */
        public Builder beneficiaryInstitution(String bic) {
            this.beneficiaryInstitution = bic;
            return this;
        }

        /**
         * Marks this as the cover for a customer payment, and carries the underlying parties.
         *
         * <p>Both are required. A cover payment that omits them is exactly the message the 2009
         * rules were written to stop: funds moving through correspondents with the customer
         * invisible to every bank in the chain.
         */
        public Builder cover(String underlyingCustomer, String underlyingBeneficiary) {
            this.coverPayment = true;
            this.underlyingCustomer = Objects.requireNonNull(underlyingCustomer, "underlyingCustomer");
            this.underlyingBeneficiary =
                    Objects.requireNonNull(underlyingBeneficiary, "underlyingBeneficiary");
            return this;
        }

        public Builder urgent() {
            this.priority = 'U';
            return this;
        }

        public Mt202 build() {
            Objects.requireNonNull(senderBic, "senderBic");
            Objects.requireNonNull(receiverBic, "receiverBic");
            Objects.requireNonNull(reference, "reference");
            Objects.requireNonNull(valueDate, "valueDate");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(beneficiaryInstitution, "beneficiaryInstitution");

            if (coverPayment && relatedReference == null) {
                throw new IllegalArgumentException(
                        "a cover payment must carry the underlying instruction's reference in "
                                + "field 21; without it the funds arrive matched to nothing");
            }

            MtMessage message = MtMessage.create(senderBic, receiverBic, "202", priority)
                    .field("20", reference)
                    .field("21", relatedReference == null ? "NONREF" : relatedReference)
                    .field("32A", SwiftAmount.formatValueDateAmount(valueDate, amount));

            if (orderingInstitution != null) {
                message.field("52A", orderingInstitution);
            }
            if (intermediary != null) {
                message.field("56A", intermediary);
            }
            if (accountWithInstitution != null) {
                message.field("57A", accountWithInstitution);
            }
            message.field("58A", beneficiaryInstitution);

            if (coverPayment) {
                // Sequence B: the customer details the plain MT202 has no place for.
                message.field("50K", underlyingCustomer);
                message.field("59", underlyingBeneficiary);
            }
            return new Mt202(message);
        }
    }

    // ------------------------------------------------------------------ reading

    public static Mt202 parse(String raw) {
        return new Mt202(MtMessage.parse(raw));
    }

    public String reference() {
        return message.requireField("20");
    }

    /** Field 21. NONREF when the payment relates to nothing. */
    public String relatedReference() {
        return message.field("21").orElse("NONREF");
    }

    public LocalDate valueDate() {
        return SwiftAmount.parseValueDateAmount(message.requireField("32A")).valueDate();
    }

    public Money amount() {
        return SwiftAmount.parseValueDateAmount(message.requireField("32A")).amount();
    }

    public String beneficiaryInstitution() {
        return message.requireField("58A");
    }

    public Optional<String> orderingInstitution() {
        return message.field("52A");
    }

    public Optional<String> intermediary() {
        return message.field("56A");
    }

    /** Whether this carries the underlying customer details of a payment moving separately. */
    public boolean isCoverPayment() {
        return message.has("50K") && message.has("59");
    }

    public Optional<String> underlyingCustomer() {
        return message.field("50K");
    }

    public Optional<String> underlyingBeneficiary() {
        return message.field("59");
    }

    /**
     * The names a screening system must check.
     *
     * <p>A plain MT202 has only institutions; a cover payment has the underlying customer and
     * beneficiary as well, and screening only the institutions on one is the gap the cover-payment
     * rules exist to close.
     */
    public java.util.List<String> namesToScreen() {
        java.util.List<String> names = new java.util.ArrayList<>();
        orderingInstitution().ifPresent(names::add);
        intermediary().ifPresent(names::add);
        message.field("57A").ifPresent(names::add);
        names.add(beneficiaryInstitution());
        underlyingCustomer().ifPresent(names::add);
        underlyingBeneficiary().ifPresent(names::add);
        return names;
    }

    public String render() {
        return message.render();
    }

    @Override
    public String toString() {
        return "MT202" + (isCoverPayment() ? " COV" : "") + " " + reference()
                + " " + amount() + " value " + valueDate();
    }
}
