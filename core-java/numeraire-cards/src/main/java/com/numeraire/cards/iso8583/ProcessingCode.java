package com.numeraire.cards.iso8583;

import java.util.Optional;

/**
 * Field 3: what kind of transaction this is, and which of the cardholder's accounts it touches.
 *
 * <p>Six digits carrying three independent facts, two digits each: the transaction type, the
 * account money comes <i>from</i>, and the account it goes <i>to</i>. Like field 22 it is routinely
 * mistaken for a single code, and like field 22 the leading zeros matter — {@code 003000} is a
 * purchase from a cheque account and {@code 3000} is not a field 3 at all.
 *
 * <p><b>The from/to pair is what makes a transfer expressible.</b> A purchase names a source and
 * leaves the destination unspecified, because the destination is the merchant and the merchant is
 * not one of the cardholder's accounts. A transfer names both. A balance enquiry names neither
 * amount nor destination — which is why an enquiry carrying a non-zero amount is malformed rather
 * than merely odd.
 */
public record ProcessingCode(int transactionType, int fromAccount, int toAccount) {

    /** What the terminal is asking for. */
    public enum TransactionType {
        /** 00 — a purchase. */
        PURCHASE(0, "Compra", true),
        /** 01 — a cash withdrawal at an ATM or over a counter. */
        WITHDRAWAL(1, "Saque", true),
        /** 09 — a purchase with cash back. */
        PURCHASE_WITH_CASHBACK(9, "Compra com saque", true),
        /** 20 — a refund to the cardholder. Money moves the other way. */
        REFUND(20, "Devolução", true),
        /** 21 — a deposit. */
        DEPOSIT(21, "Depósito", true),
        /** 22 — a transfer between the cardholder's own accounts. */
        TRANSFER(22, "Transferência", true),
        /** 28 — payment of a bill. */
        PAYMENT(28, "Pagamento", true),
        /** 30 — a balance enquiry. It moves nothing and its amount must be zero. */
        BALANCE_ENQUIRY(30, "Consulta de saldo", false),
        /** 31 — a statement request. */
        STATEMENT(31, "Extrato", false),
        /** 40 — a card verification with no financial effect. Zero-value by construction. */
        ACCOUNT_VERIFICATION(40, "Verificação de cartão", false),
        /** 92 — a PIN change. */
        PIN_CHANGE(92, "Troca de senha", false);

        private final int code;
        private final String description;
        private final boolean financial;

        TransactionType(int code, String description, boolean financial) {
            this.code = code;
            this.description = description;
            this.financial = financial;
        }

        public int code() {
            return code;
        }

        public String description() {
            return description;
        }

        /** Whether money moves. An enquiry does not, and must carry a zero amount. */
        public boolean isFinancial() {
            return financial;
        }

        /**
         * Whether the cardholder ends up holding cash.
         *
         * <p>Not the same question as "is it financial". Cash is priced differently, is not
         * eligible for an interest-free period on a credit card, and is the thing a laundering
         * rule cares about.
         */
        public boolean dispensesCash() {
            return this == WITHDRAWAL || this == PURCHASE_WITH_CASHBACK;
        }

        /** Whether money flows towards the cardholder rather than away. */
        public boolean isCredit() {
            return this == REFUND || this == DEPOSIT;
        }

        public static Optional<TransactionType> of(int code) {
            for (TransactionType value : values()) {
                if (value.code == code) {
                    return Optional.of(value);
                }
            }
            return Optional.empty();
        }
    }

    /** Which account the money moves from or to. */
    public enum AccountType {
        /** 00 — unspecified. For a purchase the destination is the merchant, not an account. */
        UNSPECIFIED(0, "Não especificada"),
        /** 10 — cheque or current account. */
        CHEQUE(10, "Conta corrente"),
        /** 20 — savings. */
        SAVINGS(20, "Poupança"),
        /** 30 — credit. */
        CREDIT(30, "Crédito"),
        /** 40 — universal. */
        UNIVERSAL(40, "Universal"),
        /** 50 — investment. */
        INVESTMENT(50, "Investimento"),
        /** 60 — a prepaid or stored-value balance. */
        PREPAID(60, "Pré-pago");

