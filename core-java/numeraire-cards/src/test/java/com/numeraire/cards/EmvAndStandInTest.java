package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.emv.Cryptogram;
import com.numeraire.cards.iso8583.Iso8583Message;
import com.numeraire.cards.iso8583.StandIn;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EmvAndStandInTest {

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static Cryptogram cryptogram(Cryptogram.Type type) {
        return new Cryptogram(type, "A1B2C3D4E5F60718", "0042", "9F3704AB",
                Cryptogram.TerminalVerification.clean());
    }

    @Nested
    class TheCryptogram {

        @Test
        @DisplayName("the type of cryptogram is the decision, not a signature over one")
        void theTypeIsTheDecision() {
            // A terminal reading the cryptogram bytes and ignoring the type has read the signature
            // and thrown away the verdict.
            assertEquals(Cryptogram.Outcome.APPROVED_OFFLINE,
                    cryptogram(Cryptogram.Type.TC).outcome());
            assertEquals(Cryptogram.Outcome.GO_ONLINE,
                    cryptogram(Cryptogram.Type.ARQC).outcome());
            assertEquals(Cryptogram.Outcome.DECLINED_BY_CARD,
                    cryptogram(Cryptogram.Type.AAC).outcome());
        }

        @Test
        @DisplayName("a card can approve on its own, with the issuer never asked")
        void offlineApproval() {
            assertTrue(Cryptogram.Type.TC.isApprovedOffline());
            assertFalse(Cryptogram.Type.TC.requiresOnlineAuthorisation());
            assertFalse(Cryptogram.Type.ARQC.isApprovedOffline());
        }

        @Test
        @DisplayName("a card can decline on its own, and there is no appeal at the terminal")
        void offlineDecline() {
            // Why a chip card sometimes declines at a terminal that is plainly online.
            assertTrue(Cryptogram.Type.AAC.isDeclined());
            assertFalse(Cryptogram.Type.AAC.requiresOnlineAuthorisation());
            assertFalse(Cryptogram.Type.TC.isDeclined());
        }

        @Test
        @DisplayName("the terminal's findings travel with the cryptogram")
        void terminalVerificationResults() {
            Cryptogram.TerminalVerification clean = Cryptogram.TerminalVerification.clean();
            assertFalse(clean.hasFindings());
            assertTrue(clean.pinEntered());

            Cryptogram.TerminalVerification failed = new Cryptogram.TerminalVerification(
                    true, false, false, true, false);
            assertTrue(failed.hasFindings());
            assertTrue(failed.toHex().startsWith("80"), failed.toHex());
        }

        @Test
        @DisplayName("the bit positions are fixed, and writing them differently changes the meaning")
        void bitPositionsAreFixed() {
            // An issuer reads a different set of findings entirely if the order is wrong.
            String authenticationFailed = new Cryptogram.TerminalVerification(
                    true, false, true, false, false).toHex();
            String expired = new Cryptogram.TerminalVerification(
                    false, false, true, false, true).toHex();

            assertEquals("8000000000", authenticationFailed);
            assertEquals("4000000000", expired);
            assertTrue(!authenticationFailed.equals(expired));
        }

        @Test
        @DisplayName("a cryptogram is eight bytes and nothing else")
        void lengthIsFixed() {
            assertThrows(IllegalArgumentException.class, () -> new Cryptogram(
                    Cryptogram.Type.ARQC, "TOOSHORT", "0042", "9F3704AB",
                    Cryptogram.TerminalVerification.clean()));
        }

        @Test
        @DisplayName("the cryptogram binds the transaction data, which is what makes it non-repudiable")
        void bindsTheData() {
            Cryptogram arqc = cryptogram(Cryptogram.Type.ARQC);

            // A stand-in for the issuer's own verification: the data and the cryptogram must agree.
            assertTrue(arqc.bindsTo("100.00BRL20260310",
                    (data, value) -> data.startsWith("100.00") && value.length() == 16));
            assertFalse(arqc.bindsTo("999.00BRL20260310",
                    (data, value) -> data.startsWith("100.00") && value.length() == 16));
        }
    }

    @Nested
    class StandInProcessing {

        private StandIn standIn() {
            return StandIn.withCeilings(brl("500.00"), brl("1500.00"));
        }

        @Test
        @DisplayName("the network waits, and then decides at the issuer's risk")
        void timeoutTriggersStandIn() {
            // Setting the timeout generously means stand-in never engages and the transaction
            // simply fails: a terminal waits a few seconds and a cardholder waits far less.
            StandIn network = standIn();
            Instant sent = Instant.parse("2026-03-10T14:00:00Z");

            assertFalse(network.shouldStandIn(sent, sent.plus(Duration.ofSeconds(3))));
            assertTrue(network.shouldStandIn(sent, sent.plus(Duration.ofSeconds(7))));
            assertEquals(Duration.ofSeconds(7), network.timeout());
        }

        @Test
        @DisplayName("a small purchase goes through and a large one waits")
        void perTransactionCeiling() {
            StandIn network = standIn();

            assertTrue(network.decide("4111111111111111", brl("120.00")).approved());

            StandIn.Decision refused = network.decide("4111111111111111", brl("900.00"));
            assertTrue(refused.isDeclined());
            assertEquals("61", refused.responseCode());
        }

        @Test
        @DisplayName("the cumulative ceiling stops a fraudster who found stand-in running")
        void cumulativeCeiling() {
            // Someone who discovers stand-in is running will not make one purchase.
            StandIn network = standIn();
            String pan = "4111111111111111";

            assertTrue(network.decide(pan, brl("500.00")).approved());
            assertTrue(network.decide(pan, brl("500.00")).approved());
            assertTrue(network.decide(pan, brl("500.00")).approved());
            assertEquals(brl("1500.00"), network.spentOn(pan, Currencies.BRL));

            StandIn.Decision refused = network.decide(pan, brl("100.00"));
            assertTrue(refused.isDeclined());
            assertEquals("65", refused.responseCode());
        }

        @Test
        @DisplayName("the ceiling is per card, so one cardholder does not exhaust another's")
        void ceilingIsPerCard() {
            StandIn network = standIn();
            network.decide("4111111111111111", brl("500.00"));
            network.decide("4111111111111111", brl("500.00"));
            network.decide("4111111111111111", brl("500.00"));

            assertTrue(network.decide("5555555555554444", brl("500.00")).approved());
        }

        @Test
        @DisplayName("a blocked card is declined in stand-in as certainly as online")
        void blockedCards() {
            // The list is held by the network too, so stand-in is no weaker here.
            StandIn network = standIn().block("4111111111111111");

            StandIn.Decision refused = network.decide("4111111111111111", brl("10.00"));
            assertTrue(refused.isDeclined());
            assertEquals("41", refused.responseCode());
        }

        @Test
        @DisplayName("the response carries the trace number so the issuer can pair it later")
        void buildsAResponse() {
            StandIn network = standIn();
            Iso8583Message request = new Iso8583Message("0100")
                    .set(2, "4111111111111111")
                    .set(3, "000000")
                    .set(4, "000000012000")
                    .set(11, "004711")
                    .set(41, "TERM0042")
                    .set(49, "986");

            StandIn.Decision decision = network.decide("4111111111111111", brl("120.00"));
            Iso8583Message response = network.respondTo(request, decision);

            assertEquals("0110", response.mti());
            assertEquals("00", response.require(39));
            assertEquals("004711", response.require(11), "the trace pairs it with the request");
            assertEquals("STANDIN", response.require(38));
        }

        @Test
        @DisplayName("a cumulative ceiling below the per-transaction one is refused")
        void ceilingsMustBeOrdered() {
            assertThrows(IllegalArgumentException.class,
                    () -> StandIn.withCeilings(brl("1000.00"), brl("500.00")));
        }
    }
}
