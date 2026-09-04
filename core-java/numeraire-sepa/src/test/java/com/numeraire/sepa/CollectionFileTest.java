package com.numeraire.sepa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.document.Iban;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CollectionFileTest {

    private static final LocalDate SUBMITTED = LocalDate.of(2026, 3, 10);
    private static final LocalDate DUE = LocalDate.of(2026, 3, 20);

    private static Money eur(String amount) {
        return Money.of(amount, Currencies.EUR);
    }

    private static Mandate mandate(String reference) {
        return Mandate.builder()
                .reference(reference)
                .creditorIdentifier("DE98ZZZ09999999999")
                .debtor("Hans Mueller", Iban.of("DE89370400440532013000"))
                .signedOn(LocalDate.of(2025, 1, 15))
                .build();
    }

    private static CollectionFile file() {
        return new CollectionFile("MSG-2026-069", "Aurora Energie GmbH",
                "DE98ZZZ09999999999", "DE89370400440532013000", SUBMITTED);
    }

    @Test
    @DisplayName("the control sum and the count come from the collections, not from the caller")
    void totalsAreDerived() {
        CollectionFile collectionFile = file()
                .add(new CollectionFile.Collection("E2E-1", mandate("MND-1"), eur("89.90"),
                        DUE, SequenceType.FRST, "Fatura 4471"), SUBMITTED)
                .add(new CollectionFile.Collection("E2E-2", mandate("MND-2"), eur("120.50"),
                        DUE, SequenceType.FRST, "Fatura 4472"), SUBMITTED);

        assertEquals(2, collectionFile.count());
        assertEquals(eur("210.40"), collectionFile.controlSum());
        assertTrue(collectionFile.render().contains("<CtrlSum>210.40</CtrlSum>"));
        assertTrue(collectionFile.render().contains("<NbOfTxs>2</NbOfTxs>"));
    }

    @Test
    @DisplayName("a collection without enough lead time is refused rather than delayed")
    void leadTimeIsEnforced() {
        // Not processed late -- rejected, and the creditor's cash flow moves by a week.
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> file().add(new CollectionFile.Collection("E2E-1", mandate("MND-1"),
                        eur("89.90"), SUBMITTED, SequenceType.FRST, null), SUBMITTED));

        assertTrue(refusal.getMessage().contains("rather than delayed"), refusal.getMessage());
    }

    @Test
    @DisplayName("a collection its own mandate would refuse never reaches the bank")
    void mandateIsCheckedBeforeSubmission() {
        // Checked here rather than left to the bank, because a rejection costs a week and the
        // reasons are all knowable in advance.
        Mandate cancelled = mandate("MND-3");
        cancelled.cancel(SUBMITTED.minusDays(1));

        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> file().add(new CollectionFile.Collection("E2E-1", cancelled,
                        eur("89.90"), DUE, SequenceType.FRST, null), SUBMITTED));

        assertTrue(refusal.getMessage().contains("cancelled"), refusal.getMessage());
    }

    @Test
    @DisplayName("collections group into batches by due date and sequence type")
    void batching() {
        // A bank processes a batch as a unit, so mixing due dates means the whole batch waits for
        // the latest one.
        Mandate used = mandate("MND-USED");
        used.recordCollection(SUBMITTED.minusMonths(1), SequenceType.FRST);

        CollectionFile collectionFile = file()
                .add(new CollectionFile.Collection("E2E-1", mandate("MND-1"), eur("10.00"),
                        DUE, SequenceType.FRST, null), SUBMITTED)
                .add(new CollectionFile.Collection("E2E-2", mandate("MND-2"), eur("20.00"),
                        DUE, SequenceType.FRST, null), SUBMITTED)
                .add(new CollectionFile.Collection("E2E-3", used, eur("30.00"),
                        DUE, SequenceType.RCUR, null), SUBMITTED)
                .add(new CollectionFile.Collection("E2E-4", mandate("MND-4"), eur("40.00"),
                        DUE.plusDays(5), SequenceType.FRST, null), SUBMITTED);

        assertEquals(3, collectionFile.batches().size(),
                "two sequence types on one date and one on another");
        assertEquals(2, collectionFile.batches().get(DUE + "/FRST").size());
    }

    @Test
    @DisplayName("the file carries the mandate reference and its signature date")
    void carriesTheMandate() {
        // The debtor's bank checks the collection against the mandate the customer gave, and the
        // reference is how it finds it.
        String xml = file()
                .add(new CollectionFile.Collection("E2E-1", mandate("MND-4471"), eur("89.90"),
                        DUE, SequenceType.FRST, "Fatura 4471"), SUBMITTED)
                .render();

        assertTrue(xml.contains("<MndtId>MND-4471</MndtId>"), xml);
        assertTrue(xml.contains("<DtOfSgntr>2025-01-15</DtOfSgntr>"), xml);
        assertTrue(xml.contains("<SeqTp>FRST</SeqTp>"), xml);
        assertTrue(xml.contains("DE89370400440532013000"), xml);
    }

    @Test
    @DisplayName("SEPA collects in euro and nothing else")
    void euroOnly() {
        assertThrows(IllegalArgumentException.class,
                () -> new CollectionFile.Collection("E2E-1", mandate("MND-1"),
                        Money.of("89.90", Currencies.GBP), DUE, SequenceType.FRST, null));
    }

    @Test
    @DisplayName("an empty file totals zero rather than failing")
    void emptyFile() {
        assertEquals(0, file().count());
        assertEquals(eur("0.00"), file().controlSum());
        assertTrue(file().render().contains("<NbOfTxs>0</NbOfTxs>"));
    }

    @Test
    @DisplayName("this is the corporate-to-bank message, not the interbank one")
    void isPain008() {
        assertTrue(file().render().contains("pain.008.001.08"), "not pacs.003");
        assertTrue(file().render().contains("<CstmrDrctDbtInitn>"));
    }
}
