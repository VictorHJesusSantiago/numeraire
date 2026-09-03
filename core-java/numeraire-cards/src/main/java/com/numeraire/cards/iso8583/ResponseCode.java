package com.numeraire.cards.iso8583;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Field 39: what the issuer answered, and what the acquirer is allowed to do about it.
 *
 * <p>A table of two-character codes is the least interesting thing about this field. What matters
 * is the <b>disposition</b> — because the code alone does not tell a merchant whether to try again,
 * and treating every decline the same way is how a customer's card ends up blocked by their own
 * bank for suspected fraud after the merchant retried it eleven times.
 *
 * <p>The four dispositions, and why they are not one:
 *
 * <ul>
 *   <li><b>Approved.</b> 00, and the partial and VIP variants that are also approvals. A system
 *       that treats only "00" as success declines transactions the issuer approved.
 *   <li><b>Retriable.</b> The answer might differ later: insufficient funds, a system that was
 *       down, a limit that resets tomorrow. Retrying is legitimate, with a delay.
 *   <li><b>Terminal.</b> The answer will never differ: the card is expired, closed, reported lost,
 *       or captured. Retrying is pointless at best. At worst — 04, 07, 41, 43 — the retry is
 *       reported as further attempted fraud on a card the issuer has already flagged.
 *   <li><b>Referral.</b> Neither approved nor declined; the issuer wants a human. Treating a
 *       referral as a decline loses a sale the issuer intended to allow.
 * </ul>
 *
 * <p>The one that is easiest to get wrong is <b>51, insufficient funds</b>. It is retriable, but
 * not immediately: the balance changes when the customer moves money, not in nine seconds. And
 * <b>14, invalid card number</b>, is terminal for that number even though the customer will
 * cheerfully insist the card is fine — the digits were mistyped and no amount of retrying the same
 * digits fixes them.
 */
public enum ResponseCode {

    /** The transaction was approved. */
    APPROVED("00", "Aprovada", Disposition.APPROVED),
    /** Approved for a lower amount than requested. Still an approval. */
    PARTIAL_APPROVAL("10", "Aprovada parcialmente", Disposition.APPROVED),
    /** Approved, VIP. An approval a naive equals("00") check throws away. */
    APPROVED_VIP("11", "Aprovada (VIP)", Disposition.APPROVED),
    /** Approved, update track 3. */
    APPROVED_UPDATE_TRACK3("08", "Aprovada, atualizar trilha 3", Disposition.APPROVED),

    /** The issuer wants a phone call, not an answer. */
    REFER_TO_ISSUER("01", "Consulte o emissor", Disposition.REFERRAL),
    /** Referral to the issuer's special conditions desk. */
    REFER_TO_ISSUER_SPECIAL("02", "Consulte o emissor (condição especial)", Disposition.REFERRAL),

