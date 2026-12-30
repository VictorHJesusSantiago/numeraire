package com.numeraire.iso20022;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.iso20022.xml.XmlElement;
import com.numeraire.iso20022.xml.XmlParser;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * pain.001: a customer telling their bank to pay. An <b>instruction</b>, not a settlement.
 *
 * <p>This is the other side of the {@code pain}/{@code pacs} boundary that {@link MessageType}
 * guards. A pain.001 looks a great deal like a pacs.008 — same parties, same amounts, similar
 * element names — and it means something entirely different. Nothing has moved. The customer has
 * asked, the bank has not yet agreed, and every one of these instructions can still be rejected for
 * insufficient funds, for a failed authorisation, or because the customer cancels it before the
 * execution date arrives.
 *
 * <p>Three things follow from that, and all three are places implementations go wrong:
 *
 * <ul>
 *   <li><b>The date is a request, not a fact.</b> {@code ReqdExctnDt} is when the customer would
 *       like it to happen and can be days or weeks ahead. A pacs.008's settlement date is when
 *       money actually moves. Treating one as the other either books a payment that has not
 *       happened or loses the customer's chosen date entirely.
 *   <li><b>The file is a batch and the batch has a control sum.</b> The header states how many
 *       transactions and what they add up to, and the bank checks both before doing anything. This
 *       class computes them from the transactions rather than accepting them as input, because a
 *       control sum a caller can set is a control sum that can disagree with the file it describes
 *       — which is precisely the corruption it exists to detect.
 *   <li><b>Batch booking changes the customer's statement.</b> {@code true} produces one
 *       consolidated debit, {@code false} produces one debit per transaction. Neither is wrong, and
 *       a company reconciling per-invoice against a consolidated debit will never balance.
 * </ul>
 */
