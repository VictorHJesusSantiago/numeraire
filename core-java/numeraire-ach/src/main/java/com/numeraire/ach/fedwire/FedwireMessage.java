package com.numeraire.ach.fedwire;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A Fedwire funds transfer, and the one property that makes it a different instrument from ACH.
 *
 * <p><b>Settlement is final and immediate.</b> The Federal Reserve debits the sender's reserve
 * account and credits the receiver's, and at that instant the payment is irrevocable as a matter of
 * law -- not as a matter of the receiving bank's policy. There is no return code, no dispute
 * window, and no equivalent of ACH's sixty days. A wire sent in error is recovered by asking the
 * beneficiary to send it back, and if they decline the money is gone.
 *
 * <p>That is why wires are used for house purchases and business acquisitions, and it is why wire
 * fraud is the most profitable attack on a bank's customers: the attacker needs the money to move
 * once, and no mechanism exists to pull it back. The countermeasure is entirely front-loaded --
 * verification before sending -- because there is nothing afterwards.
 *
 * <p>The operating window is a real constraint. Fedwire opens at 21:00 Eastern on the previous
 * calendar day and closes at 19:00, with a 18:00 cut-off for customer transfers. A payment
 * instructed at 18:30 does not settle that day even though the system is open, because the
 * customer window has closed and only bank-to-bank traffic remains.
 */
