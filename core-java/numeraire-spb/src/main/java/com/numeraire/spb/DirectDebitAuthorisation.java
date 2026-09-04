package com.numeraire.spb;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Débito automático: the Brazilian direct debit, and the one structural difference from SEPA.
 *
 * <p><b>The authorisation lives at the payer's bank, not at the biller.</b> In SEPA the creditor
 * holds the mandate and the debtor's bank generally has never seen it, which is why the scheme
 * needs an eight-week unconditional refund -- the debtor's protection has to sit downstream because
 * nothing upstream checked. In Brazil the customer authorises at their own bank, the bank holds the
 * authorisation, and a collection arriving without one is simply refused before any money moves.
 *
 * <p>That single difference removes the need for a general refund right, and it is why Brazilian
 * direct debit has no equivalent of the SEPA refund window. The protection is prevention rather
 * than reversal.
 *
 * <p>It also means the limits are the customer's to set and the bank's to enforce. A per-charge
 * ceiling is not a courtesy: it is what stops a biller with a broken meter reading from taking a
 * year's electricity in one debit, which happens.
 */
public final class DirectDebitAuthorisation {

    private final String id;
    private final String billerId;
    private final String billerName;
    private final String customerReference;
    private final LocalDate authorisedOn;
    private final Money perChargeLimit;
    private final boolean requiresApprovalEachTime;

    private Status status = Status.ACTIVE;
    private LocalDate cancelledOn;
    private final List<Charge> charges = new ArrayList<>();

    public enum Status {
        ACTIVE,
        /** Suspended by the customer, without cancelling. */
        SUSPENDED,
        CANCELLED
    }

    /** One collection under the authorisation. */
    public record Charge(
            String reference, Money amount, LocalDate dueDate, Outcome outcome, String detail) {
    }

    public enum Outcome {
        PAID,
        /** Above the customer's own ceiling. */
        REFUSED_LIMIT,
        /** The authorisation was not active. */
        REFUSED_NOT_AUTHORISED,
        /** The account could not cover it. */
        REFUSED_INSUFFICIENT_FUNDS,
        /** Held for the customer to approve, under an opt-in authorisation. */
        AWAITING_APPROVAL
    }

    private DirectDebitAuthorisation(Builder builder) {
        this.id = builder.id;
        this.billerId = builder.billerId;
        this.billerName = builder.billerName;
        this.customerReference = builder.customerReference;
        this.authorisedOn = builder.authorisedOn;
        this.perChargeLimit = builder.perChargeLimit;
        this.requiresApprovalEachTime = builder.requiresApprovalEachTime;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String id;
        private String billerId;
        private String billerName;
        private String customerReference;
        private LocalDate authorisedOn;
        private Money perChargeLimit;
        private boolean requiresApprovalEachTime;

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder biller(String billerId, String billerName) {
            this.billerId = billerId;
            this.billerName = billerName;
            return this;
        }

        /** The identifier the biller knows the customer by -- the electricity account number. */
        public Builder customerReference(String customerReference) {
            this.customerReference = customerReference;
            return this;
        }

        public Builder authorisedOn(LocalDate authorisedOn) {
            this.authorisedOn = authorisedOn;
            return this;
        }

        /**
         * The most the biller may take in one charge.
         *
         * <p>Not a courtesy. It is what stops a biller with a broken meter reading from taking a
         * year's electricity in one debit, which happens.
         */
        public Builder limitPerCharge(Money limit) {
            this.perChargeLimit = limit;
            return this;
        }

        /** Every charge is held for the customer to approve rather than paid automatically. */
        public Builder approvedEachTime() {
            this.requiresApprovalEachTime = true;
            return this;
        }

        public DirectDebitAuthorisation build() {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(billerId, "billerId");
            Objects.requireNonNull(authorisedOn, "authorisedOn");
            return new DirectDebitAuthorisation(this);
        }
    }

