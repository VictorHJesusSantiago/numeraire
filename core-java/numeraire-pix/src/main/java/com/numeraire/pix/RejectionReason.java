package com.numeraire.pix;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Why a Pix did not complete, and — the part that matters — whether the payer gets their money back
 * without asking.
 *
 * <p>Pix borrows its rejection codes from ISO 20022, and a table of four-character codes is again
 * the least interesting part. The question a payment system has to answer for each one is:
 *
 * <ul>
 *   <li><b>Where did it fail?</b> Before the money left, or after. A payment rejected at the paying
 *       institution never debited anyone; a payment rejected at the receiving institution was
 *       already settled and has to be <i>returned</i>, which is a second transaction with its own
 *       end-to-end identifier. Confusing the two either double-debits a customer or leaves money in
 *       a suspense account nobody reconciles.
 *   <li><b>Whose fault is it?</b> Because that decides whether retrying can possibly work, and what
 *       the customer is told. "Não foi possível" for a wrong key wastes a support call.
 *   <li><b>Is it worth trying again?</b> A timeout is. A closed account never will be.
 * </ul>
 *
 * <p>The one worth stating plainly is <b>AC06, blocked account</b>. It is a rejection at the
 * receiving end, so the money moved and comes back — but it comes back as a return, days later in
 * the worst case, and a customer who sees the debit and no credit will call. A system that reports
 * it as "falhou" without a pending return is lying about where the money is.
 */
public enum RejectionReason {

