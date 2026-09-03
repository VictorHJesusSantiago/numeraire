package com.numeraire.pix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BrCodeTest {

    /**
     * The example payload from the BACEN Pix QR manual: a random key, ten reais, Fulano de Tal in
     * Brasilia. The field structure is the manual's.
     *
     * <p>The trailing checksum is the one this implementation computes, and that is stated plainly
     * rather than dressed up as an external check -- a constant recalled from memory is not
     * evidence. The external anchor for the algorithm is the assertion below that
     * CRC-16/CCITT-FALSE of "123456789" is 0x29B1, which is the check value published with the
     * algorithm itself and is what actually pins the polynomial, the initial value, the reflection
     * and the final xor. With those four fixed, the payload's own checksum follows.
     */
    private static final String BACEN_EXAMPLE =
            "00020126580014BR.GOV.BCB.PIX0136123e4567-e12b-12d1-a456-426655440000"
                    + "520400005303986540510.005802BR5913Fulano de Tal6008BRASILIA62070503***6304CA88";

    @Nested
    class Checksum {

        @Test
        @DisplayName("the example payload is internally consistent")
        void matchesThePublishedExample() {
            String covered = BACEN_EXAMPLE.substring(0, BACEN_EXAMPLE.length() - 4);
            assertEquals("CA88", Crc16.hex(covered));
        }

        @Test
        @DisplayName("it is CCITT-FALSE, not the zero-initialised variant")
        void usesTheRightInitialValue() {
            // The two are widely confused. "123456789" is the standard check value: CCITT-FALSE
            // gives 29B1, and the variant initialised to zero gives something else entirely.
            assertEquals(0x29B1, Crc16.compute("123456789"));
        }

        @Test
        @DisplayName("the checksum covers its own tag and length")
        void coversItsOwnTag() {
            // The detail every implementation gets wrong once: the CRC is computed over everything
            // up to and including "6304", and then those four characters after it are replaced.
            BrCode code = BrCode.staticCode(
                            PixKey.random("123e4567-e12b-12d1-a456-426655440000"),
                            "Fulano de Tal", "BRASILIA")
                    .amount(Money.of("10.00", Currencies.BRL))
                    .build();

            String payload = code.encode();
            assertTrue(payload.contains("6304"), "the CRC element is present");
            assertEquals(Crc16.hex(payload.substring(0, payload.length() - 4)),
                    payload.substring(payload.length() - 4));
        }

        @Test
        @DisplayName("a payload with one character changed is rejected")
        void catchesCorruption() {
            // What the checksum is for: a smudged or partially scanned code must not be shown to
            // the payer as an amount and a name.
            assertTrue(BrCode.isValid(BACEN_EXAMPLE));

            String corrupted = BACEN_EXAMPLE.replace("540510.00", "540590.00");
            assertFalse(BrCode.isValid(corrupted),
                    "an altered amount must not pass; this is the attack as well as the accident");

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> BrCode.parse(corrupted));
            assertTrue(refusal.getMessage().contains("CRC"), refusal.getMessage());
        }
    }

    @Nested
    class TlvEncoding {

        @Test
        @DisplayName("elements round-trip through encode and parse")
        void roundTrips() {
            List<Tlv> elements = List.of(
                    Tlv.of("00", "01"),
                    Tlv.of("53", "986"),
                    Tlv.of("58", "BR"));
            assertEquals("00020153039865802BR", Tlv.encodeAll(elements));
            assertEquals(elements, Tlv.parseAll("00020153039865802BR"));
        }

        @Test
        @DisplayName("the length is two decimal digits, so nothing longer than 99 fits")
        void refusesOversizedValues() {
            assertThrows(IllegalArgumentException.class, () -> Tlv.of("59", "x".repeat(100)));
            assertEquals(99, Tlv.of("59", "x".repeat(99)).value().length());
        }

        @Test
        @DisplayName("a length running off the end is reported, not silently truncated")
        void detectsTruncation() {
            // The commonest corruption in a scanned code. Silently taking what remains produces a
            // parsed payload that looks fine and is not what the merchant encoded.
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> Tlv.parseAll("0099" + "short"));
            assertTrue(refusal.getMessage().contains("claims 99"), refusal.getMessage());
        }

        @Test
        @DisplayName("composite values nest")
        void nests() {
            Tlv template = Tlv.of("26",
                    Tlv.of("00", BrCode.PIX_GUI).encoded() + Tlv.of("01", "a@b.com").encoded());
            assertTrue(template.isComposite());
            assertEquals(2, template.children().size());
            assertEquals(BrCode.PIX_GUI, template.children().get(0).value());
        }
    }

    @Nested
    class Parsing {

        @Test
        @DisplayName("the published example parses into its parts")
        void parsesTheExample() {
            ParsedBrCode parsed = BrCode.parse(BACEN_EXAMPLE);

            assertEquals(PixKeyType.RANDOM, parsed.pixKey().orElseThrow().type());
            assertEquals("123e4567-e12b-12d1-a456-426655440000",
                    parsed.pixKey().orElseThrow().value());
            assertEquals(Money.of("10.00", Currencies.BRL), parsed.statedAmount().orElseThrow());
            assertEquals("Fulano de Tal", parsed.merchantName());
            assertEquals("BRASILIA", parsed.merchantCity());
            assertEquals("***", parsed.txid());
            assertFalse(parsed.isDynamic());
        }

        @Test
        @DisplayName("what this system builds, this system reads back")
        void roundTripsThroughItsOwnEncoder() {
            BrCode code = BrCode.staticCode(PixKey.email("loja@example.com"), "Loja Exemplo", "SAO PAULO")
                    .amount(Money.of("149.90", Currencies.BRL))
                    .txid("PEDIDO12345")
                    .description("Pedido 12345")
                    .singleUse(true)
                    .build();

            ParsedBrCode parsed = BrCode.parse(code.encode());
            assertEquals("loja@example.com", parsed.pixKey().orElseThrow().value());
            assertEquals(Money.of("149.90", Currencies.BRL), parsed.statedAmount().orElseThrow());
            assertEquals("PEDIDO12345", parsed.txid());
            assertEquals("Pedido 12345", parsed.statedDescription().orElseThrow());
            assertTrue(parsed.singleUse());
        }

        @Test
        @DisplayName("a code with no amount asks the payer for one")
        void amountIsOptional() {
            BrCode code = BrCode.staticCode(PixKey.newRandom(), "Feira", "RECIFE").build();
            ParsedBrCode parsed = BrCode.parse(code.encode());

            assertTrue(parsed.statedAmount().isEmpty());
            assertTrue(parsed.requiresPayerToEnterAmount());
        }

        @Test
        @DisplayName("a dynamic code carries a URL instead of a key")
        void dynamicCodesCarryAUrl() {
            BrCode code = BrCode.dynamicCode(
                            "https://pix.example.com/v2/9f8a7b6c", "Loja Exemplo", "SAO PAULO")
                    .txid("ORDER99")
                    .build();

            ParsedBrCode parsed = BrCode.parse(code.encode());
            assertTrue(parsed.isDynamic());
            assertEquals("pix.example.com/v2/9f8a7b6c", parsed.dynamicUrl().orElseThrow(),
                    "the scheme is stripped, as the specification requires");
            assertTrue(parsed.pixKey().isEmpty());
        }

        @Test
        @DisplayName("a code carrying both a key and a URL cannot be built")
        void refusesAmbiguousCodes() {
            assertThrows(IllegalArgumentException.class, () -> new BrCode.Builder()
                    .key(PixKey.newRandom())
                    .url("https://example.com/x")
                    .merchant("X", "Y")
                    .build());
        }

        @Test
        @DisplayName("an EMV QR that is not a Pix payload is rejected as such")
        void rejectsNonPixEmvCodes() {
            // A valid EMV code for another scheme has a correct CRC and a different template
            // identifier. Accepting it would mean trying to pay a key that is not one.
            String elements = Tlv.of("00", "01").encoded()
                    + Tlv.of("26", Tlv.of("00", "com.example.other").encoded()).encoded()
                    + Tlv.of("53", "986").encoded()
                    + Tlv.of("58", "BR").encoded();
            String withoutCrc = elements + "6304";
            String payload = withoutCrc + Crc16.hex(withoutCrc);

            IllegalArgumentException refusal =
                    assertThrows(IllegalArgumentException.class, () -> BrCode.parse(payload));
            assertTrue(refusal.getMessage().contains("not a Pix payload"), refusal.getMessage());
        }

        @Test
        @DisplayName("accents are transliterated rather than dropped")
        void transliteratesAccents() {
            // Removing the non-ASCII characters outright would turn Acai into Aa.
            assertEquals("Acai Ltda", BrCode.sanitise("Açaí Ltda", 25));
            assertEquals("Sao Paulo", BrCode.sanitise("São Paulo", 15));
        }

        @Test
        @DisplayName("a merchant name longer than the field is truncated, not rejected")
        void truncatesLongNames() {
            BrCode code = BrCode.staticCode(PixKey.newRandom(),
                    "Uma Empresa Com Um Nome Extremamente Longo", "SAO PAULO").build();
            ParsedBrCode parsed = BrCode.parse(code.encode());
            assertEquals(25, parsed.merchantName().length());
        }
    }

    @Nested
    class Keys {

        @Test
        @DisplayName("the same key typed different ways normalises to one value")
        void normalises() {
            // Six strings, three accounts. Stored literally, a lookup fails for a key the customer
            // definitely registered.
            assertEquals(PixKey.cpf("52998224725"), PixKey.cpf("529.982.247-25"));
            assertEquals(PixKey.email("fulano@example.com"), PixKey.email("Fulano@Example.COM"));
            assertEquals(PixKey.phone("+5511999999999"), PixKey.phone("(11) 99999-9999"));
        }

        @Test
        @DisplayName("a local phone number gets the country code it needs to be looked up")
        void addsTheCountryCode() {
            assertEquals("+5511999999999", PixKey.phone("11999999999").value());
            assertEquals("+551133334444", PixKey.phone("1133334444").value());
            assertEquals("+5511999999999", PixKey.phone("5511999999999").value());
        }

        @Test
        @DisplayName("the type is inferred from the shape")
        void infersTheType() {
            assertEquals(PixKeyType.RANDOM, PixKey.parse("123e4567-e12b-42d1-a456-426655440000").type());
            assertEquals(PixKeyType.EMAIL, PixKey.parse("a@b.com").type());
            assertEquals(PixKeyType.CPF, PixKey.parse("529.982.247-25").type());
            assertEquals(PixKeyType.CNPJ, PixKey.parse("11.222.333/0001-81").type());
            assertEquals(PixKeyType.PHONE, PixKey.parse("+5511999999999").type());
        }

        @Test
        @DisplayName("eleven digits that are not a valid CPF are read as a phone number")
        void fallsBackToPhone() {
            // The one genuinely ambiguous case in the scheme. A number failing the CPF checksum is
            // certainly not a CPF, so it is taken as a phone; one that happens to satisfy it will
            // be read as a CPF, and no rule over the string alone can do better.
            assertEquals(PixKeyType.PHONE, PixKey.parse("11999999999").type());
            assertEquals(PixKeyType.CPF, PixKey.parse("52998224725").type());
        }

        @Test
        @DisplayName("a generated random key is version 4; a received one is read as it stands")
        void randomKeys() {
            // Strict on what is generated, tolerant of what is received. Refusing to read a key
            // whose version digit is not 4 would reject a payment to an account that exists -- and
            // the BACEN manual's own example carries a UUID that is not version 4.
            assertEquals(4, java.util.UUID.fromString(PixKey.newRandom().value()).version());
            assertEquals(PixKeyType.RANDOM,
                    PixKey.random("123e4567-e12b-12d1-a456-426655440000").type());

            assertThrows(IllegalArgumentException.class,
                    () -> PixKey.random("123e4567-e12b-12d1-a456-42665544000Z"));
            assertThrows(IllegalArgumentException.class, () -> PixKey.random("not-a-uuid"));
        }

        @Test
        @DisplayName("a CPF key is masked when shown to a payer")
        void masksForDisplay() {
            // The payer may see enough to recognise who they are paying, and may not harvest the
            // full document of everyone they have ever paid.
            assertEquals("***.982.247-**", PixKey.cpf("529.982.247-25").display());
            assertEquals("f****o@example.com", PixKey.email("fulano@example.com").display());
            assertEquals("+*********9999", PixKey.phone("+5511999999999").display());
        }

        @Test
        @DisplayName("only the random key hides who owns it")
        void identityDisclosure() {
            assertTrue(PixKeyType.CPF.revealsIdentity());
            assertTrue(PixKeyType.PHONE.revealsIdentity());
            assertFalse(PixKeyType.RANDOM.revealsIdentity());
        }

        @Test
        @DisplayName("junk is refused rather than guessed at")
        void refusesJunk() {
            assertTrue(PixKey.tryParse("").isEmpty());
            assertTrue(PixKey.tryParse("hello world").isEmpty());
            assertTrue(PixKey.tryParse("123").isEmpty());
            assertTrue(PixKey.tryParse("@nope").isEmpty());
        }
    }

    @Nested
    class EndToEndIdentifier {

        @Test
        @DisplayName("it is thirty-two characters with the institution and the minute inside")
        void hasTheRightStructure() {
            java.time.LocalDateTime created = java.time.LocalDateTime.of(2026, 3, 10, 14, 32, 55);
            EndToEndId id = EndToEndId.of("60701190", created, "abc12345678");

            assertEquals(32, id.value().length());
            assertEquals("E60701190202603101432abc12345678", id.value());
            assertEquals("60701190", id.originatingIspb());
            assertEquals(java.time.LocalDateTime.of(2026, 3, 10, 14, 32), id.createdMinute(),
                    "only the minute survives: the seconds are not in the identifier");
        }

        @Test
        @DisplayName("a malformed identifier is refused")
        void validates() {
            assertFalse(EndToEndId.isValid("E6070119020260310143abc12345678"), "too short");
            assertFalse(EndToEndId.isValid("X60701190202603101432abc12345678"), "no leading E");
            assertFalse(EndToEndId.isValid("E607011902026X3101432abc12345678"), "a letter in the date");
            assertFalse(EndToEndId.isValid("E60701190202619101432abc12345678"), "month 19");
            assertTrue(EndToEndId.isValid("E60701190202603101432abc12345678"));
        }

        @Test
        @DisplayName("identifiers made in the same minute do not collide")
        void isUniqueWithinAMinute() {
            // It is the idempotency key at the SPI: a collision means one of the two payments is
            // silently not settled. The failure mode appears exactly under a burst at the top of a
            // minute, which is when a counter-based scheme is most likely to repeat.
            java.time.LocalDateTime sameMinute = java.time.LocalDateTime.of(2026, 3, 10, 14, 32);
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < 50_000; i++) {
                assertTrue(seen.add(EndToEndId.create("60701190", sameMinute).value()),
                        "two payments in one minute got the same end-to-end identifier");
            }
        }
    }
}
