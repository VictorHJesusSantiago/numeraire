package com.numeraire.boleto;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Where a boleto can be paid, which is not the same question as whether it can be paid.
 *
 * <p>A customer holding a boleto assumes any bank will take it. That is true only within a window,
 * and outside it the boleto is payable at the issuing bank alone -- which for someone who banks
 * elsewhere means going to a branch of a bank they have no relationship with, or not paying.
 *
 * <p>The rules, and the reason for each:
 *
 * <ul>
 *   <li><b>Registered, before the due date and for 30 days after</b> -- payable anywhere. The
 *       registry is online, any bank can ask whether the boleto exists and what is owed, and the
 *       answer is authoritative.
 *   <li><b>Registered, past that window</b> -- the issuing bank only. The interbank settlement
 *       arrangement for a boleto has a life, and past it the paying bank has no route to settle
 *       with the beneficiary's bank.
 *   <li><b>Unregistered -- a boleto de proposta</b> -- the issuing bank only, always. There is no
 *       registry to ask, so no other bank can know the amount is right or the boleto real. This is
 *       the category that made barcode-rewriting fraud possible, and it is why registration became
 *       mandatory.
 * </ul>
 *
 * <p>The distinction matters to a customer at the moment they try to pay, and a system that says
 * only "this boleto is valid" leaves them at a counter being told something different.
 */
public record Payability(Where where, String reason) {

    /** How long after the due date a registered boleto stays payable at any bank. */
    public static final int ANY_BANK_DAYS_AFTER_DUE = 30;

    /** After this, it is not payable at all and the beneficiary must issue a new one. */
    public static final int PAYABLE_AT_ALL_DAYS_AFTER_DUE = 60;

    public enum Where {
        /** Any bank, any channel. */
        ANY_BANK,
        /** The bank that issued it, and nowhere else. */
        ISSUING_BANK_ONLY,
        /** Nowhere: the beneficiary has to issue a new one. */
        NOWHERE
    }

    public Payability {
        Objects.requireNonNull(where, "where");
        Objects.requireNonNull(reason, "reason");
    }

    public boolean isPayableAnywhere() {
        return where == Where.ANY_BANK;
    }

    public boolean isPayable() {
        return where != Where.NOWHERE;
    }

    /**
     * Where a boleto can be paid on a given day.
     *
     * @param registered whether the issuing bank registered it with the clearing
     * @param dueDate the boleto's own due date
     * @param on the day the customer is trying to pay
     */
    public static Payability of(boolean registered, LocalDate dueDate, LocalDate on) {
        long daysAfterDue = ChronoUnit.DAYS.between(dueDate, on);

        if (!registered) {
            // No registry to ask, so no other bank can know the amount is right or the boleto real.
            // This is the category that made barcode-rewriting fraud possible.
            return new Payability(Where.ISSUING_BANK_ONLY,
                    "a boleto de proposta is not registered, so no other bank can verify it");
        }
        if (daysAfterDue > PAYABLE_AT_ALL_DAYS_AFTER_DUE) {
            return new Payability(Where.NOWHERE,
                    "more than " + PAYABLE_AT_ALL_DAYS_AFTER_DUE
                            + " days past due; the beneficiary must issue a new one");
        }
        if (daysAfterDue > ANY_BANK_DAYS_AFTER_DUE) {
            // The interbank settlement arrangement has a life, and past it the paying bank has no
            // route to settle with the beneficiary's bank.
            return new Payability(Where.ISSUING_BANK_ONLY,
                    "more than " + ANY_BANK_DAYS_AFTER_DUE + " days past due; the interbank"
                            + " settlement window for this boleto has closed");
        }
        return new Payability(Where.ANY_BANK, "registered and within the settlement window");
    }

    /** Where this registration's boleto can be paid on a given day. */
    public static Payability of(Registration registration, LocalDate on) {
        if (registration.status() == Registration.Status.PAID) {
            return new Payability(Where.NOWHERE, "already paid");
        }
        if (registration.status() == Registration.Status.CANCELLED) {
            return new Payability(Where.NOWHERE, "cancelled by the beneficiary");
        }
        return of(true, registration.dueDate(), on);
    }

    /** What a customer is told, in Portuguese. */
    public String customerMessage() {
        return switch (where) {
            case ANY_BANK -> "Pague em qualquer banco ou aplicativo.";
            case ISSUING_BANK_ONLY ->
                    "Este boleto so pode ser pago no banco emissor. Procure o beneficiario "
                            + "para uma segunda via se voce nao for correntista dele.";
            case NOWHERE ->
                    "Este boleto nao pode mais ser pago. Peca uma segunda via ao beneficiario.";
        };
    }

    @Override
    public String toString() {
        return where + ": " + reason;
    }
}
