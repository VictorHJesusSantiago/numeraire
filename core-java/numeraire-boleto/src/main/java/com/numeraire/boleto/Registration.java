package com.numeraire.boleto;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A registered boleto: one the issuing bank knows about before anyone pays it.
 *
 * <p>Registration became mandatory in 2018 and the reason is a specific fraud. An unregistered
 * boleto was a barcode and nothing else -- the paying bank read the amount and the beneficiary from
 * the code itself, sent the money, and the issuing bank first learned of it when the funds arrived.
 * Anyone who could produce a valid barcode could be paid, and the standard attack was malware that
 * rewrote the barcode in a legitimate invoice on its way to the customer.
 *
 * <p>With registration the paying bank asks the issuer whether the boleto exists and what it is
 * for, and a rewritten barcode matches nothing. That single change closed the largest consumer
 * fraud channel in Brazil.
 *
 * <p>The registry is therefore the authority, not the barcode. Everything here follows from that:
 *
 * <ul>
 *   <li><b>The amount in the registry wins over the amount in the code.</b> They should agree, and
 *       when they do not it is the code that was tampered with.
 *   <li><b>A boleto is paid once.</b> The registry is where that is enforced, because two paying
 *       banks reading the same barcode have no other way to know.
 *   <li><b>A cancelled boleto cannot be paid</b>, which is only possible because the registry
 *       exists to be asked.
 * </ul>
 */
public final class Registration {

    private final String ourNumber;
    private final Barcode barcode;
    private final Money registeredAmount;
    private final LocalDate dueDate;
    private final String payerDocument;
    private final String payerName;
    private final boolean acceptsPartial;
    private final Money minimumAcceptable;
    private final Money maximumAcceptable;

    private Status status = Status.REGISTERED;
    private LocalDate paidOn;
    private Money paidAmount;
    private final List<String> history = new ArrayList<>();

    public enum Status {
        /** Known to the issuer and payable. */
        REGISTERED,
        /** Paid. */
        PAID,
        /** Withdrawn by the beneficiary. */
        CANCELLED,
        /** Past the date after which the issuer will not accept it. */
        EXPIRED
    }

    private Registration(Builder builder) {
        this.ourNumber = builder.ourNumber;
        this.barcode = builder.barcode;
        this.registeredAmount = builder.amount;
        this.dueDate = builder.dueDate;
        this.payerDocument = builder.payerDocument;
        this.payerName = builder.payerName;
        this.acceptsPartial = builder.acceptsPartial;
        this.minimumAcceptable = builder.minimumAcceptable;
        this.maximumAcceptable = builder.maximumAcceptable;
        history.add("registered " + registeredAmount + " due " + dueDate);
    }

    public static Builder of(String ourNumber, Barcode barcode, LocalDate dueDate) {
        return new Builder(ourNumber, barcode, dueDate);
    }

    public static final class Builder {

        private final String ourNumber;
        private final Barcode barcode;
        private final LocalDate dueDate;
        private Money amount;
        private String payerDocument;
        private String payerName;
        private boolean acceptsPartial;
        private Money minimumAcceptable;
        private Money maximumAcceptable;

        private Builder(String ourNumber, Barcode barcode, LocalDate dueDate) {
            this.ourNumber = Objects.requireNonNull(ourNumber, "ourNumber");
            this.barcode = Objects.requireNonNull(barcode, "barcode");
            this.dueDate = Objects.requireNonNull(dueDate, "dueDate");
            this.amount = barcode.amount();
        }

        /** The registered amount, when it is not simply the one in the barcode. */
        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder payer(String document, String name) {
            this.payerDocument = document;
            this.payerName = name;
            return this;
        }

        /**
         * Allows payment of a different amount, within a range.
         *
         * <p>Used for charges with interest or a discount, where the amount depends on the day. The
         * range is registered so the paying bank can check it -- without one, "any amount" is the
         * same as no registered amount at all.
         */
        public Builder acceptingBetween(Money minimum, Money maximum) {
            if (minimum.isGreaterThan(maximum)) {
                throw new IllegalArgumentException("an empty acceptance range");
            }
            this.acceptsPartial = true;
            this.minimumAcceptable = minimum;
            this.maximumAcceptable = maximum;
            return this;
        }