    /**
     * Presents a charge.
     *
     * <p>Refused before any money moves when the authorisation does not cover it. That is the whole
     * difference from a scheme where the mandate sits with the creditor: there, the money moves and
     * the customer reverses it afterwards.
     */
    public Charge present(String reference, Money amount, LocalDate dueDate, Money availableBalance) {
        Charge charge;

        if (status != Status.ACTIVE) {
            charge = new Charge(reference, amount, dueDate, Outcome.REFUSED_NOT_AUTHORISED,
                    "the authorisation is " + status);
        } else if (perChargeLimit != null && amount.isGreaterThan(perChargeLimit)) {
            charge = new Charge(reference, amount, dueDate, Outcome.REFUSED_LIMIT,
                    "above the customer's limit of " + perChargeLimit);
        } else if (requiresApprovalEachTime) {
            charge = new Charge(reference, amount, dueDate, Outcome.AWAITING_APPROVAL,
                    "held for the customer to approve");
        } else if (availableBalance.isLessThan(amount)) {
            charge = new Charge(reference, amount, dueDate, Outcome.REFUSED_INSUFFICIENT_FUNDS,
                    "available balance is " + availableBalance);
        } else {
            charge = new Charge(reference, amount, dueDate, Outcome.PAID, null);
        }

        charges.add(charge);
        return charge;
    }

    /** The customer approves a held charge. */
    public Charge approve(String reference, Money availableBalance) {
        for (int i = 0; i < charges.size(); i++) {
            Charge held = charges.get(i);
            if (!held.reference().equals(reference)
                    || held.outcome() != Outcome.AWAITING_APPROVAL) {
                continue;
            }
            Charge settled = availableBalance.isLessThan(held.amount())
                    ? new Charge(reference, held.amount(), held.dueDate(),
                            Outcome.REFUSED_INSUFFICIENT_FUNDS, "available balance is "
                            + availableBalance)
                    : new Charge(reference, held.amount(), held.dueDate(), Outcome.PAID, null);
            charges.set(i, settled);
            return settled;
        }
        throw new IllegalArgumentException("no charge awaiting approval under " + reference);
    }

    /** The customer pauses collections without ending the authorisation. */
    public void suspend() {
        if (status == Status.CANCELLED) {
            throw new IllegalStateException("a cancelled authorisation cannot be suspended");
        }
        this.status = Status.SUSPENDED;
    }

    public void resume() {
        if (status != Status.SUSPENDED) {
            throw new IllegalStateException("this authorisation is " + status);
        }
        this.status = Status.ACTIVE;
    }

    /**
     * The customer ends it, at their own bank.
     *
     * <p>Immediately effective, and it does not require the biller's agreement or even its
     * knowledge. A customer who cancels at the bank has cancelled -- which is the practical
     * consequence of the authorisation living there.
     */
    public void cancel(LocalDate on) {
        this.status = Status.CANCELLED;
        this.cancelledOn = on;
    }

    // ------------------------------------------------------------------ reading

    public String id() {
        return id;
    }

    public String billerId() {
        return billerId;
    }

    public Optional<String> billerName() {
        return Optional.ofNullable(billerName);
    }

    public Optional<String> customerReference() {
        return Optional.ofNullable(customerReference);
    }

    public Status status() {
        return status;
    }

    public Optional<Money> perChargeLimit() {
        return Optional.ofNullable(perChargeLimit);
    }

    public boolean requiresApprovalEachTime() {
        return requiresApprovalEachTime;
    }

    public Optional<LocalDate> cancelledOn() {
        return Optional.ofNullable(cancelledOn);
    }

    public List<Charge> charges() {
        return List.copyOf(charges);
    }

    public List<Charge> awaitingApproval() {
        return charges.stream()
                .filter(charge -> charge.outcome() == Outcome.AWAITING_APPROVAL)
                .toList();
    }

    /**
     * Whether the customer ever needs a refund right.
     *
     * <p>They do not, and that is the point: nothing was taken that the bank had not already
     * checked against an authorisation the customer gave it directly.
     */
    public boolean requiresDownstreamRefundRight() {
        return false;
    }

    @Override
    public String toString() {
        return "DirectDebitAuthorisation[" + id + " " + billerName + " " + status
                + (perChargeLimit == null ? "" : ", limit " + perChargeLimit) + "]";
    }
}
