package com.numeraire.iso20022;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The message identifier, which is a structure rather than a name.
 *
 * <p>{@code pacs.008.001.08} looks like a filename and is four fields: the business area
 * ({@code pacs}), the message functionality ({@code 008}), the variant ({@code 001}) and the
 * version ({@code 08}). Treating it as an opaque string is how a system ends up unable to answer
 * the question that actually comes up in production — <b>is this the same message as the one we
 * support, in a newer version?</b> A receiver that string-compares against {@code pacs.008.001.08}
 * rejects {@code pacs.008.001.09}, which is the same message with fields added.
 *
 * <p>The business area is the useful half. It says what family a message belongs to and therefore
 * which system should handle it, without anyone having to enumerate every message:
 *
 * <ul>
 *   <li>{@code pacs} — payments clearing and settlement. Bank to bank, money moving.
 *   <li>{@code pain} — payments initiation. Customer to bank, money not moving yet.
 *   <li>{@code camt} — cash management. Statements, notifications, investigations.
 *   <li>{@code acmt} — account management.
 *   <li>{@code reda} — reference data.
 *   <li>{@code admi} — administration.
 * </ul>
 *
 * <p>The {@code pain}/{@code pacs} boundary is the one worth being precise about: a
 * {@code pain.001} is a customer <i>asking</i>, and a {@code pacs.008} is banks <i>doing</i>. They
 * carry similar-looking data and a system that routes on shape rather than on business area will
 * settle an instruction that was never authorised.
 *
 * <p><b>On MT equivalence.</b> Several of these replace a SWIFT MT message, and the mapping is
 * listed here because it is the question every migration asks. It is not a translation: the
 * equivalence is stated at the message level and says nothing about whether a given instance
 * survives the trip. {@link MtTranslator} is where a specific message finds out what it loses.
 */
public record MessageType(String businessArea, int functionality, int variant, int version) {

    private static final Pattern IDENTIFIER =
            Pattern.compile("([a-z]{4})\\.(\\d{3})\\.(\\d{3})\\.(\\d{2})");

    /** The families a message can belong to. */
    public enum BusinessArea {
        /** Payments clearing and settlement. Bank to bank, money moving. */
        PACS("pacs", "Compensação e liquidação de pagamentos", true),
        /** Payments initiation. Customer to bank, money not moving yet. */
        PAIN("pain", "Iniciação de pagamentos", false),
        /** Cash management: statements, notifications, investigations. */
        CAMT("camt", "Gestão de caixa", false),
        /** Account management. */
        ACMT("acmt", "Gestão de contas", false),
        /** Reference data. */
        REDA("reda", "Dados de referência", false),
        /** Administration. */
        ADMI("admi", "Administração", false),
        /** Securities settlement. */
        SESE("sese", "Liquidação de valores mobiliários", false),
        /** Trade services. */
        TSMT("tsmt", "Serviços de comércio exterior", false);

        private final String code;
        private final String description;
        private final boolean interbankSettlement;

        BusinessArea(String code, String description, boolean interbankSettlement) {
            this.code = code;
            this.description = description;
            this.interbankSettlement = interbankSettlement;
        }

        public String code() {
            return code;
        }

        public String description() {
            return description;
        }

        /**
         * Whether messages in this area move money between banks.
         *
         * <p>Only {@code pacs}. A {@code pain} carries an instruction that looks much the same and
         * settles nothing, and routing on shape rather than on this flag is how an unauthorised
         * instruction gets settled.
         */
        public boolean isInterbankSettlement() {
            return interbankSettlement;
        }

        public static Optional<BusinessArea> of(String code) {
            for (BusinessArea area : values()) {
                if (area.code.equals(code)) {
                    return Optional.of(area);
                }
            }
            return Optional.empty();
        }
    }

    /** One catalogued message: what it is for, and which MT it replaces. */
    public record Definition(String name, String description, String replacesMt) {
    }

    private static final Map<String, Definition> CATALOGUE = new LinkedHashMap<>();

    private static void catalogue(String key, String name, String description, String replacesMt) {
        CATALOGUE.put(key, new Definition(name, description, replacesMt));
    }