public record Pain001(
        String messageId,
        Instant createdAt,
        String initiatingParty,
        String paymentInformationId,
        LocalDate requestedExecutionDate,
        String debtorName,
        String debtorAccount,
        String debtorAgent,
        boolean batchBooking,
        List<Instruction> instructions) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pain.001.001.09";

    /** One payment the customer is asking for. */
    public record Instruction(
            String instructionId,
            String endToEndId,
            Money amount,
            String creditorName,
            String creditorAccount,
            String creditorAgent,
            String remittanceInformation) {

        public Instruction {
            Objects.requireNonNull(endToEndId, "endToEndId");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(creditorName, "creditorName");

            if (!amount.isPositive()) {
                throw new IllegalArgumentException(
                        "an instruction pays a positive amount and this is " + amount);
            }
        }
    }

    public Pain001 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(requestedExecutionDate, "requestedExecutionDate");
        Objects.requireNonNull(debtorName, "debtorName");
        Objects.requireNonNull(instructions, "instructions");

        if (instructions.isEmpty()) {
            throw new IllegalArgumentException("an instruction file with no instructions pays nobody");
        }
        instructions = List.copyOf(instructions);

        // Every transaction in one payment information block settles from one account, so they
        // share a currency. A mixed block is two blocks that were merged by mistake.
        Money first = instructions.get(0).amount();
        for (Instruction instruction : instructions) {
            if (!instruction.amount().hasSameCurrencyAs(first)) {
                throw new IllegalArgumentException(
                        "one payment information block debits one account and so carries one "
                                + "currency; found " + first.currency().code() + " and "
                                + instruction.amount().currency().code());
            }
        }

        long distinct = instructions.stream().map(Instruction::endToEndId).distinct().count();
        if (distinct != instructions.size()) {
            // The end-to-end identifier is what the customer will use to ask about a payment, and
            // what the status report will quote back. Two payments sharing one is a status report
            // nobody can act on.
            throw new IllegalArgumentException(
                    "two instructions share an end-to-end identifier; the status report would be "
                            + "ambiguous about which payment it refers to");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "PAIN-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String initiatingParty;
        private String paymentInformationId = "PMTINF-1";
        private LocalDate requestedExecutionDate;
        private String debtorName;
        private String debtorAccount;
        private String debtorAgent;
        private boolean batchBooking = true;
        private final List<Instruction> instructions = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder initiatingParty(String initiatingParty) {
            this.initiatingParty = initiatingParty;
            return this;
        }

        public Builder paymentInformationId(String id) {
            this.paymentInformationId = id;
            return this;
        }

        /** When the customer would like this executed. A request, and possibly weeks ahead. */
        public Builder requestedExecutionDate(LocalDate date) {
            this.requestedExecutionDate = date;
            return this;
        }

        public Builder debtor(String name, String account, String agent) {
            this.debtorName = name;
            this.debtorAccount = account;
            this.debtorAgent = agent;
            return this;
        }

        /**
         * Whether the bank posts one consolidated debit or one per transaction.
         *
         * <p>Not a formatting preference: it decides what the customer's statement looks like, and
         * a company reconciling per invoice against a consolidated debit will never balance.
         */
        public Builder batchBooking(boolean batchBooking) {
            this.batchBooking = batchBooking;
            return this;
        }

        public Builder pay(String endToEndId, Money amount, String creditorName,
                String creditorAccount, String creditorAgent, String remittance) {
            instructions.add(new Instruction("INSTR-" + (instructions.size() + 1), endToEndId,
                    amount, creditorName, creditorAccount, creditorAgent, remittance));
            return this;
        }

        public Builder pay(Instruction instruction) {
            instructions.add(instruction);
            return this;
        }

        public Pain001 build() {
            return new Pain001(messageId, createdAt, initiatingParty, paymentInformationId,
                    requestedExecutionDate, debtorName, debtorAccount, debtorAgent, batchBooking,
                    instructions);
        }
    }

    /** How many payments the file asks for. */
    public int numberOfTransactions() {
        return instructions.size();
    }

    /**
     * What the file adds up to.
     *
     * <p>Computed, never stored. A control sum a caller can set is one that can disagree with the
     * file it describes, which is the exact corruption it exists to detect.
     */
    public Money controlSum() {
        Money total = Money.zero(instructions.get(0).amount().currency());
        for (Instruction instruction : instructions) {
            total = total.plus(instruction.amount());
        }
        return total;
    }

    /**
     * Whether this instruction is for a future date.
     *
     * <p>Worth asking separately, because a future-dated file can still be cancelled and must not
     * be reported to the customer as if it had been paid.
     */
    public boolean isFutureDated(LocalDate today) {
        return requestedExecutionDate.isAfter(today);
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> transactions = new ArrayList<>();
        for (Instruction instruction : instructions) {
            List<XmlElement> parts = new ArrayList<>();
            parts.add(XmlElement.parent("PmtId",
                    XmlElement.of("InstrId", instruction.instructionId()),
                    XmlElement.of("EndToEndId", instruction.endToEndId())));
            parts.add(XmlElement.parent("Amt",
                    XmlElement.of("InstdAmt", instruction.amount().toDecimal().toPlainString(),
                            "Ccy", instruction.amount().currency().code())));
            if (instruction.creditorAgent() != null) {
                parts.add(XmlElement.parent("CdtrAgt",
                        XmlElement.parent("FinInstnId",
                                XmlElement.of("BICFI", instruction.creditorAgent()))));
            }
            parts.add(XmlElement.parent("Cdtr", XmlElement.of("Nm", instruction.creditorName())));
            if (instruction.creditorAccount() != null) {
                parts.add(XmlElement.parent("CdtrAcct",
                        XmlElement.parent("Id", XmlElement.of("IBAN", instruction.creditorAccount()))));
            }
            if (instruction.remittanceInformation() != null) {
                parts.add(XmlElement.parent("RmtInf",
                        XmlElement.of("Ustrd", instruction.remittanceInformation())));
            }
            transactions.add(XmlElement.parent("CdtTrfTxInf", parts));
        }

        List<XmlElement> paymentInformation = new ArrayList<>();
        paymentInformation.add(XmlElement.of("PmtInfId", paymentInformationId));
        paymentInformation.add(XmlElement.of("PmtMtd", "TRF"));
        paymentInformation.add(XmlElement.of("BtchBookg", Boolean.toString(batchBooking)));
        paymentInformation.add(XmlElement.of("NbOfTxs", String.valueOf(numberOfTransactions())));
        paymentInformation.add(XmlElement.of("CtrlSum", controlSum().toDecimal().toPlainString()));
        paymentInformation.add(XmlElement.of("ReqdExctnDt", requestedExecutionDate.toString()));
        paymentInformation.add(XmlElement.parent("Dbtr", XmlElement.of("Nm", debtorName)));
        if (debtorAccount != null) {
            paymentInformation.add(XmlElement.parent("DbtrAcct",
                    XmlElement.parent("Id", XmlElement.of("IBAN", debtorAccount))));
        }
        if (debtorAgent != null) {
            paymentInformation.add(XmlElement.parent("DbtrAgt",
                    XmlElement.parent("FinInstnId", XmlElement.of("BICFI", debtorAgent))));
        }
        paymentInformation.addAll(transactions);

        XmlElement body = XmlElement.parent("CstmrCdtTrfInitn",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString()),
                        XmlElement.of("NbOfTxs", String.valueOf(numberOfTransactions())),
                        XmlElement.of("CtrlSum", controlSum().toDecimal().toPlainString()),
                        initiatingParty == null
                                ? null
                                : XmlElement.parent("InitgPty",
                                        XmlElement.of("Nm", initiatingParty))),
                XmlElement.parent("PmtInf", paymentInformation));

        return new XmlElement("Document", Map.of("xmlns", NAMESPACE), null, List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Pain001 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("CstmrCdtTrfInitn").orElseThrow(
                () -> new IllegalArgumentException("not a pain.001: no CstmrCdtTrfInitn element"));
        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a pain.001 needs a group header"));
        XmlElement information = body.child("PmtInf").orElseThrow(
                () -> new IllegalArgumentException("a pain.001 needs a payment information block"));

        List<Instruction> instructions = new ArrayList<>();
        for (XmlElement transaction : information.childrenNamed("CdtTrfTxInf")) {
            XmlElement amount = transaction.path("Amt", "InstdAmt").orElseThrow(
                    () -> new IllegalArgumentException("an instruction states its amount"));
            instructions.add(new Instruction(
                    transaction.textAt("PmtId", "InstrId").orElse(null),
                    transaction.requireTextAt("PmtId", "EndToEndId"),
                    Money.of(new BigDecimal(amount.text()),
                            Currencies.of(amount.attribute("Ccy").orElseThrow(
                                    () -> new IllegalArgumentException(
                                            "an amount without its currency is a number, not money")))),
                    transaction.requireTextAt("Cdtr", "Nm"),
                    transaction.textAt("CdtrAcct", "Id", "IBAN").orElse(null),
                    transaction.textAt("CdtrAgt", "FinInstnId", "BICFI").orElse(null),
                    transaction.textAt("RmtInf", "Ustrd").orElse(null)));
        }

        Pain001 parsed = new Pain001(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                header.textAt("InitgPty", "Nm").orElse(null),
                information.requireTextAt("PmtInfId"),
                LocalDate.parse(information.requireTextAt("ReqdExctnDt")),
                information.requireTextAt("Dbtr", "Nm"),
                information.textAt("DbtrAcct", "Id", "IBAN").orElse(null),
                information.textAt("DbtrAgt", "FinInstnId", "BICFI").orElse(null),
                Boolean.parseBoolean(information.textAt("BtchBookg").orElse("true")),
                instructions);

        // The whole reason the header carries these: a file whose stated totals disagree with its
        // own contents lost or gained a transaction in transit, and the bank must not act on it.
        String declaredCount = header.textAt("NbOfTxs").orElse(null);
        if (declaredCount != null && Integer.parseInt(declaredCount) != parsed.numberOfTransactions()) {
            throw new IllegalArgumentException(
                    "the header declares " + declaredCount + " transactions and the file holds "
                            + parsed.numberOfTransactions() + "; the file is incomplete");
        }
        String declaredSum = header.textAt("CtrlSum").orElse(null);
        if (declaredSum != null) {
            BigDecimal actual = parsed.controlSum().toDecimal();
            if (new BigDecimal(declaredSum).compareTo(actual) != 0) {
                throw new IllegalArgumentException(
                        "the header declares a control sum of " + declaredSum + " and the file adds"
                                + " up to " + actual.toPlainString() + "; an amount was altered");
            }
        }
        return parsed;
    }

    @Override
    public String toString() {
        return "pain.001 " + messageId + ": " + numberOfTransactions() + " instructions totalling "
                + controlSum() + " for " + requestedExecutionDate;
    }
}
