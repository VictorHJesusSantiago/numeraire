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
import java.util.Optional;

/**
 * pacs.009: a transfer between financial institutions, and the message that carries a <b>cover</b>.
 *
 * <p>The plain form is a bank paying another bank on its own account — settling a position, funding
 * a nostro, moving its own money. Nothing about it involves a customer, and it is the MT202 of the
 * ISO 20022 world.
 *
 * <p>The interesting form is the <b>cover payment</b>, and it exists because of a structural fact
 * about correspondent banking: when two banks have no account with each other, the customer payment
 * and the money that funds it travel by <i>different routes</i>. The pacs.008 goes directly to the
 * beneficiary's bank saying "pay your customer"; a pacs.009 COV goes through the correspondents
 * carrying the actual funds. Two messages, two paths, one payment.
 *
 * <p><b>Why that matters, and why COV exists at all.</b> Before the cover variant, the banks in the
 * middle saw only a bank-to-bank transfer with no customer information in it. They were moving
 * money on behalf of an underlying payer and beneficiary they could not see, which made sanctions
 * screening at the intermediaries impossible — the very point at which it is most needed. The COV
 * variant carries the underlying customer details precisely so the correspondents can screen them.
 *
 * <p>So this class enforces the rule that follows: <b>a cover payment must name both underlying
 * parties.</b> A COV with the customer fields empty is not a slightly incomplete message, it is the
 * exact defect the variant was introduced to eliminate, and it defeats screening at every bank in
 * the chain. It is refused here rather than sent.
 */
