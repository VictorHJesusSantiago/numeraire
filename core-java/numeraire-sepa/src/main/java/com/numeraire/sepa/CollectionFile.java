package com.numeraire.sepa;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * pain.008: the collection file a company sends its own bank to take money from its customers.
 *
 * <p>It is the corporate-to-bank half of direct debit, and it is a different message from the
 * pacs.003 that moves between banks. The distinction matters operationally: a creditor's system
 * produces pain.008, receives pain.002 telling it what its bank accepted, and never sees the
 * interbank traffic at all. A system built to emit pacs.003 has built the wrong message for the
 * only party it talks to.
 *
 * <p><b>The lead time is the constraint that shapes everything.</b> A collection has to reach the
 * debtor's bank a stated number of business days before the due date, and a file submitted late is
 * not processed late -- it is rejected, and the creditor's cash flow moves by a week. Since the
 * 2016 rulebook the lead time is one business day for both first and recurrent collections, which
 * simplified a scheme that previously required five for a first collection and two for the rest.
 *
 * <p>Collections are grouped by due date and sequence type, because a bank processes a batch as a
 * unit. Mixing due dates in one batch means the whole batch waits for the latest one.
 */
public final class CollectionFile {

    /** Business days a collection must be submitted before its due date. */
    public static final int LEAD_TIME_DAYS = 1;

    private final String messageId;
    private final String creditorName;
    private final String creditorIdentifier;
    private final String creditorIban;
    private final LocalDate created;
    private final List<Collection> collections = new ArrayList<>();

    /** One collection against one mandate. */
    public record Collection(
            String endToEndId,
            Mandate mandate,
            Money amount,
            LocalDate dueDate,
            SequenceType sequenceType,
            String remittanceInformation) {

        public Collection {
            Objects.requireNonNull(endToEndId, "endToEndId");
            Objects.requireNonNull(mandate, "mandate");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(dueDate, "dueDate");
            Objects.requireNonNull(sequenceType, "sequenceType");

            if (!amount.currency().equals(Currencies.EUR)) {
                throw new IllegalArgumentException("SEPA collects in euro: " + amount);
            }
            if (!amount.isPositive()) {
                throw new IllegalArgumentException("a collection is a positive amount");
            }
        }
    }

    public CollectionFile(
            String messageId, String creditorName, String creditorIdentifier,
            String creditorIban, LocalDate created) {
        this.messageId = Objects.requireNonNull(messageId, "messageId");
        this.creditorName = Objects.requireNonNull(creditorName, "creditorName");
        this.creditorIdentifier = Objects.requireNonNull(creditorIdentifier, "creditorIdentifier");
        this.creditorIban = Objects.requireNonNull(creditorIban, "creditorIban");
        this.created = Objects.requireNonNull(created, "created");
    }

    /**
     * Adds a collection, checking it against its own mandate.
     *
     * <p>Checked here rather than left to the bank, because a rejection costs the creditor a week
     * of cash flow and the reasons are all knowable in advance.
     */
    public CollectionFile add(Collection collection, LocalDate submittedOn) {
        Mandate.CollectionDecision decision = collection.mandate().mayCollect(
                collection.dueDate(),
                collection.sequenceType(),
                submittedOn.minusDays(collection.mandate().prenotificationDays()));

        if (decision.isRefused()) {
            throw new IllegalArgumentException("this collection would be rejected: "
                    + String.join("; ", decision.problems()));
        }

        long lead = ChronoUnit.DAYS.between(submittedOn, collection.dueDate());
        if (lead < LEAD_TIME_DAYS) {
            // Not processed late -- rejected, and the creditor's cash flow moves by a week.
            throw new IllegalArgumentException("a collection due " + collection.dueDate()
                    + " submitted on " + submittedOn + " has " + lead + " day(s) of lead time and "
                    + LEAD_TIME_DAYS + " is required; it would be rejected rather than delayed");
        }

        collections.add(collection);
        return this;
    }

    /**
     * The batches this file contains: one per due date and sequence type.
     *
     * <p>A bank processes a batch as a unit, so mixing due dates in one batch means the whole batch
     * waits for the latest one.
     */
    public Map<String, List<Collection>> batches() {
        Map<String, List<Collection>> batches = new LinkedHashMap<>();
        for (Collection collection : collections) {
            String key = collection.dueDate() + "/" + collection.sequenceType();
            batches.computeIfAbsent(key, unused -> new ArrayList<>()).add(collection);
        }
        return batches;
    }

