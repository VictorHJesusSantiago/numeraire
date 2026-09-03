package com.numeraire.accounts;

/**
 * What sort of account this is, in the sense the payment rails mean.
 *
 * <p>The distinction is not cosmetic. Pix and TED both carry an account type on the wire, and it
 * changes routing and rules: a payment account is held at a payment institution rather than a bank
 * and has no overdraft; a salary account has a legal protection against being seized for the
 * account holder's debts; a poupanca settles on its own anniversary date rather than daily.
 */
public enum AccountKind {

    /** Conta corrente: the ordinary current account. */
    CURRENT("CACC", "conta corrente"),

    /** Poupanca: interest credited on the monthly anniversary of the deposit. */
    SAVINGS("SVGS", "conta poupanca"),

    /**
     * Conta de pagamento: held at a payment institution rather than a bank.
     *
     * <p>The balance is not a deposit and is not covered by the FGC; it must be segregated at the
     * central bank rather than lent out. This is the account type most Brazilian fintechs actually
     * issue, and treating it as a current account misstates both the risk and the regulation.
     */
    PAYMENT("TRAN", "conta de pagamento"),

    /** Conta salario: restricted, and protected from seizure for the holder's own debts. */
    SALARY("SLRY", "conta salario"),

    /** An account held by the bank for another institution -- a nostro or vostro relationship. */
    CORRESPONDENT("NOSTRO", "conta de correspondente"),

    /** An internal account: suspense, settlement, fees. Never customer-facing. */
    INTERNAL("INTERNAL", "conta interna");

    private final String iso20022Code;
    private final String portugueseName;

    AccountKind(String iso20022Code, String portugueseName) {
        this.iso20022Code = iso20022Code;
        this.portugueseName = portugueseName;
    }

    /** The ISO 20022 CashAccountType code that goes on the wire. */
    public String iso20022Code() {
        return iso20022Code;
    }

    public String portugueseName() {
        return portugueseName;
    }

    /** Whether the balance is a deposit of the institution, and so lendable and FGC-covered. */
    public boolean isDeposit() {
        return this == CURRENT || this == SAVINGS || this == SALARY;
    }

    /** Whether an overdraft may be granted on it at all. */
    public boolean mayOverdraw() {
        return this == CURRENT;
    }

    /** Whether it belongs to a customer rather than to the institution. */
    public boolean isCustomerFacing() {
        return this != INTERNAL && this != CORRESPONDENT;
    }
}