public record Pacs009(
        String messageId,
        Instant createdAt,
        String endToEndId,
        Money settlementAmount,
        LocalDate settlementDate,
        String debtorAgent,
        String creditorAgent,
        String intermediaryAgent,
        boolean cover,
        String underlyingDebtor,
        String underlyingCreditor,
        String underlyingEndToEndId,
        String instructionForCreditorAgent) {

    public static final String NAMESPACE = "urn:iso:std:iso:20022:tech:xsd:pacs.009.001.08";

    /** The variant, which the message identifier itself does not distinguish. */
    public static final String COVER_VARIANT = "COV";

    public Pacs009 {
        Objects.requireNonNull(messageId, "messageId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(endToEndId, "endToEndId");
        Objects.requireNonNull(settlementAmount, "settlementAmount");
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(creditorAgent, "creditorAgent");

        if (!settlementAmount.isPositive()) {
            throw new IllegalArgumentException(
                    "a transfer moves a positive amount and this is " + settlementAmount);
        }
        if (cover) {
            // The defect the COV variant was introduced to eliminate. Without the underlying
            // parties the correspondents are moving money for people they cannot see, and
            // screening fails at every bank in the chain.
            if (underlyingDebtor == null || underlyingDebtor.isBlank()
                    || underlyingCreditor == null || underlyingCreditor.isBlank()) {
                throw new IllegalArgumentException(
                        "a cover payment names the underlying payer and beneficiary; without them "
                                + "the correspondents cannot screen the parties they are moving "
                                + "money for, which is the whole reason the COV variant exists");
            }
        } else if (underlyingDebtor != null || underlyingCreditor != null) {
            // Underlying parties on a plain transfer means somebody meant to send a cover and did
            // not set the flag. The correspondents will treat it as a bank's own money.
            throw new IllegalArgumentException(
                    "underlying customers on a non-cover transfer; either this is a cover payment "
                            + "and should say so, or the customer details do not belong here");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String messageId = "PACS009-" + System.nanoTime();
        private Instant createdAt = Instant.now();
        private String endToEndId;
        private Money settlementAmount;
        private LocalDate settlementDate;
        private String debtorAgent;
        private String creditorAgent;
        private String intermediaryAgent;
        private boolean cover;
        private String underlyingDebtor;
        private String underlyingCreditor;
        private String underlyingEndToEndId;
        private String instructionForCreditorAgent;

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder endToEndId(String endToEndId) {
            this.endToEndId = endToEndId;
            return this;
        }

        public Builder amount(Money amount) {
            this.settlementAmount = amount;
            return this;
        }

        public Builder settlementDate(LocalDate settlementDate) {
            this.settlementDate = settlementDate;
            return this;
        }

        public Builder agents(String debtorAgent, String creditorAgent) {
            this.debtorAgent = debtorAgent;
            this.creditorAgent = creditorAgent;
            return this;
        }

        public Builder intermediary(String bic) {
            this.intermediaryAgent = bic;
            return this;
        }

        public Builder instruction(String instruction) {
            this.instructionForCreditorAgent = instruction;
            return this;
        }

        /**
         * Makes this a cover for an underlying customer payment.
         *
         * <p>Both parties are required, and the builder takes them together rather than one at a
         * time so that a half-filled cover cannot be expressed.
         */
        public Builder covering(String underlyingDebtor, String underlyingCreditor,
                String underlyingEndToEndId) {
            this.cover = true;
            this.underlyingDebtor = underlyingDebtor;
            this.underlyingCreditor = underlyingCreditor;
            this.underlyingEndToEndId = underlyingEndToEndId;
            return this;
        }

        /** Makes this the cover for a specific customer credit transfer. */
        public Builder covering(Pacs008 underlying) {
            return covering(underlying.debtorName(), underlying.creditorName(),
                    underlying.endToEndId());
        }

        public Pacs009 build() {
            return new Pacs009(messageId, createdAt, endToEndId, settlementAmount, settlementDate,
                    debtorAgent, creditorAgent, intermediaryAgent, cover, underlyingDebtor,
                    underlyingCreditor, underlyingEndToEndId, instructionForCreditorAgent);
        }
    }

    /** Whether this carries the funds for a customer payment travelling separately. */
    public boolean isCover() {
        return cover;
    }

    /**
     * The names a correspondent must screen.
     *
     * <p>On a plain transfer these are the two banks. On a cover they are the two banks <i>and</i>
     * the underlying customers — and it is the second pair that the variant exists to expose.
     */
    public List<String> namesToScreen() {
        List<String> names = new ArrayList<>();
        if (debtorAgent != null) {
            names.add(debtorAgent);
        }
        names.add(creditorAgent);
        if (cover) {
            names.add(underlyingDebtor);
            names.add(underlyingCreditor);
        }
        return List.copyOf(names);
    }

    /**
     * Whether this cover matches a given customer payment.
     *
     * <p>Matched on the underlying end-to-end identifier. The two messages travel separately and
     * arrive at different times, so pairing them is a real reconciliation problem rather than a
     * formality — and a cover that arrives without its pacs.008, or a pacs.008 whose cover never
     * comes, is money the beneficiary's bank has paid out and not been funded for.
     */
    public boolean covers(Pacs008 payment) {
        return cover && payment != null && payment.endToEndId().equals(underlyingEndToEndId);
    }

    /** The message identifier, which differs for the cover variant. */
    public String messageName() {
        return cover ? "pacs.009.001.08" + "." + COVER_VARIANT : "pacs.009.001.08";
    }

    public Optional<String> intermediary() {
        return Optional.ofNullable(intermediaryAgent);
    }

    // ------------------------------------------------------------------ the wire

    public XmlElement toXml() {
        List<XmlElement> transaction = new ArrayList<>();
        transaction.add(XmlElement.parent("PmtId", XmlElement.of("EndToEndId", endToEndId)));
        transaction.add(XmlElement.of("IntrBkSttlmAmt",
                settlementAmount.toDecimal().toPlainString(),
                "Ccy", settlementAmount.currency().code()));
        transaction.add(XmlElement.of("IntrBkSttlmDt", settlementDate.toString()));
        if (debtorAgent != null) {
            transaction.add(XmlElement.parent("Dbtr",
                    XmlElement.parent("FinInstnId", XmlElement.of("BICFI", debtorAgent))));
        }
        if (intermediaryAgent != null) {
            transaction.add(XmlElement.parent("IntrmyAgt1",
                    XmlElement.parent("FinInstnId", XmlElement.of("BICFI", intermediaryAgent))));
        }
        transaction.add(XmlElement.parent("Cdtr",
                XmlElement.parent("FinInstnId", XmlElement.of("BICFI", creditorAgent))));
        if (instructionForCreditorAgent != null) {
            transaction.add(XmlElement.parent("InstrForCdtrAgt",
                    XmlElement.of("InstrInf", instructionForCreditorAgent)));
        }
        if (cover) {
            transaction.add(XmlElement.parent("UndrlygCstmrCdtTrf",
                    XmlElement.parent("Dbtr", XmlElement.of("Nm", underlyingDebtor)),
                    XmlElement.parent("Cdtr", XmlElement.of("Nm", underlyingCreditor)),
                    underlyingEndToEndId == null
                            ? null
                            : XmlElement.parent("PmtId",
                                    XmlElement.of("EndToEndId", underlyingEndToEndId))));
        }

        XmlElement body = XmlElement.parent("FICdtTrf",
                XmlElement.parent("GrpHdr",
                        XmlElement.of("MsgId", messageId),
                        XmlElement.of("CreDtTm", createdAt.toString()),
                        XmlElement.of("NbOfTxs", "1")),
                XmlElement.parent("CdtTrfTxInf", transaction));

        return new XmlElement("Document", Map.of("xmlns", NAMESPACE), null, List.of(body));
    }

    public String render() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + toXml().render();
    }

    public static Pacs009 parse(String xml) {
        XmlElement document = XmlParser.parse(xml, NAMESPACE);
        XmlElement body = document.child("FICdtTrf").orElseThrow(
                () -> new IllegalArgumentException("not a pacs.009: no FICdtTrf element"));
        XmlElement header = body.child("GrpHdr").orElseThrow(
                () -> new IllegalArgumentException("a pacs.009 needs a group header"));
        XmlElement transaction = body.child("CdtTrfTxInf").orElseThrow(
                () -> new IllegalArgumentException("a pacs.009 needs a transaction"));

        XmlElement amount = transaction.child("IntrBkSttlmAmt").orElseThrow(
                () -> new IllegalArgumentException("the settlement amount is missing"));
        String currency = amount.attribute("Ccy").orElseThrow(
                () -> new IllegalArgumentException(
                        "an amount without its currency is a number, not money"));

        Optional<XmlElement> underlying = transaction.child("UndrlygCstmrCdtTrf");

        return new Pacs009(
                header.requireTextAt("MsgId"),
                Instant.parse(header.requireTextAt("CreDtTm")),
                transaction.requireTextAt("PmtId", "EndToEndId"),
                Money.of(new BigDecimal(amount.text()), Currencies.of(currency)),
                LocalDate.parse(transaction.requireTextAt("IntrBkSttlmDt")),
                transaction.textAt("Dbtr", "FinInstnId", "BICFI").orElse(null),
                transaction.requireTextAt("Cdtr", "FinInstnId", "BICFI"),
                transaction.textAt("IntrmyAgt1", "FinInstnId", "BICFI").orElse(null),
                underlying.isPresent(),
                underlying.flatMap(element -> element.textAt("Dbtr", "Nm")).orElse(null),
                underlying.flatMap(element -> element.textAt("Cdtr", "Nm")).orElse(null),
                underlying.flatMap(element -> element.textAt("PmtId", "EndToEndId")).orElse(null),
                transaction.textAt("InstrForCdtrAgt", "InstrInf").orElse(null));
    }

    @Override
    public String toString() {
        return (cover ? "pacs.009 COV " : "pacs.009 ") + endToEndId + " " + settlementAmount
                + " to " + creditorAgent;
    }
}