    static {
        // Payments clearing and settlement.
        catalogue("pacs.002", "FIToFIPaymentStatusReport",
                "Situação de um pagamento anterior", null);
        catalogue("pacs.003", "FIToFICustomerDirectDebit",
                "Débito direto entre instituições", "MT104");
        catalogue("pacs.004", "PaymentReturn", "Devolução de um pagamento liquidado", "MT103RETN");
        catalogue("pacs.007", "FIToFIPaymentReversal", "Estorno de um pagamento", "MT192");
        catalogue("pacs.008", "FIToFICustomerCreditTransfer",
                "Transferência de crédito de cliente", "MT103");
        catalogue("pacs.009", "FinancialInstitutionCreditTransfer",
                "Transferência entre instituições", "MT202");
        catalogue("pacs.010", "FinancialInstitutionDirectDebit",
                "Débito direto entre instituições", null);
        catalogue("pacs.028", "FIToFIPaymentStatusRequest",
                "Consulta da situação de um pagamento", "MT196");

        // Payments initiation.
        catalogue("pain.001", "CustomerCreditTransferInitiation",
                "Ordem de pagamento do cliente para o banco", "MT101");
        catalogue("pain.002", "CustomerPaymentStatusReport",
                "Situação de uma ordem do cliente", null);
        catalogue("pain.007", "CustomerPaymentReversal", "Estorno solicitado pelo cliente", null);
        catalogue("pain.008", "CustomerDirectDebitInitiation",
                "Ordem de débito direto do cliente", null);
        catalogue("pain.009", "MandateInitiationRequest", "Solicitação de mandato", null);
        catalogue("pain.011", "MandateCancellationRequest", "Cancelamento de mandato", null);

        // Cash management.
        catalogue("camt.052", "BankToCustomerAccountReport",
                "Relatório de conta intradiário", "MT942");
        catalogue("camt.053", "BankToCustomerStatement", "Extrato de conta", "MT940");
        catalogue("camt.054", "BankToCustomerDebitCreditNotification",
                "Aviso de débito ou crédito", "MT900");
        catalogue("camt.056", "FIToFIPaymentCancellationRequest",
                "Pedido de cancelamento de pagamento", "MT192");
        catalogue("camt.029", "ResolutionOfInvestigation",
                "Resposta a uma investigação", "MT196");
        catalogue("camt.027", "ClaimNonReceipt", "Reclamação de não recebimento", "MT295");
        catalogue("camt.087", "RequestToModifyPayment",
                "Pedido de alteração de um pagamento", null);
        catalogue("camt.060", "AccountReportingRequest", "Pedido de relatório de conta", null);

        // Account and reference data.
        catalogue("acmt.007", "AccountOpeningRequest", "Pedido de abertura de conta", null);
        catalogue("acmt.015", "AccountExcludedMandateMaintenanceRequest",
                "Manutenção de mandato da conta", null);
        catalogue("reda.001", "PriceReport", "Relatório de preços", null);

        // Administration.
        catalogue("admi.002", "MessageReject", "Rejeição de mensagem", null);
        catalogue("admi.004", "SystemEventNotification", "Aviso de evento do sistema", null);
        catalogue("admi.007", "ReceiptAcknowledgement", "Confirmação de recebimento", null);
    }

    public MessageType {
        if (businessArea == null || !businessArea.matches("[a-z]{4}")) {
            throw new IllegalArgumentException(
                    "the business area is four lower-case letters and this is '" + businessArea + "'");
        }
        if (functionality < 0 || functionality > 999) {
            throw new IllegalArgumentException("the functionality is three digits: " + functionality);
        }
        if (variant < 0 || variant > 999) {
            throw new IllegalArgumentException("the variant is three digits: " + variant);
        }
        if (version < 0 || version > 99) {
            throw new IllegalArgumentException("the version is two digits: " + version);
        }
    }

    /**
     * Parses an identifier.
     *
     * <p>Strict, because a loose parse of {@code pacs.008} without its variant and version produces
     * a message type that cannot be compared against anything.
     */
    public static MessageType parse(String identifier) {
        if (identifier == null) {
            throw new IllegalArgumentException("a message identifier is required");
        }
        Matcher matcher = IDENTIFIER.matcher(identifier);
        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "a message identifier is aaaa.nnn.nnn.nn and this is '" + identifier + "'");
        }
        return new MessageType(matcher.group(1), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
    }

    /** The identifier as it appears in the document. */
    public String identifier() {
        return String.format("%s.%03d.%03d.%02d", businessArea, functionality, variant, version);
    }

    /** The area and functionality, without variant or version. The stable half. */
    public String family() {
        return String.format("%s.%03d", businessArea, functionality);
    }

    public Optional<BusinessArea> area() {
        return BusinessArea.of(businessArea);
    }

    /** Whether this message settles money between banks. */
    public boolean isInterbankSettlement() {
        return area().map(BusinessArea::isInterbankSettlement).orElse(false);
    }

    /**
     * Whether two identifiers are the same message in possibly different versions.
     *
     * <p>The question a receiver actually has to answer. A string comparison against a pinned
     * version rejects the next release of a message it fully supports; this compares the family and
     * the variant, which is what "the same message" means.
     */
    public boolean isSameMessageAs(MessageType other) {
        return other != null
                && businessArea.equals(other.businessArea)
                && functionality == other.functionality
                && variant == other.variant;
    }

    /** Whether this is a later version of the same message. */
    public boolean isNewerThan(MessageType other) {
        return isSameMessageAs(other) && version > other.version;
    }

    /** The catalogued definition, when this is a message the table carries. */
    public Optional<Definition> definition() {
        return Optional.ofNullable(CATALOGUE.get(family()));
    }

    /** The message's name in the registry, such as {@code FIToFICustomerCreditTransfer}. */
    public Optional<String> messageName() {
        return definition().map(Definition::name);
    }

    /**
     * The MT message this one replaces, when there is one.
     *
     * <p>Message-level equivalence only. Whether a particular instance survives translation is a
     * different question, and {@link MtTranslator} answers it by reporting what it drops.
     */
    public Optional<String> replacesMt() {
        return definition().map(Definition::replacesMt);
    }

    /** Every message family the catalogue carries. */
    public static List<String> catalogued() {
        return List.copyOf(CATALOGUE.keySet());
    }

    /** Looks up a family, such as {@code pacs.008}, without needing a version. */
    public static Optional<Definition> describe(String family) {
        return Optional.ofNullable(CATALOGUE.get(family));
    }

    @Override
    public String toString() {
        return messageName().map(name -> identifier() + " (" + name + ")").orElse(identifier());
    }
}