    /** Invalid merchant. The acquirer's own configuration, not the cardholder's problem. */
    INVALID_MERCHANT("03", "Estabelecimento inválido", Disposition.TERMINAL),
    /** Pick up card. The issuer wants the plastic. */
    PICK_UP("04", "Reter o cartão", Disposition.TERMINAL),
    /** Do not honour. The generic decline, and genuinely retriable: it hides many causes. */
    DO_NOT_HONOUR("05", "Não autorizada", Disposition.RETRIABLE),
    /** Error. */
    ERROR("06", "Erro", Disposition.RETRIABLE),
    /** Pick up card, special condition — fraud. */
    PICK_UP_SPECIAL("07", "Reter o cartão (condição especial)", Disposition.TERMINAL),
    /** Invalid transaction for this card or terminal. */
    INVALID_TRANSACTION("12", "Transação inválida", Disposition.TERMINAL),
    /** Invalid amount. Zero, negative, or beyond the field. */
    INVALID_AMOUNT("13", "Valor inválido", Disposition.TERMINAL),
    /** No such card. The digits are wrong and retrying the same digits will not fix them. */
    INVALID_CARD_NUMBER("14", "Cartão inexistente", Disposition.TERMINAL),
    /** No such issuer. The BIN routes nowhere. */
    NO_SUCH_ISSUER("15", "Emissor inexistente", Disposition.TERMINAL),
    /** Customer cancellation. */
    CUSTOMER_CANCELLATION("17", "Cancelada pelo portador", Disposition.TERMINAL),
    /** Re-enter transaction. Explicitly an invitation to retry. */
    RE_ENTER("19", "Refazer a transação", Disposition.RETRIABLE),
    /** No action taken — nothing was found to act on. */
    NO_ACTION_TAKEN("21", "Nenhuma ação tomada", Disposition.TERMINAL),
    /** Suspected malfunction. */
    SUSPECTED_MALFUNCTION("22", "Suspeita de mau funcionamento", Disposition.RETRIABLE),
    /** Format error. The message was malformed; the acquirer must fix it, not resend it. */
    FORMAT_ERROR("30", "Erro de formato", Disposition.TERMINAL),
    /** No credit account. */
    NO_CREDIT_ACCOUNT("39", "Conta de crédito inexistente", Disposition.TERMINAL),
    /** Requested function not supported. */
    FUNCTION_NOT_SUPPORTED("40", "Função não suportada", Disposition.TERMINAL),
    /** Lost card. */
    LOST_CARD("41", "Cartão perdido", Disposition.TERMINAL),
    /** No universal account. */
    NO_UNIVERSAL_ACCOUNT("42", "Conta inexistente", Disposition.TERMINAL),
    /** Stolen card. */
    STOLEN_CARD("43", "Cartão roubado", Disposition.TERMINAL),
    /** Insufficient funds. Retriable, but not in nine seconds. */
    INSUFFICIENT_FUNDS("51", "Saldo insuficiente", Disposition.RETRIABLE),
    /** No cheque account. */
    NO_CHEQUE_ACCOUNT("52", "Conta corrente inexistente", Disposition.TERMINAL),
    /** No savings account. */
    NO_SAVINGS_ACCOUNT("53", "Conta poupança inexistente", Disposition.TERMINAL),
    /** Expired card. */
    EXPIRED_CARD("54", "Cartão vencido", Disposition.TERMINAL),
    /** Incorrect PIN. Retriable — the customer can type it again. */
    INCORRECT_PIN("55", "Senha incorreta", Disposition.RETRIABLE),
    /** No card record. */
    NO_CARD_RECORD("56", "Cartão não cadastrado", Disposition.TERMINAL),
    /** Transaction not permitted to cardholder. A credit card asked to do a cash withdrawal. */
    NOT_PERMITTED_TO_CARDHOLDER("57", "Transação não permitida ao portador", Disposition.TERMINAL),
    /** Transaction not permitted to terminal. */
    NOT_PERMITTED_TO_TERMINAL("58", "Transação não permitida ao terminal", Disposition.TERMINAL),
    /** Suspected fraud. */
    SUSPECTED_FRAUD("59", "Suspeita de fraude", Disposition.TERMINAL),
    /** Exceeds withdrawal amount limit. Resets, so retriable. */
    EXCEEDS_AMOUNT_LIMIT("61", "Excede o limite de valor", Disposition.RETRIABLE),
    /** Restricted card. A country or merchant category the card may not be used in. */
    RESTRICTED_CARD("62", "Cartão restrito", Disposition.TERMINAL),
    /** Security violation. */
    SECURITY_VIOLATION("63", "Violação de segurança", Disposition.TERMINAL),
    /** Exceeds withdrawal frequency. Resets, so retriable. */
    EXCEEDS_FREQUENCY("65", "Excede a frequência de saques", Disposition.RETRIABLE),
    /** PIN tries exceeded. The card is locked until the customer unlocks it. */
    PIN_TRIES_EXCEEDED("75", "Excedidas as tentativas de senha", Disposition.TERMINAL),
    /** Invalid or missing PIN block. */
    INVALID_PIN_BLOCK("81", "Bloco de senha inválido", Disposition.RETRIABLE),
    /** Cannot verify PIN — the security module failed. */
    CANNOT_VERIFY_PIN("83", "Não foi possível verificar a senha", Disposition.RETRIABLE),
    /** Cryptographic failure. */
    CRYPTOGRAPHIC_FAILURE("88", "Falha criptográfica", Disposition.RETRIABLE),
    /** Issuer or switch is inoperative. The classic reason to stand in. */
    ISSUER_INOPERATIVE("91", "Emissor indisponível", Disposition.RETRIABLE),
    /** Financial institution not found for routing. */
    ROUTING_ERROR("92", "Erro de roteamento", Disposition.RETRIABLE),
    /** Duplicate transmission. */
    DUPLICATE_TRANSMISSION("94", "Transmissão duplicada", Disposition.TERMINAL),
    /** System malfunction. */
    SYSTEM_MALFUNCTION("96", "Falha de sistema", Disposition.RETRIABLE);