public record FedwireMessage(
        String senderReference,
        TypeCode typeCode,
        String senderAba,
        String receiverAba,
        Money amount,
        LocalDate valueDate,
        String originator,
        String beneficiary,
        String beneficiaryAccount,
        String originatorToBeneficiary,
        String inputMessageAccountabilityData) {

    /** The largest a single Fedwire can be: the amount field holds twelve digits. */
    public static final long MAXIMUM_MINOR_UNITS = 999_999_999_999L;

    /** Fedwire opens the evening before. */
    public static final LocalTime OPENS = LocalTime.of(21, 0);

    /** The cut-off for customer transfers. */
    public static final LocalTime CUSTOMER_CUT_OFF = LocalTime.of(18, 0);

    /** The system closes an hour later, for bank-to-bank traffic only. */
    public static final LocalTime CLOSES = LocalTime.of(19, 0);

    /** What kind of transfer this is. */
    public enum TypeCode {
        /** A customer transfer: money moving for someone who is not a bank. */
        CUSTOMER_TRANSFER("1000", true),
        /** A customer transfer carrying extended party and remittance data. */
        CUSTOMER_TRANSFER_PLUS("1600", true),
        /** A bank-to-bank transfer, with no customer on either end. */
        BANK_TRANSFER("1600B", false),
        /** A return of a previous transfer -- a courtesy, not an entitlement. */
        RETURN("1000R", true);

        private final String code;
        private final boolean customer;

        TypeCode(String code, boolean customer) {
            this.code = code;
            this.customer = customer;
        }

        public String code() {
            return code;
        }

        /** Whether the earlier customer cut-off applies. */
        public boolean isCustomerTransfer() {
            return customer;
        }
    }

    public FedwireMessage {
        Objects.requireNonNull(senderReference, "senderReference");
        Objects.requireNonNull(typeCode, "typeCode");
        Objects.requireNonNull(senderAba, "senderAba");
        Objects.requireNonNull(receiverAba, "receiverAba");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(valueDate, "valueDate");

        if (!amount.currency().equals(Currencies.USD)) {
            throw new IllegalArgumentException("Fedwire settles in dollars: " + amount);
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a wire is a positive amount");
        }
        if (amount.minorUnits() > MAXIMUM_MINOR_UNITS) {
            throw new IllegalArgumentException("the amount field holds twelve digits, so the "
                    + "largest wire is 9,999,999,999.99; this one is " + amount);
        }
        if (senderAba.length() != 9 || receiverAba.length() != 9) {
            throw new IllegalArgumentException("a routing number is nine digits");
        }
        if (typeCode.isCustomerTransfer() && (beneficiary == null || beneficiary.isBlank())) {
            throw new IllegalArgumentException(
                    "a customer transfer names its beneficiary; a wire with no beneficiary is a "
                            + "bank transfer and should say so");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String senderReference;
        private TypeCode typeCode = TypeCode.CUSTOMER_TRANSFER;
        private String senderAba;
        private String receiverAba;
        private Money amount;
        private LocalDate valueDate;
        private String originator;
        private String beneficiary;
        private String beneficiaryAccount;
        private String originatorToBeneficiary;
        private String imad;

        public Builder reference(String senderReference) {
            this.senderReference = senderReference;
            return this;
        }

        public Builder type(TypeCode typeCode) {
            this.typeCode = typeCode;
            return this;
        }

        public Builder from(String senderAba, String originator) {
            this.senderAba = senderAba;
            this.originator = originator;
            return this;
        }

        public Builder to(String receiverAba, String beneficiary, String account) {
            this.receiverAba = receiverAba;
            this.beneficiary = beneficiary;
            this.beneficiaryAccount = account;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder valueDate(LocalDate valueDate) {
            this.valueDate = valueDate;
            return this;
        }

        public Builder note(String originatorToBeneficiary) {
            this.originatorToBeneficiary = originatorToBeneficiary;
            return this;
        }

        /**
         * The input message accountability data: the Fed's own identifier for the message.
         *
         * <p>Eight digits of date, the source, and a sequence. It is the only reference that
         * identifies a wire to the Fed, and it is what a bank quotes when tracing one.
         */
        public Builder imad(String imad) {
            this.imad = imad;
            return this;
        }

        public FedwireMessage build() {
            return new FedwireMessage(senderReference, typeCode, senderAba, receiverAba, amount,
                    valueDate, originator, beneficiary, beneficiaryAccount,
                    originatorToBeneficiary, imad);
        }
    }

    // ------------------------------------------------------------------ finality

    /**
     * Whether this payment can be pulled back by the sender.
     *
     * <p>Never. Once the Fed has settled it, the payment is irrevocable as a matter of law rather
     * than of policy -- which is the whole difference from ACH, and the reason wire fraud is the
     * most profitable attack on a bank's customers.
     */
    public boolean isRecallable() {
        return false;
    }

    /**
     * What a bank can actually do about a wire sent in error.
     *
     * <p>Ask. A return is a courtesy from the beneficiary's bank, conditional on the beneficiary
     * agreeing, and it is not an entitlement. Describing it as a recall in a customer-facing system
     * promises something the bank cannot deliver.
     */
    public String recoveryPath() {
        return "a request to the beneficiary's bank, which may only return the funds with the "
                + "beneficiary's agreement; there is no return code and no dispute window";
    }

    // ------------------------------------------------------------------ the window

    /**
     * Whether a message submitted at this time settles on the value date.
     *
     * <p>The customer cut-off is an hour before the system closes. A payment instructed at 18:30 is
     * inside the operating window and outside the customer window, and it does not settle that day.
     */
    public boolean settlesOn(LocalTime submittedAt) {
        LocalTime cutOff = typeCode.isCustomerTransfer() ? CUSTOMER_CUT_OFF : CLOSES;
        // The window runs from the previous evening, so anything at or after the opening time is
        // in the following business day's session.
        if (!submittedAt.isBefore(OPENS)) {
            return true;
        }
        return submittedAt.isBefore(cutOff);
    }

    public LocalTime cutOff() {
        return typeCode.isCustomerTransfer() ? CUSTOMER_CUT_OFF : CLOSES;
    }

    // ------------------------------------------------------------------ the wire

    /** The tagged format Fedwire carries, as {@code {tag}value} pairs. */
    public Map<String, String> tags() {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("1500", typeCode.code());
        tags.put("1510", typeCode.code());
        tags.put("1520", inputMessageAccountabilityData == null ? "" : inputMessageAccountabilityData);
        tags.put("2000", String.format("%012d", amount.minorUnits()));
        tags.put("3100", senderAba);
        tags.put("3400", receiverAba);
        tags.put("3320", senderReference);
        if (originator != null) {
            tags.put("5000", originator);
        }
        if (beneficiary != null) {
            tags.put("4200", beneficiaryAccount == null
                    ? beneficiary
                    : beneficiaryAccount + " " + beneficiary);
        }
        if (originatorToBeneficiary != null) {
            tags.put("6000", originatorToBeneficiary);
        }
        return tags;
    }

    public String render() {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> tag : tags().entrySet()) {
            text.append('{').append(tag.getKey()).append('}').append(tag.getValue());
        }
        return text.toString();
    }

    public Optional<String> imad() {
        return Optional.ofNullable(inputMessageAccountabilityData);
    }

    @Override
    public String toString() {
        return "Fedwire[" + senderReference + " " + typeCode.code() + " " + amount
                + " value " + valueDate + ", final on settlement]";
    }
}
