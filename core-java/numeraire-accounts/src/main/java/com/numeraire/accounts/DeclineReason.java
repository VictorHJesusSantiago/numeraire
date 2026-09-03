package com.numeraire.accounts;

/**
 * Why a debit was refused, in terms the payment rails can carry.
 *
 * <p>The ISO 8583 response code is here because a card decline has to become one, and the mapping
 * is not arbitrary: 51 tells the terminal to suggest another card, 62 tells it the card is
 * restricted, 05 tells it to stop asking. A system that declines everything with 05 makes every
 * failure look like a fraud block, and cardholders are told the wrong thing at the till.
 */
public enum DeclineReason {

    /** Not enough money, even counting the overdraft. ISO 8583 code 51. */
    INSUFFICIENT_FUNDS("51", "saldo insuficiente"),

    /**
     * The money is there but reserved. Also 51 on the wire, and a different message to the customer.
     *
     * <p>The rails have no separate code for it, so it maps to 51 -- but the internal distinction
     * is what lets support tell a customer that a hotel is holding their money rather than that
     * they are broke.
     */
    FUNDS_ON_HOLD("51", "saldo comprometido por bloqueio"),

    /** The account is frozen, dormant or otherwise stopped. ISO 8583 code 62. */
    ACCOUNT_BLOCKED("62", "conta bloqueada"),

    /** The account no longer exists. ISO 8583 code 54. */
    ACCOUNT_CLOSED("54", "conta encerrada"),

    /** The debit is in a currency the account does not hold. */
    CURRENCY_MISMATCH("12", "moeda divergente"),

    /** A zero or negative amount. */
    INVALID_AMOUNT("13", "valor invalido"),

    /** A per-transaction or daily limit. */
    LIMIT_EXCEEDED("61", "limite excedido"),

    /** Refused by the fraud rules. */
    SUSPECTED_FRAUD("59", "suspeita de fraude");

    private final String iso8583ResponseCode;
    private final String customerMessage;

    DeclineReason(String iso8583ResponseCode, String customerMessage) {
        this.iso8583ResponseCode = iso8583ResponseCode;
        this.customerMessage = customerMessage;
    }

    /** The response code that goes back to the terminal in field 39. */
    public String iso8583ResponseCode() {
        return iso8583ResponseCode;
    }

    /** What the customer is told, in Portuguese. */
    public String customerMessage() {
        return customerMessage;
    }

    /** Whether trying again later could plausibly succeed. */
    public boolean isRetryable() {
        return this == INSUFFICIENT_FUNDS || this == FUNDS_ON_HOLD || this == LIMIT_EXCEEDED;
    }
}
