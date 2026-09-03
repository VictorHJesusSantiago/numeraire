package com.numeraire.iso20022;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MessageTypeTest {

    @Test
    @DisplayName("the identifier is four fields, not a filename")
    void itIsAStructure() {
        MessageType type = MessageType.parse("pacs.008.001.08");

        assertEquals("pacs", type.businessArea());
        assertEquals(8, type.functionality());
        assertEquals(1, type.variant());
        assertEquals(8, type.version());
        assertEquals("pacs.008.001.08", type.identifier());
        assertEquals("pacs.008", type.family());
    }

    @Test
    @DisplayName("a newer version of a supported message is the same message")
    void versionsDoNotBreakSupport() {
        // The production question. A receiver that string-compares against a pinned version rejects
        // the next release of a message it fully supports.
        MessageType supported = MessageType.parse("pacs.008.001.08");
        MessageType newer = MessageType.parse("pacs.008.001.09");

        assertFalse(supported.identifier().equals(newer.identifier()));
        assertTrue(supported.isSameMessageAs(newer));
        assertTrue(newer.isNewerThan(supported));
        assertFalse(supported.isNewerThan(newer));
    }

    @Test
    @DisplayName("a different variant is a different message, not a newer one")
    void variantsAreNotVersions() {
        MessageType first = MessageType.parse("pacs.008.001.08");
        MessageType other = MessageType.parse("pacs.008.002.08");

        assertFalse(first.isSameMessageAs(other));
        assertFalse(other.isNewerThan(first));
    }

    @Test
    @DisplayName("an instruction is not a settlement, however alike they look")
    void painIsNotPacs() {
        // A pain.001 is a customer asking; a pacs.008 is banks doing. Routing on shape rather than
        // on the business area settles an instruction nobody authorised.
        assertTrue(MessageType.parse("pacs.008.001.08").isInterbankSettlement());
        assertTrue(MessageType.parse("pacs.009.001.08").isInterbankSettlement());

        assertFalse(MessageType.parse("pain.001.001.09").isInterbankSettlement());
        assertFalse(MessageType.parse("camt.053.001.08").isInterbankSettlement());
    }

    @Test
    @DisplayName("only the pacs family settles")
    void settlementIsExactlyOneArea() {
        for (MessageType.BusinessArea area : MessageType.BusinessArea.values()) {
            assertEquals(area == MessageType.BusinessArea.PACS, area.isInterbankSettlement(),
                    area.toString());
        }
    }

    @Test
    @DisplayName("the catalogue names the message and the MT it replaces")
    void catalogueLookup() {
        MessageType transfer = MessageType.parse("pacs.008.001.08");
        assertEquals("FIToFICustomerCreditTransfer", transfer.messageName().orElseThrow());
        assertEquals("MT103", transfer.replacesMt().orElseThrow());

        assertEquals("MT940", MessageType.parse("camt.053.001.08").replacesMt().orElseThrow());
        assertEquals("MT942", MessageType.parse("camt.052.001.08").replacesMt().orElseThrow());
        assertEquals("MT202", MessageType.parse("pacs.009.001.08").replacesMt().orElseThrow());
        assertEquals("MT101", MessageType.parse("pain.001.001.09").replacesMt().orElseThrow());
    }

    @Test
    @DisplayName("a message with no MT ancestor says so rather than inventing one")
    void notEverythingHasAnMt() {
        // pain.008 has no MT equivalent: SEPA direct debit initiation never existed as an MT.
        assertTrue(MessageType.parse("pain.008.001.08").definition().isPresent());
        assertTrue(MessageType.parse("pain.008.001.08").replacesMt().isEmpty());
        assertTrue(MessageType.parse("pacs.002.001.10").replacesMt().isEmpty());
    }

    @Test
    @DisplayName("the lookup works from the family, without needing a version")
    void familyLookup() {
        assertEquals("BankToCustomerStatement",
                MessageType.describe("camt.053").orElseThrow().name());
        assertTrue(MessageType.describe("camt.999").isEmpty());
    }

    @Test
    @DisplayName("an uncatalogued message still parses and compares")
    void unknownMessagesStillWork() {
        // The catalogue is not the parser. A message this table has never heard of is still a
        // structured identifier, and versions of it still compare.
        MessageType unknown = MessageType.parse("sese.023.001.09");

        assertEquals("sese.023", unknown.family());
        assertTrue(unknown.definition().isEmpty());
        assertTrue(unknown.messageName().isEmpty());
        assertFalse(unknown.isInterbankSettlement());
        assertTrue(MessageType.parse("sese.023.001.10").isNewerThan(unknown));
    }

    @Test
    @DisplayName("an identifier missing its version is refused rather than half-parsed")
    void parsingIsStrict() {
        // A loose parse produces a message type that cannot be compared against anything.
        assertThrows(IllegalArgumentException.class, () -> MessageType.parse("pacs.008"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.parse("pacs.008.001"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.parse("PACS.008.001.08"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.parse("pacs.8.1.8"));
        assertThrows(IllegalArgumentException.class, () -> MessageType.parse(null));
    }

    @Test
    @DisplayName("every catalogued message round-trips through its own identifier")
    void roundTrip() {
        Set<String> seen = new HashSet<>();
        for (String family : MessageType.catalogued()) {
            assertTrue(seen.add(family), "duplicate " + family);

            MessageType type = MessageType.parse(family + ".001.08");
            assertEquals(family, type.family());
            assertEquals(type, MessageType.parse(type.identifier()));
            assertTrue(type.definition().isPresent(), family);
            assertTrue(type.area().isPresent(), family);
        }
        assertTrue(seen.size() > 25, "the catalogue is thin: " + seen.size());
    }

    @Test
    @DisplayName("the messages this platform actually produces are in the catalogue")
    void selfConsistency() {
        // The check that matters: what this codebase emits is described by its own table, and is
        // classified the way the rest of the codebase treats it.
        for (String family : new String[] {"pacs.008", "pacs.002", "pacs.004", "camt.053", "camt.054"}) {
            MessageType type = MessageType.parse(family + ".001.08");
            assertTrue(type.messageName().isPresent(), family);
            assertEquals(family.startsWith("pacs"), type.isInterbankSettlement(), family);
        }
    }
}