        public Registration register() {
            return new Registration(this);
        }
    }

    // ------------------------------------------------------------------ the check

    /** Why a payment attempt was refused. */
    public enum Refusal {
        ALREADY_PAID,
        CANCELLED,
        EXPIRED,
        /** The amount in the barcode does not match the registry. */
        AMOUNT_MISMATCH,
        AMOUNT_OUT_OF_RANGE
    }

    /** What the registry says about a payment attempt. */
    public record Answer(boolean payable, Refusal refusal, Money amountDue) {

        public boolean isRefused() {
            return !payable;
        }
    }

    /**
     * Whether this boleto may be paid, for how much, on this day.
     *
     * <p>The question a paying bank asks before sending money, and the whole reason registration
     * exists.
     */
    public Answer mayPay(Money offered, LocalDate on) {
        if (status == Status.PAID) {
            // Two paying banks reading the same barcode have no other way to know.
            return new Answer(false, Refusal.ALREADY_PAID, paidAmount);
        }
        if (status == Status.CANCELLED) {
            return new Answer(false, Refusal.CANCELLED, registeredAmount);
        }
        if (status == Status.EXPIRED || on.isAfter(dueDate.plusDays(60))) {
            return new Answer(false, Refusal.EXPIRED, registeredAmount);
        }

        if (acceptsPartial) {
            if (offered.isLessThan(minimumAcceptable) || offered.isGreaterThan(maximumAcceptable)) {
                return new Answer(false, Refusal.AMOUNT_OUT_OF_RANGE, registeredAmount);
            }
            return new Answer(true, null, offered);
        }

        if (!offered.equals(registeredAmount)) {
            // The registry wins. They should agree, and when they do not it is the code that was
            // tampered with.
            return new Answer(false, Refusal.AMOUNT_MISMATCH, registeredAmount);
        }
        return new Answer(true, null, registeredAmount);
    }

    /**
     * Whether the barcode agrees with what was registered.
     *
     * <p>The check that catches a rewritten barcode. Malware that alters an invoice on its way to a
     * customer changes the code and cannot change the registry.
     */
    public boolean barcodeMatchesRegistry() {
        return barcode.amount().equals(registeredAmount);
    }

    public void pay(Money amount, LocalDate on) {
        Answer answer = mayPay(amount, on);
        if (answer.isRefused()) {
            throw new IllegalStateException("this boleto cannot be paid: " + answer.refusal());
        }
        this.status = Status.PAID;
        this.paidOn = on;
        this.paidAmount = amount;
        history.add(on + " paid " + amount);
    }

    public void cancel(LocalDate on, String reason) {
        if (status == Status.PAID) {
            throw new IllegalStateException("a paid boleto cannot be cancelled");
        }
        this.status = Status.CANCELLED;
        history.add(on + " cancelled: " + reason);
    }

    public void expire(LocalDate on) {
        if (status != Status.REGISTERED) {
            throw new IllegalStateException("this boleto is " + status);
        }
        this.status = Status.EXPIRED;
        history.add(on + " expired");
    }

    // ------------------------------------------------------------------ reading

    public String ourNumber() {
        return ourNumber;
    }

    public Barcode barcode() {
        return barcode;
    }

    public Money registeredAmount() {
        return registeredAmount;
    }

    public LocalDate dueDate() {
        return dueDate;
    }

    public Status status() {
        return status;
    }

    public Optional<LocalDate> paidOn() {
        return Optional.ofNullable(paidOn);
    }

    public Optional<Money> paidAmount() {
        return Optional.ofNullable(paidAmount);
    }

    public Optional<String> payerName() {
        return Optional.ofNullable(payerName);
    }

    public Optional<String> payerDocument() {
        return Optional.ofNullable(payerDocument);
    }

    public List<String> history() {
        return List.copyOf(history);
    }

    @Override
    public String toString() {
        return "Registration[" + ourNumber + " " + registeredAmount + " due " + dueDate
                + ", " + status + "]";
    }
}