    /** What the acquirer is allowed to do next. */
    public enum Disposition {

        /** The issuer said yes. */
        APPROVED,

        /** The answer might differ later. Retrying is legitimate, with a delay. */
        RETRIABLE,

        /** The answer will never differ. Retrying is pointless, and sometimes reported as fraud. */
        TERMINAL,

        /** The issuer wants a human, and a decline here loses a sale it intended to allow. */
        REFERRAL
    }

    private static final Map<String, ResponseCode> BY_CODE = new LinkedHashMap<>();

    static {
        for (ResponseCode value : values()) {
            ResponseCode clash = BY_CODE.put(value.code, value);
            if (clash != null) {
                throw new IllegalStateException(
                        "two codes share " + value.code + ": " + clash + " and " + value);
            }
        }
    }

    private final String code;
    private final String message;
    private final Disposition disposition;

    ResponseCode(String code, String message, Disposition disposition) {
        this.code = code;
        this.message = message;
        this.disposition = disposition;
    }

    /** The two characters that travel in field 39. */
    public String code() {
        return code;
    }

    /** What to tell the cardholder, in Portuguese. */
    public String message() {
        return message;
    }

    public Disposition disposition() {
        return disposition;
    }

    public boolean isApproved() {
        return disposition == Disposition.APPROVED;
    }

    /**
     * Whether the acquirer may present this transaction again.
     *
     * <p>A referral is not retriable: the same message will get the same referral. It needs a call.
     */
    public boolean isRetriable() {
        return disposition == Disposition.RETRIABLE;
    }

    /**
     * Whether the terminal should keep the card.
     *
     * <p>Four codes mean the issuer wants the plastic, and they are the ones where a retry is worse
     * than useless — it is a second attempt on a card already reported lost, stolen or fraudulent.
     */
    public boolean requiresCardCapture() {
        return this == PICK_UP || this == PICK_UP_SPECIAL || this == LOST_CARD || this == STOLEN_CARD;
    }

    /**
     * How long to wait before presenting again, in seconds; empty when it must not be retried.
     *
     * <p>Insufficient funds is the one worth being deliberate about. The balance changes when the
     * customer moves money, which is hours, not the nine seconds a retry loop would use — and a
     * card retried in a tight loop is a card the issuer's own fraud rules will block.
     */
    public Optional<Long> retryAfterSeconds() {
        if (!isRetriable()) {
            return Optional.empty();
        }
        return switch (this) {
            case INSUFFICIENT_FUNDS, EXCEEDS_AMOUNT_LIMIT, EXCEEDS_FREQUENCY -> Optional.of(86_400L);
            case INCORRECT_PIN, INVALID_PIN_BLOCK, RE_ENTER -> Optional.of(0L);
            default -> Optional.of(60L);
        };
    }

    /** Looks up a code as it arrived on the wire. */
    public static Optional<ResponseCode> of(String code) {
        return Optional.ofNullable(BY_CODE.get(code));
    }

    /**
     * An unknown code is a decline, and it is not retriable.
     *
     * <p>Networks add codes, and a switch that treats an unrecognised answer as approval is the
     * worst possible failure. Treating it as retriable is the second worst: an unknown code retried
     * forever is a loop. So: declined, terminally, and the caller can tell it was unknown.
     */
    public static Disposition dispositionOf(String code) {
        return of(code).map(ResponseCode::disposition).orElse(Disposition.TERMINAL);
    }

    @Override
    public String toString() {
        return code + " " + message;
    }
}
