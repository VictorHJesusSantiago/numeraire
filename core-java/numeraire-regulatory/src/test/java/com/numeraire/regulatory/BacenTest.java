package com.numeraire.regulatory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.regulatory.bacen.RegulatoryDocument;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BacenTest {

    private static final LocalDate REFERENCE = LocalDate.of(2026, 3, 31);

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    @Test
    @DisplayName("the documents are views of one balance sheet and must agree with each other")
    void documentsMustReconcile() {
        // BACEN reconciles them. An institution filing two documents that disagree receives a
        // query, and repeated disagreement is a supervisory finding.
        RegulatoryDocument accounting = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190")
                .line("1.6.0.00.00", brl("890000000.00"));

        RegulatoryDocument credit = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.CREDIT_RISK, REFERENCE, "60701190")
                .line("carteira-total", brl("890000000.00"));

        RegulatoryDocument.Reconciliation agreed =
                accounting.reconcileAgainst(credit, "1.6.0.00.00", "carteira-total");

        assertTrue(agreed.agrees());
        assertFalse(agreed.hasFinding());
    }

    @Test
    @DisplayName("a disagreement names both documents and the difference")
    void disagreementIsExplicit() {
        // The drift a reporting system produces when each document is generated from its own query
        // against a moving ledger.
        RegulatoryDocument accounting = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190")
                .line("1.6.0.00.00", brl("890000000.00"));

        RegulatoryDocument credit = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.CREDIT_RISK, REFERENCE, "60701190")
                .line("carteira-total", brl("889500000.00"));

        RegulatoryDocument.Reconciliation finding =
                accounting.reconcileAgainst(credit, "1.6.0.00.00", "carteira-total");

        assertFalse(finding.agrees());
        assertEquals(brl("500000.00"), finding.difference());
        assertTrue(finding.finding().contains("4010"), finding.finding());
        assertTrue(finding.finding().contains("3040"), finding.finding());
    }

    @Test
    @DisplayName("documents for different dates are not compared")
    void datesMustMatch() {
        // Comparing them produces a false finding that costs a day to explain.
        RegulatoryDocument march = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190")
                .line("1.6.0.00.00", brl("890000000.00"));
        RegulatoryDocument february = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE.minusMonths(1), "60701190")
                .line("1.6.0.00.00", brl("880000000.00"));

        RegulatoryDocument.Reconciliation result =
                march.reconcileAgainst(february, "1.6.0.00.00", "1.6.0.00.00");

        assertFalse(result.agrees());
        assertTrue(result.finding().contains("2026-02-28"), result.finding());
    }

    @Test
    @DisplayName("a missing line is reported rather than read as zero")
    void missingLines() {
        RegulatoryDocument accounting = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190")
                .line("1.6.0.00.00", brl("890000000.00"));
        RegulatoryDocument empty = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.CREDIT_RISK, REFERENCE, "60701190");

        RegulatoryDocument.Reconciliation result =
                accounting.reconcileAgainst(empty, "1.6.0.00.00", "carteira-total");

        assertFalse(result.agrees());
        assertTrue(result.finding().contains("carteira-total"));
    }

    @Test
    @DisplayName("each document has its own deadline and the fine is per day")
    void deadlines() {
        RegulatoryDocument balancete = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190");
        RegulatoryDocument capital = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.CAPITAL, REFERENCE, "60701190");

        assertEquals(REFERENCE.plusDays(10), balancete.deadline());
        assertEquals(REFERENCE.plusDays(20), capital.deadline());

        assertFalse(balancete.isLate(REFERENCE.plusDays(10)));
        assertTrue(balancete.isLate(REFERENCE.plusDays(11)));
        assertEquals(5, balancete.daysLate(REFERENCE.plusDays(15)));
        assertEquals(0, balancete.daysLate(REFERENCE.plusDays(3)));
    }

    @Test
    @DisplayName("the reserve document is filed fortnightly and soonest of all")
    void reserveDocumentIsTightest() {
        assertEquals(5, RegulatoryDocument.DocumentType.RESERVES.daysAfterReference());
        assertTrue(RegulatoryDocument.DocumentType.RESERVES.daysAfterReference()
                < RegulatoryDocument.DocumentType.BALANCETE.daysAfterReference());
    }

    @Test
    @DisplayName("the file carries a header, the lines and a computed trailer")
    void renders() {
        RegulatoryDocument document = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.BALANCETE, REFERENCE, "60701190")
                .line("1.1.0.00.00", brl("50000000.00"))
                .line("1.6.0.00.00", brl("890000000.00"));

        List<String> records = document.render();

        assertEquals(4, records.size(), "header, two lines, trailer");
        assertTrue(records.get(0).startsWith("060701190"), records.get(0));
        assertTrue(records.get(0).contains("20260331"), records.get(0));
        assertTrue(records.get(1).startsWith("1"));
        assertEquals("9000002", records.get(3), "the count is computed, not supplied");
    }

    @Test
    @DisplayName("the capital document can be derived from the ratios this platform computes")
    void feedsFromTheCapitalCalculation() {
        // The point of the documents agreeing: the figure in 2061 comes from the same calculation
        // the bank manages itself against, rather than from a separate query.
        CapitalAdequacy adequacy = new CapitalAdequacy(
                brl("100000000.00"), brl("20000000.00"), brl("30000000.00"),
                brl("1000000000.00"), brl("2000000000.00"));

        RegulatoryDocument capital = new RegulatoryDocument(
                RegulatoryDocument.DocumentType.CAPITAL, REFERENCE, "60701190")
                .line("cet1", adequacy.commonEquityTier1())
                .line("rwa", adequacy.riskWeightedAssets());

        assertEquals(brl("100000000.00"), capital.line("cet1"));
        assertEquals(brl("1000000000.00"), capital.line("rwa"));
    }
}