    public Money controlSum() {
        Money total = Money.zero(Currencies.EUR);
        for (Collection collection : collections) {
            total = total.plus(collection.amount());
        }
        return total;
    }

    public int count() {
        return collections.size();
    }

    public List<Collection> collections() {
        return List.copyOf(collections);
    }

    /**
     * Renders the file.
     *
     * <p>The control sum and the count are computed from the collections, for the same reason every
     * other trailer in this codebase is: a figure supplied by the caller is a check that agrees
     * with the caller's mistake.
     */
    public String render() {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.008.001.08\">\n");
        xml.append("  <CstmrDrctDbtInitn>\n");
        xml.append("    <GrpHdr>\n");
        xml.append("      <MsgId>").append(messageId).append("</MsgId>\n");
        xml.append("      <CreDtTm>").append(created).append("T00:00:00Z</CreDtTm>\n");
        xml.append("      <NbOfTxs>").append(count()).append("</NbOfTxs>\n");
        xml.append("      <CtrlSum>").append(controlSum().toDecimal().toPlainString())
                .append("</CtrlSum>\n");
        xml.append("      <InitgPty><Nm>").append(creditorName).append("</Nm></InitgPty>\n");
        xml.append("    </GrpHdr>\n");

        int index = 1;
        for (Map.Entry<String, List<Collection>> batch : batches().entrySet()) {
            List<Collection> group = batch.getValue();
            Collection first = group.get(0);

            Money batchTotal = Money.zero(Currencies.EUR);
            for (Collection collection : group) {
                batchTotal = batchTotal.plus(collection.amount());
            }

            xml.append("    <PmtInf>\n");
            xml.append("      <PmtInfId>").append(messageId).append('-').append(index++)
                    .append("</PmtInfId>\n");
            xml.append("      <PmtMtd>DD</PmtMtd>\n");
            xml.append("      <NbOfTxs>").append(group.size()).append("</NbOfTxs>\n");
            xml.append("      <CtrlSum>").append(batchTotal.toDecimal().toPlainString())
                    .append("</CtrlSum>\n");
            xml.append("      <PmtTpInf><SeqTp>").append(first.sequenceType())
                    .append("</SeqTp></PmtTpInf>\n");
            xml.append("      <ReqdColltnDt>").append(first.dueDate())
                    .append("</ReqdColltnDt>\n");
            xml.append("      <Cdtr><Nm>").append(creditorName).append("</Nm></Cdtr>\n");
            xml.append("      <CdtrAcct><Id><IBAN>").append(creditorIban)
                    .append("</IBAN></Id></CdtrAcct>\n");

            for (Collection collection : group) {
                xml.append("      <DrctDbtTxInf>\n");
                xml.append("        <PmtId><EndToEndId>").append(collection.endToEndId())
                        .append("</EndToEndId></PmtId>\n");
                xml.append("        <InstdAmt Ccy=\"EUR\">")
                        .append(collection.amount().toDecimal().toPlainString())
                        .append("</InstdAmt>\n");
                xml.append("        <DrctDbtTx><MndtRltdInf>\n");
                xml.append("          <MndtId>").append(collection.mandate().uniqueReference())
                        .append("</MndtId>\n");
                xml.append("          <DtOfSgntr>").append(collection.mandate().signedOn())
                        .append("</DtOfSgntr>\n");
                xml.append("        </MndtRltdInf></DrctDbtTx>\n");
                xml.append("        <Dbtr><Nm>").append(collection.mandate().debtorName())
                        .append("</Nm></Dbtr>\n");
                xml.append("        <DbtrAcct><Id><IBAN>")
                        .append(collection.mandate().debtorAccount().value())
                        .append("</IBAN></Id></DbtrAcct>\n");
                if (collection.remittanceInformation() != null) {
                    xml.append("        <RmtInf><Ustrd>")
                            .append(collection.remittanceInformation())
                            .append("</Ustrd></RmtInf>\n");
                }
                xml.append("      </DrctDbtTxInf>\n");
            }
            xml.append("    </PmtInf>\n");
        }

        xml.append("  </CstmrDrctDbtInitn>\n");
        xml.append("</Document>\n");
        return xml.toString();
    }

    public String messageId() {
        return messageId;
    }

    public String creditorIdentifier() {
        return creditorIdentifier;
    }

    @Override
    public String toString() {
        return "pain.008[" + messageId + " " + count() + " collections, " + controlSum()
                + " in " + batches().size() + " batch(es)]";
    }
}
