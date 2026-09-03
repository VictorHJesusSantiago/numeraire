package com.numeraire.ach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AddendaTest {

    @Test
    @DisplayName("CTX carries a remittance advice and CCD carries one line")
    void ctxIsWhyItExists() {
        // A supplier receiving a payment for the exact total of four invoices has no way to know
        // which four. This is the difference that decides whether they can apply cash.
        assertEquals(9_999, Addenda.maximumFor(SecCode.CTX));
        assertEquals(1, Addenda.maximumFor(SecCode.CCD));
        assertEquals(1, Addenda.maximumFor(SecCode.PPD));

        assertTrue(Addenda.supportsMultipleInvoices(SecCode.CTX));
        assertFalse(Addenda.supportsMultipleInvoices(SecCode.CCD));
    }

    @Test
    @DisplayName("a long advice is split across records rather than truncated")
    void splitRatherThanTruncate() {
        // A reference cut off at eighty characters identifies nothing, and the supplier is back to
        // applying cash by hand.
        String advice = "INV-4471 R$12.500,00; INV-4472 R$3.200,00; INV-4473 R$890,00; "
                + "INV-4474 R$15.750,00; INV-4475 R$2.100,00";
        assertTrue(advice.length() > Addenda.PAYLOAD_LENGTH);

        List<Addenda> records = Addenda.split(advice, SecCode.CTX, 1);

        assertEquals(2, records.size());
        assertEquals(advice, Addenda.reassemble(records), "nothing was lost");
        assertEquals(1, records.get(0).sequenceNumber());
        assertEquals(2, records.get(1).sequenceNumber());
    }

    @Test
    @DisplayName("a multi-invoice advice sent as CCD is refused, and the message says why")
    void ccdCannotCarryIt() {
        // The commonest reason a supplier cannot apply cash automatically: the format supports it
        // and the sender chose not to use it.
        String advice = "X".repeat(200);

        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                () -> Addenda.split(advice, SecCode.CCD, 1));
        assertTrue(refusal.getMessage().contains("sent as CTX"), refusal.getMessage());
    }

    @Test
    @DisplayName("a single reference fits one record on any class")
    void shortAdviceFitsAnywhere() {
        List<Addenda> records = Addenda.split("INV-4471", SecCode.PPD, 1);

        assertEquals(1, records.size());
        assertEquals("INV-4471", Addenda.reassemble(records));
    }

    @Test
    @DisplayName("an empty advice still produces one record rather than none")
    void emptyAdvice() {
        assertEquals(1, Addenda.split("", SecCode.CCD, 1).size());
    }

    @Test
    @DisplayName("the record is 94 characters like every other")
    void recordLength() {
        String rendered = Addenda.remittance("INV-4471", 1, 7).render();

        assertEquals(94, rendered.length(), rendered);
        assertTrue(rendered.startsWith("705"), "type 7, addenda type 05");
        assertTrue(rendered.contains("INV-4471"));
        assertTrue(rendered.endsWith("00010000007"), rendered);
    }

    @Test
    @DisplayName("a payload longer than the field is refused when it is built")
    void payloadLength() {
        assertThrows(IllegalArgumentException.class,
                () -> Addenda.remittance("X".repeat(81), 1, 1));
    }

    @Test
    @DisplayName("addenda are numbered from one")
    void sequenceStartsAtOne() {
        assertThrows(IllegalArgumentException.class, () -> Addenda.remittance("X", 0, 1));
    }

    @Test
    @DisplayName("reassembly is by sequence, not by the order the records arrived")
    void reassemblyIsOrdered() {
        List<Addenda> outOfOrder = List.of(
                Addenda.remittance("SECOND", 2, 1),
                Addenda.remittance("FIRST", 1, 1));

        assertEquals("FIRSTSECOND", Addenda.reassemble(outOfOrder));
    }
}