    /** AB03 — settlement failed at the debtor's institution. Nothing was debited. */
    SETTLEMENT_FAILED_DEBTOR("AB03", "Falha na liquidação na instituição do pagador",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, true),
    /** AB09 — the transaction stopped after the debit was applied. A return is owed. */
    STOPPED_AFTER_DEBIT("AB09", "Erro após o débito na conta do pagador",
            Stage.AFTER_SETTLEMENT, Fault.PAYER_INSTITUTION, true),
    /** AB11 — settlement failed at the creditor's institution. */
    SETTLEMENT_FAILED_CREDITOR("AB11", "Falha na liquidação na instituição do recebedor",
            Stage.AFTER_SETTLEMENT, Fault.PAYEE_INSTITUTION, true),
    /** AC03 — the creditor's account number is wrong or does not exist. */
    INVALID_CREDITOR_ACCOUNT("AC03", "Conta do recebedor inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AC06 — the creditor's account is blocked. Settled, then returned. */
    BLOCKED_ACCOUNT("AC06", "Conta do recebedor bloqueada",
            Stage.AFTER_SETTLEMENT, Fault.PAYEE, false),
    /** AC07 — the creditor's account is closed. */
    CLOSED_CREDITOR_ACCOUNT("AC07", "Conta do recebedor encerrada",
            Stage.AFTER_SETTLEMENT, Fault.PAYEE, false),
    /** AC14 — the creditor's account type cannot receive this. */
    INVALID_CREDITOR_ACCOUNT_TYPE("AC14", "Tipo de conta do recebedor inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AG03 — the transaction type is not supported. */
    TRANSACTION_NOT_SUPPORTED("AG03", "Tipo de transação não suportado",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AG12 — the account does not permit this kind of debit. */
    DEBIT_NOT_PERMITTED("AG12", "Débito não permitido para esta conta",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AM04 — insufficient funds. The payer can fix this and try again. */
    INSUFFICIENT_FUNDS("AM04", "Saldo insuficiente",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, true),
    /** AM09 — the amount is wrong. */
    WRONG_AMOUNT("AM09", "Valor incorreto",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AM12 — the amount is invalid: zero, negative, or beyond the field. */
    INVALID_AMOUNT("AM12", "Valor inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** AM18 — the number of transactions in the batch is invalid. */
    INVALID_TRANSACTION_COUNT("AM18", "Quantidade de transações inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** BE01 — the payee's identification does not match the account. */
    INCONSISTENT_PAYEE("BE01", "Identificação do recebedor inconsistente com a conta",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** BE05 — the initiating party is unknown to the receiver. */
    UNKNOWN_INITIATING_PARTY("BE05", "Iniciador de pagamento não identificado",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** BE17 — the creditor's identification is invalid. A malformed CPF or CNPJ. */
    INVALID_CREDITOR_IDENTIFICATION("BE17", "Identificação do recebedor inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** DS04 — the order was rejected by the institution. */
    ORDER_REJECTED("DS04", "Ordem rejeitada pela instituição",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** DT02 — an invalid creation date and time. */
    INVALID_CREATION_DATE("DT02", "Data de criação inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** DT05 — the settlement date is invalid, or in the past. */
    INVALID_SETTLEMENT_DATE("DT05", "Data de liquidação inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** ED05 — settlement of the transaction failed. */
    SETTLEMENT_FAILED("ED05", "Falha na liquidação",
            Stage.BEFORE_SETTLEMENT, Fault.INFRASTRUCTURE, true),
    /** FF07 — the purpose code is missing or invalid. */
    INVALID_PURPOSE("FF07", "Finalidade da transação inválida",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** FF08 — the end-to-end identifier is malformed. */
    INVALID_END_TO_END_ID("FF08", "Identificador fim a fim inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** MD01 — no mandate. The Pix Automático case: nobody authorised this collection. */
    NO_MANDATE("MD01", "Não existe autorização para esta cobrança",
            Stage.BEFORE_SETTLEMENT, Fault.PAYEE, false),
    /** RC09 — the creditor's ISPB is not a participant. */
    INVALID_CREDITOR_ISPB("RC09", "ISPB do recebedor inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, false),
    /** RC10 — the debtor's ISPB is not a participant. */
    INVALID_DEBTOR_ISPB("RC10", "ISPB do pagador inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** RR04 — refused for a regulatory reason. Sanctions, a court order, a compliance hold. */
    REGULATORY_REASON("RR04", "Motivo regulatório",
            Stage.BEFORE_SETTLEMENT, Fault.PAYEE_INSTITUTION, false),
    /** SL02 — a limit set by the customer or the institution was exceeded. */
    LIMIT_EXCEEDED("SL02", "Limite excedido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER, true),
    /** DUPL — the same payment arrived twice. The second is rejected, not settled. */
    DUPLICATE("DUPL", "Pagamento duplicado",
            Stage.BEFORE_SETTLEMENT, Fault.PAYER_INSTITUTION, false),
    /** AGNT — the agent is invalid. Pix Saque and Troco, at an unregistered agent. */
    INVALID_AGENT("AGNT", "Agente de saque inválido",
            Stage.BEFORE_SETTLEMENT, Fault.PAYEE, false),
    /** TIME — the receiving institution did not answer in time. */
    TIMEOUT("TIME", "Tempo de resposta excedido",
            Stage.UNCERTAIN, Fault.INFRASTRUCTURE, true);

    /** Where in the flow it failed, which decides whether money has to come back. */
    public enum Stage {

        /** Rejected before settlement. Nothing was debited and nothing needs returning. */
        BEFORE_SETTLEMENT,

        /** Rejected after settlement. The money moved and a return transaction is owed. */
        AFTER_SETTLEMENT,

        /**
         * Nobody knows. A timeout is the genuinely hard case: the receiver may have settled and
         * failed to answer, so the payment must be reconciled rather than assumed either way.
         */
        UNCERTAIN
    }

    /** Who has to do something about it. */
    public enum Fault {
        /** The person sending the money, or what they typed. */
        PAYER,
        /** The payer's institution. */
        PAYER_INSTITUTION,
        /** The person or business receiving it. */
        PAYEE,
        /** The receiving institution. */
        PAYEE_INSTITUTION,
        /** The rails themselves. */
        INFRASTRUCTURE
    }

    private static final Map<String, RejectionReason> BY_CODE = new LinkedHashMap<>();

    static {
        for (RejectionReason value : values()) {
            RejectionReason clash = BY_CODE.put(value.code, value);
            if (clash != null) {
                throw new IllegalStateException(
                        "two reasons share " + value.code + ": " + clash + " and " + value);
            }
        }
    }

    private final String code;
    private final String message;
    private final Stage stage;
    private final Fault fault;
    private final boolean retriable;

    RejectionReason(String code, String message, Stage stage, Fault fault, boolean retriable) {
        this.code = code;
        this.message = message;
        this.stage = stage;
        this.fault = fault;
        this.retriable = retriable;
    }

    /** The four characters that travel in the message. */
    public String code() {
        return code;
    }

    /** What to tell the customer, in Portuguese. */
    public String message() {
        return message;
    }

    public Stage stage() {
        return stage;
    }

    public Fault fault() {
        return fault;
    }

    /**
     * Whether presenting the same payment again could succeed.
     *
     * <p>A closed account never will. Insufficient funds might, once the customer moves money.
     */
    public boolean isRetriable() {
        return retriable;
    }

    /**
     * Whether the payer's money has to be sent back as a separate transaction.
     *
     * <p>True exactly when settlement already happened. A return is not a reversal: it is a new Pix
     * in the opposite direction with its own end-to-end identifier, which is why the payer sees two
     * entries on their statement rather than none.
     */
    public boolean requiresReturn() {
        return stage == Stage.AFTER_SETTLEMENT;
    }

    /**
     * Whether the payer was debited.
     *
     * <p>A timeout counts, because it might have been — and a system that assumes it was not will
     * happily send the payment a second time.
     */
    public boolean mayHaveDebitedPayer() {
        return stage != Stage.BEFORE_SETTLEMENT;
    }

    /**
     * Whether this has to be reconciled by hand rather than resolved from the message.
     *
     * <p>Only the uncertain stage. Everything else is answerable from the code alone.
     */
    public boolean requiresReconciliation() {
        return stage == Stage.UNCERTAIN;
    }

    /**
     * What to show the payer, including where their money is.
     *
     * <p>Reporting a post-settlement rejection as a plain failure is what generates the support
     * call: the customer sees the debit, sees no credit, and is told it did not work.
     */
    public String customerMessage() {
        if (requiresReconciliation()) {
            return message + ". O pagamento está em verificação e o valor será confirmado ou "
                    + "devolvido";
        }
        if (requiresReturn()) {
            return message + ". O valor foi debitado e será devolvido à sua conta";
        }
        return message + ". Nenhum valor foi debitado";
    }

    public static Optional<RejectionReason> of(String code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    /**
     * How to treat a code this table does not carry.
     *
     * <p>Uncertain, not "before settlement". An unrecognised rejection is precisely the case where
     * assuming no money moved sends the payment twice — so it goes to reconciliation, which is slow
     * and correct rather than fast and wrong.
     */
    public static Stage stageOf(String code) {
        return of(code).map(RejectionReason::stage).orElse(Stage.UNCERTAIN);
    }

    @Override
    public String toString() {
        return code + " " + message;
    }
}
