package com.numeraire.swift;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TrailerTest {

    private static Mt103 payment(String reference) {
        return Mt103.builder()
                .from("ITAUBRSP").to("DEUTDEFF")
                .reference(reference)
                .valueDate(LocalDate.of(2026, 3, 10))
                .amount(Money.of("1234.56", Currencies.USD))
                .beneficiary("HANS MUELLER")
                .build();
    }

    @Test
    @DisplayName("the checksum covers blocks 2, 3 and 4 and not block 1")
    void blockOneIsExcluded() {
        // Every node rewrites block 1: it carries the sending terminal and the session. A checksum
        // covering it fails at the first hop, and the error points at the content rather than at
        // the header nobody thought about.
        String fromItau = payment("REF001").render();
        String fromAnotherTerminal = fromItau.replace(
                "{1:F01ITAUBRSPAXXX0000000000}", "{1:F01ITAUBRSPBXXX0000123456}");

        assertNotEquals(fromItau, fromAnotherTerminal, "the messages differ");
        assertEquals(Trailer.computeChecksum(fromItau),
                Trailer.computeChecksum(fromAnotherTerminal),
                "and the checksum does not, because it is the same message");
    }

    @Test
    @DisplayName("a change to the text changes the checksum")
    void contentIsCovered() {
        String original = payment("REF001").render();
        String altered = original.replace("1234,56", "9999,99");

        assertNotEquals(Trailer.computeChecksum(original), Trailer.computeChecksum(altered));
    }

    @Test
    @DisplayName("a sealed message verifies against its own trailer")
    void sealAndVerify() {
        String sealed = Trailer.seal(payment("REF001").render());

        assertTrue(sealed.contains("{5:{CHK:"));
        assertTrue(Trailer.verify(sealed));
    }

    @Test
    @DisplayName("a tampered message does not verify")
    void tamperingIsDetected() {
        String sealed = Trailer.seal(payment("REF001").render());
        String tampered = sealed.replace("1234,56", "9999,99");

        assertFalse(Trailer.verify(tampered));
    }

    @Test
    @DisplayName("a message with no trailer does not verify rather than passing by default")
    void missingTrailer() {
        assertFalse(Trailer.verify(payment("REF001").render()));
        assertTrue(Trailer.parse(payment("REF001").render()).isEmpty());
    }

    @Test
    @DisplayName("PDE says the receiver must check for a duplicate before acting")
    void possibleDuplicateEmission() {
        // A payment carrying PDE that is processed twice is a duplicate the sender explicitly
        // warned about.
        String rendered = payment("REF001").render();
        Trailer resent = Trailer.possibleDuplicate(rendered);

        assertTrue(resent.possibleDuplicateEmission());
        assertTrue(resent.requiresDuplicateCheck());
        assertTrue(resent.render().contains("{PDE:}"));

        assertFalse(Trailer.forMessage(rendered).requiresDuplicateCheck());
    }

    @Test
    @DisplayName("the trailer reads back with its flags")
    void roundTrips() {
        String rendered = payment("REF001").render();
        String sealed = rendered + Trailer.possibleDuplicate(rendered).render();

        Trailer parsed = Trailer.parse(sealed).orElseThrow();
        assertTrue(parsed.possibleDuplicateEmission());
        assertEquals(Trailer.computeChecksum(rendered), parsed.checksum());
        assertTrue(Trailer.verify(sealed));
    }

    @Test
    @DisplayName("the checksum is twelve hexadecimal characters")
    void checksumShape() {
        String checksum = Trailer.computeChecksum(payment("REF001").render());

        assertEquals(12, checksum.length());
        assertTrue(checksum.matches("[0-9A-F]{12}"), checksum);
        assertThrows(IllegalArgumentException.class,
                () -> new Trailer("TOOSHORT", false, false, null));
    }

    @Test
    @DisplayName("nested braces in block 3 do not truncate what the checksum covers")
    void handlesNestedBlocks() {
        MtMessage message = MtMessage.create("ITAUBRSP", "DEUTDEFF", "103", 'N')
                .userHeader("108", "MYREF123")
                .field("20", "REF001");

        String covered = Trailer.blocksTwoThreeAndFour(message.render());
        assertTrue(covered.contains("{108:MYREF123}"), covered);
        assertTrue(covered.contains(":20:REF001"), covered);
    }
}