        private final int code;
        private final String description;

        AccountType(int code, String description) {
            this.code = code;
            this.description = description;
        }

        public int code() {
            return code;
        }

        public String description() {
            return description;
        }

        public static Optional<AccountType> of(int code) {
            for (AccountType value : values()) {
                if (value.code == code) {
                    return Optional.of(value);
                }
            }
            return Optional.empty();
        }
    }

    public ProcessingCode {
        if (transactionType < 0 || transactionType > 99
                || fromAccount < 0 || fromAccount > 99
                || toAccount < 0 || toAccount > 99) {
            throw new IllegalArgumentException(
                    "each half of field 3 is two digits: " + transactionType + "/" + fromAccount
                            + "/" + toAccount);
        }
    }

    /** Parses the six digits as they arrive in field 3. */
    public static ProcessingCode parse(String field3) {
        if (field3 == null || field3.length() != 6) {
            throw new IllegalArgumentException(
                    "field 3 is exactly six digits and this is '" + field3 + "'");
        }
        for (int i = 0; i < 6; i++) {
            if (!Character.isDigit(field3.charAt(i))) {
                throw new IllegalArgumentException("field 3 is digits and this is '" + field3 + "'");
            }
        }
        return new ProcessingCode(
                Integer.parseInt(field3.substring(0, 2)),
                Integer.parseInt(field3.substring(2, 4)),
                Integer.parseInt(field3.substring(4, 6)));
    }

    /** An ordinary purchase from a named account. */
    public static ProcessingCode purchase(AccountType from) {
        return new ProcessingCode(TransactionType.PURCHASE.code(), from.code(),
                AccountType.UNSPECIFIED.code());
    }

    /** A withdrawal from a named account. */
    public static ProcessingCode withdrawal(AccountType from) {
        return new ProcessingCode(TransactionType.WITHDRAWAL.code(), from.code(),
                AccountType.UNSPECIFIED.code());
    }

    /** A transfer, which is the case that needs both halves. */
    public static ProcessingCode transfer(AccountType from, AccountType to) {
        if (from == to) {
            throw new IllegalArgumentException(
                    "a transfer moves money between two accounts and both are " + from.description());
        }
        return new ProcessingCode(TransactionType.TRANSFER.code(), from.code(), to.code());
    }

    /** The six digits, zero-padded, as they travel. */
    public String render() {
        return String.format("%02d%02d%02d", transactionType, fromAccount, toAccount);
    }

    public Optional<TransactionType> type() {
        return TransactionType.of(transactionType);
    }

    public Optional<AccountType> from() {
        return AccountType.of(fromAccount);
    }

    public Optional<AccountType> to() {
        return AccountType.of(toAccount);
    }

    /** Whether money moves at all. An unknown type is assumed financial, which is the safe way. */
    public boolean isFinancial() {
        return type().map(TransactionType::isFinancial).orElse(true);
    }

    /** Whether the cardholder walks away with cash. */
    public boolean dispensesCash() {
        return type().map(TransactionType::dispensesCash).orElse(false);
    }

    /**
     * Whether a zero amount is correct for this code.
     *
     * <p>An enquiry or a verification carries no amount, and one that arrives with a value is
     * malformed rather than merely unusual — it is the shape of a purchase mislabelled as a check.
     */
    public boolean requiresZeroAmount() {
        return !isFinancial();
    }

    public String describe() {
        String what = type().map(TransactionType::description).orElse("Tipo " + transactionType);
        String source = from().map(AccountType::description).orElse("conta " + fromAccount);
        return to().filter(account -> account != AccountType.UNSPECIFIED)
                .map(account -> what + " de " + source + " para " + account.description())
                .orElse(what + " em " + source);
    }

    @Override
    public String toString() {
        return render() + " (" + describe() + ")";
    }
}
