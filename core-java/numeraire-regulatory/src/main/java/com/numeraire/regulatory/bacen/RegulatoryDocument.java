package com.numeraire.regulatory.bacen;

import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A CADOC document: one of the returns every Brazilian institution files with BACEN.
 *
 * <p>The documents are not independent reports. They are different views of the same balance sheet,
 * and <b>BACEN reconciles them against each other</b>. The credit portfolio in document 3040 must
 * agree with the credit balance in the accounting document 4010; the capital in 2061 must be
 * derivable from 4010. An institution that files two documents that disagree receives a query, and
 * repeated disagreement is a supervisory finding in its own right.
 *
 * <p>That is why a reporting system that generates each document from its own query is wrong even
 * when every query is right: the documents drift because they were run at different moments against
 * a moving ledger. The fix is one extraction at one instant, and every document derived from it.
 *
 * <p>The deadlines are short and they are not negotiable. Late filing is an infraction with a fine
 * attached, and the fine is per document per day.
 */
public final class RegulatoryDocument {

    private final DocumentType type;
    private final LocalDate referenceDate;
    private final String institutionCode;
    private final Map<String, Money> lines = new LinkedHashMap<>();

    /** The documents this platform can produce. */
    public enum DocumentType {

        /** Balancete patronizado: the standardised trial balance. Monthly. */
        BALANCETE("4010", 10, "Balancete patrimonial"),

        /** Credit risk by operation. Monthly, and the largest by volume. */
        CREDIT_RISK("3040", 15, "Documento de risco de credito"),

        /** Capital adequacy. Monthly. */
        CAPITAL("2061", 20, "Demonstrativo de limites operacionais"),

        /** Liquidity ratios. Monthly. */
        LIQUIDITY("2160", 20, "Indicadores de liquidez"),

        /** Reserve requirement. Every two weeks. */
        RESERVES("2011", 5, "Recolhimento compulsorio");

        private final String code;
        private final int daysAfterReference;
        private final String description;

        DocumentType(String code, int daysAfterReference, String description) {
            this.code = code;
            this.daysAfterReference = daysAfterReference;
            this.description = description;
        }

        public String code() {
            return code;
        }

        public String description() {
            return description;
        }

        /** How many days after the reference date the document is due. */
        public int daysAfterReference() {
            return daysAfterReference;
        }

        public LocalDate deadlineFor(LocalDate referenceDate) {
            return referenceDate.plusDays(daysAfterReference);
        }
    }

    public RegulatoryDocument(
            DocumentType type, LocalDate referenceDate, String institutionCode) {
        this.type = Objects.requireNonNull(type, "type");
        this.referenceDate = Objects.requireNonNull(referenceDate, "referenceDate");
        this.institutionCode = Objects.requireNonNull(institutionCode, "institutionCode");
    }

    public RegulatoryDocument line(String account, Money amount) {
        lines.put(account, amount);
        return this;
    }

    public Money line(String account) {
        return lines.get(account);
    }

    public Map<String, Money> lines() {
        return new LinkedHashMap<>(lines);
    }

    public DocumentType type() {
        return type;
    }

    public LocalDate referenceDate() {
        return referenceDate;
    }

    public LocalDate deadline() {
        return type.deadlineFor(referenceDate);
    }

    public boolean isLate(LocalDate filedOn) {
        return filedOn.isAfter(deadline());
    }

    /** How many days late, which is what the fine is calculated on. */
    public long daysLate(LocalDate filedOn) {
        return Math.max(0, ChronoUnit.DAYS.between(deadline(), filedOn));
    }

    /**
     * Checks this document against another that reports the same figure.
     *
     * <p>The check BACEN performs. A reporting system that generates each document from its own
     * query is wrong even when every query is right, because the documents drift -- they were run
     * at different moments against a moving ledger.
     *
     * @param other the document that should agree
     * @param thisLine the line in this document
     * @param otherLine the line in the other
     */
    public Reconciliation reconcileAgainst(
            RegulatoryDocument other, String thisLine, String otherLine) {
        Money here = lines.get(thisLine);
        Money there = other.lines.get(otherLine);

        if (here == null || there == null) {
            return new Reconciliation(false, null,
                    "one of the documents does not carry the line: "
                            + (here == null ? thisLine : otherLine));
        }
        if (!referenceDate.equals(other.referenceDate)) {
            // Two documents for different dates are not expected to agree, and comparing them
            // produces a false finding that costs a day to explain.
            return new Reconciliation(false, null,
                    "the documents are for " + referenceDate + " and " + other.referenceDate);
        }

        Money difference = here.minus(there);
        return new Reconciliation(difference.isZero(), difference,
                difference.isZero()
                        ? null
                        : type.code() + "." + thisLine + " is " + here + " and "
                                + other.type.code() + "." + otherLine + " is " + there);
    }

    /** Whether two documents agree, and by how much they do not. */
    public record Reconciliation(boolean agrees, Money difference, String finding) {

        public boolean hasFinding() {
            return finding != null;
        }
    }

    /**
     * Renders the document as the fixed-layout file BACEN receives.
     *
     * <p>A header identifying the institution and the reference, one line per account, and a
     * trailer with the count. The count is computed rather than supplied, for the same reason every
     * other trailer in this codebase is.
     */
    public List<String> render() {
        List<String> records = new ArrayList<>();
        records.add(String.format("0%-8s%s%s",
                institutionCode, type.code(), referenceDate.toString().replace("-", "")));

        for (Map.Entry<String, Money> entry : lines.entrySet()) {
            records.add(String.format("1%-20s%018d",
                    entry.getKey(), entry.getValue().minorUnits()));
        }
        records.add(String.format("9%06d", lines.size()));
        return records;
    }

    @Override
    public String toString() {
        return "CADOC " + type.code() + " " + referenceDate + " (" + lines.size() + " lines, due "
                + deadline() + ")";
    }
}
