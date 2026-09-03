package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.iso8583.network.MastercardPds;
import com.numeraire.cards.iso8583.network.VisaPrivateFields;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PrivateFieldsTest {

    @Nested
    @DisplayName("Mastercard field 48, tag-length-value")
    class Pds {

        @Test
        @DisplayName("a run of subelements round-trips through its own rendering")
        void roundTrip() {
            MastercardPds pds = new MastercardPds()
                    .add("0023", "P")
                    .add("0148", "01")
                    .add("0170", "ACTIVE");

            // 0023|01|P then 0148|02|01 then 0170|06|ACTIVE, with no separators at all.
            String rendered = pds.render();
            assertEquals("002301P" + "014802" + "01" + "017006" + "ACTIVE", rendered);

            MastercardPds parsed = MastercardPds.parse(rendered);
            assertEquals(3, parsed.size());
            assertEquals("P", parsed.value("0023").orElseThrow());
            assertEquals("01", parsed.value("0148").orElseThrow());
            assertEquals("ACTIVE", parsed.value("0170").orElseThrow());
        }

        @Test
        @DisplayName("the length prefix says where the next tag begins")
        void lengthDrivesTheWalk() {
            // Tag 0023, length 01, value "P"; then tag 0148, length 02, value "01".
            MastercardPds parsed = MastercardPds.parse("002301P0148020" + "1");

            assertEquals(2, parsed.size());
            assertEquals("P", parsed.value("0023").orElseThrow());
            assertEquals("01", parsed.value("0148").orElseThrow());
        }

        @Test
        @DisplayName("a length running past the end rejects the whole run, not just the tail")
        void aWrongLengthPoisonsEverything() {
            // Once one length is wrong, every subsequent tag is read from the middle of somebody
            // else's value. A partial parse is not partial data, it is wrong data.
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> MastercardPds.parse("002399P"));

            assertTrue(error.getMessage().contains("declares 99 characters"), error.getMessage());
            assertTrue(error.getMessage().contains("rather than partially returned"),
                    error.getMessage());
        }

        @Test
        @DisplayName("a truncated entry is refused rather than guessed at")
        void truncatedEntry() {
            assertThrows(IllegalArgumentException.class, () -> MastercardPds.parse("00230"));
            assertThrows(IllegalArgumentException.class, () -> MastercardPds.parse("002"));
        }

        @Test
        @DisplayName("a tag that is not four digits is a misaligned stream")
        void malformedTag() {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> MastercardPds.parse("00X301P"));
            assertTrue(error.getMessage().contains("offset 0"), error.getMessage());
        }

        @Test
        @DisplayName("an unknown tag is carried through, because the length still says how far")
        void unknownTagsSurvive() {
            // The advantage of TLV over Visa's positional layout: a parser that has never heard of
            // tag 9999 still skips it correctly.
            MastercardPds parsed = MastercardPds.parse("999905HELLO002301P");

            assertEquals(2, parsed.size());
            assertEquals("HELLO", parsed.value("9999").orElseThrow());
            assertEquals("P", parsed.value("0023").orElseThrow());
            assertTrue(parsed.subelements().get(0).description().isEmpty());
            assertTrue(parsed.subelements().get(1).description().isPresent());
        }

        @Test
        @DisplayName("a tag may repeat and both values are kept")
        void repeatingTags() {
            MastercardPds parsed = MastercardPds.parse("010502AA010502BB");

            assertEquals(List.of("AA", "BB"), parsed.all("0105"));
            assertEquals("AA", parsed.value("0105").orElseThrow(), "value() gives the first");
        }

        @Test
        @DisplayName("a value too long for a two-digit length is refused, not cut")
        void valueCeiling() {
            assertThrows(IllegalArgumentException.class,
                    () -> new MastercardPds().add("0023", "X".repeat(100)));
            // Ninety-nine fits exactly.
            assertEquals(1, new MastercardPds().add("0023", "X".repeat(99)).size());
        }

        @Test
        @DisplayName("an empty field is an empty run, not an error")
        void emptyIsValid() {
            assertEquals(0, MastercardPds.parse("").size());
            assertEquals("", new MastercardPds().render());
        }

        @Test
        @DisplayName("the known tags are named and no two collide")
        void tagTable() {
            assertTrue(MastercardPds.knownTags().size() > 10);
            assertEquals("Merchant advice code", MastercardPds.knownTags().get("0148"));
            for (String tag : MastercardPds.knownTags().keySet()) {
                assertTrue(tag.matches("\\d{4}"), tag);
            }
        }
    }

    @Nested
    @DisplayName("Visa fields 62 and 63, positional")
    class VisaFields {

        @Test
        @DisplayName("subfields are read by name, from fixed positions")
        void positional() {
            String field62 = VisaPrivateFields.buildField62("A", "012345678901234", "9999");
            assertEquals(VisaPrivateFields.FIELD_62_LENGTH, field62.length());

            VisaPrivateFields parsed = VisaPrivateFields.field62(field62);
            assertEquals("A", parsed.get("authorisationCharacteristics"));
            assertEquals("012345678901234", parsed.get("transactionIdentifier"));
            assertEquals("9999", parsed.get("validationCode"));
        }

        @Test
        @DisplayName("a field of the wrong length is refused rather than read from the wrong places")
        void lengthIsTheGuard() {
            // The dangerous Visa failure: a positional parser given the wrong layout version does
            // not throw. It returns an authorisation code that is really part of a timestamp. So
            // the length is checked, and a mismatch is refused.
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> VisaPrivateFields.field62("TOOSHORT"));

            assertTrue(error.getMessage().contains("reports no error"), error.getMessage());
        }

        @Test
        @DisplayName("field 63 has its own layout, and it is not field 62's")
        void twoLayouts() {
            VisaPrivateFields field63 = VisaPrivateFields.field63("0001" + "0300" + "0002" + "0100");

            assertEquals("0001", field63.get("networkIdentificationCode"));
            assertEquals("0300", field63.get("timeZoneDifferential"));
            assertEquals("0002", field63.get("stipReasonCode"));

            // A field 62 subfield does not exist here, and asking is an error rather than an
            // out-of-range read.
            assertThrows(IllegalArgumentException.class, () -> field63.get("validationCode"));
        }

        @Test
        @DisplayName("the two fields have different lengths, so neither parses the other")
        void theyAreNotInterchangeable() {
            String field63 = "0001030000020100";
            assertEquals(VisaPrivateFields.FIELD_63_LENGTH, field63.length());
            assertThrows(IllegalArgumentException.class, () -> VisaPrivateFields.field62(field63));
        }

        @Test
        @DisplayName("a part too long for its subfield is refused rather than cut")
        void buildingRefusesOverflow() {
            // Cutting a transaction identifier breaks the link between the authorisation and its
            // clearing, which is the one thing field 62 exists to make possible.
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> VisaPrivateFields.buildField62("A", "0123456789012345678", "9999"));

            assertTrue(error.getMessage().contains("break the link"), error.getMessage());
        }

        @Test
        @DisplayName("short parts are padded to their own width")
        void padding() {
            String built = VisaPrivateFields.buildField62("A", "123", "");
            assertEquals(VisaPrivateFields.FIELD_62_LENGTH, built.length());

            VisaPrivateFields parsed = VisaPrivateFields.field62(built);
            assertEquals("123", parsed.trimmed("transactionIdentifier"));
            assertEquals("123            ", parsed.get("transactionIdentifier"));
            assertEquals("", parsed.trimmed("validationCode"));
        }

        @Test
        @DisplayName("the subfields tile their field exactly, with no gaps and no overlap")
        void theLayoutIsConsistent() {
            // A positional layout with a gap silently drops data and one with an overlap reads the
            // same characters as two fields. Both are the kind of error that never throws.
            for (var layout : List.of(VisaPrivateFields.field62Layout(),
                    VisaPrivateFields.field63Layout())) {
                int covered = layout.values().stream()
                        .mapToInt(VisaPrivateFields.Subfield::length)
                        .sum();
                int end = layout.values().stream()
                        .mapToInt(VisaPrivateFields.Subfield::end)
                        .max()
                        .orElseThrow();
                assertEquals(end, covered, "subfields must tile the field: " + layout.keySet());
            }

            assertEquals(VisaPrivateFields.FIELD_62_LENGTH,
                    VisaPrivateFields.field62Layout().values().stream()
                            .mapToInt(VisaPrivateFields.Subfield::end).max().orElseThrow());
            assertEquals(VisaPrivateFields.FIELD_63_LENGTH,
                    VisaPrivateFields.field63Layout().values().stream()
                            .mapToInt(VisaPrivateFields.Subfield::end).max().orElseThrow());
        }
    }

    @Test
    @DisplayName("the two networks carry incompatible structures under the same idea")
    void theWholePoint() {
        // Mastercard's field survives an unknown subelement and dies on a wrong length; Visa's
        // survives a wrong value and dies on a wrong layout version. Neither can parse the other,
        // and no configuration flag reconciles them.
        String mastercard = new MastercardPds().add("0023", "P").add("0148", "01").render();

        assertThrows(IllegalArgumentException.class, () -> VisaPrivateFields.field62(mastercard));
        assertThrows(IllegalArgumentException.class,
                () -> MastercardPds.parse(VisaPrivateFields.buildField62("A", "1", "2")));
    }
}
