package com.numeraire.pix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.pix.dict.Directory;
import com.numeraire.pix.dict.KeyClaim;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DictTest {

    private static final Instant NOW = Instant.parse("2026-03-10T14:00:00Z");
    private static final String KEY = "+5511999999999";

    private static Directory.Entry entry(String ispb, String document) {
        return new Directory.Entry(KEY, ispb, "0001", "12345678", document, false, NOW);
    }

    @Nested
    class TheDirectory {

        @Test
        @DisplayName("a free key registers straight away")
        void freeKeyRegisters() {
            Directory dict = new Directory();
            Directory.Registration result = dict.register(entry("60701190", "52998224725"), NOW);

            assertInstanceOf(Directory.Registration.Registered.class, result);
            assertEquals("60701190", dict.resolve(KEY).orElseThrow().ispb());
        }

        @Test
        @DisplayName("an existing key opens a claim rather than failing")
        void existingKeyOpensAClaim() {
            // The ordinary case for a reassigned phone number or a customer moving banks. The
            // directory routes it into the claim process rather than refusing it.
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);

            Directory.Registration result = dict.register(
                    entry("00000000", "52998224725"), NOW.plus(Duration.ofDays(1)));

            KeyClaim claim = assertInstanceOf(Directory.Registration.ClaimOpened.class, result)
                    .claim();
            assertEquals(KeyClaim.Type.PORTABILITY, claim.type(),
                    "the same person moving banks");
            assertEquals("60701190", claim.holderIspb());
            assertEquals("00000000", claim.claimantIspb());
        }

        @Test
        @DisplayName("a different owner makes it an ownership claim, not a portability")
        void differentOwnerIsOwnership() {
            // The phone number that was disconnected and reassigned. The new subscriber is
            // entitled to it and the previous one had a key against it.
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);

            Directory.Registration result = dict.register(
                    entry("00000000", "11144477735"), NOW.plus(Duration.ofDays(1)));

            assertEquals(KeyClaim.Type.OWNERSHIP,
                    assertInstanceOf(Directory.Registration.ClaimOpened.class, result)
                            .claim().type());
        }

        @Test
        @DisplayName("only one claim per key can be open at a time")
        void oneClaimAtATime() {
            // Two simultaneous claims race, and the loser's customer finds their key gone for
            // reasons no support agent can reconstruct.
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);
            dict.register(entry("00000000", "11144477735"), NOW.plus(Duration.ofDays(1)));

            Directory.Registration second = dict.register(
                    entry("99999999", "40000000043"), NOW.plus(Duration.ofDays(2)));

            assertTrue(assertInstanceOf(Directory.Registration.Refused.class, second)
                    .reason().contains("already open"));
        }

        @Test
        @DisplayName("re-registering the same key to the same account is refused, not claimed")
        void sameAccountIsNotAClaim() {
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);

            Directory.Registration again = dict.register(
                    entry("60701190", "52998224725"), NOW.plus(Duration.ofDays(1)));

            assertInstanceOf(Directory.Registration.Refused.class, again);
        }

        @Test
        @DisplayName("a person may hold five keys and a company twenty")
        void registrationLimits() {
            // Without a limit a directory becomes a place to park identifiers.
            Directory dict = new Directory();
            for (int i = 0; i < 5; i++) {
                Directory.Entry key = new Directory.Entry(
                        "key-" + i, "60701190", "0001", "12345678", "52998224725", false, NOW);
                assertInstanceOf(Directory.Registration.Registered.class, dict.register(key, NOW));
            }

            Directory.Entry sixth = new Directory.Entry(
                    "key-5", "60701190", "0001", "12345678", "52998224725", false, NOW);
            assertTrue(assertInstanceOf(Directory.Registration.Refused.class,
                    dict.register(sixth, NOW)).reason().contains("limit is 5"));

            Directory.Entry company = new Directory.Entry(
                    "cnpj-key", "60701190", "0001", "999", "11222333000181", true, NOW);
            assertInstanceOf(Directory.Registration.Registered.class, dict.register(company, NOW));
            assertEquals(20, company.keyLimit());
        }

        @Test
        @DisplayName("only the owner can remove a key")
        void removalNeedsTheOwner() {
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);

            assertTrue(dict.remove(KEY, "11144477735").isEmpty(), "not the owner");
            assertTrue(dict.remove(KEY, "52998224725").isPresent());
            assertTrue(dict.resolve(KEY).isEmpty());
        }

        @Test
        @DisplayName("the key only moves through a completed claim, never by direct write")
        void movementRequiresACompletedClaim() {
            // A direct write would let an institution take a key without the other side ever being
            // asked.
            Directory dict = new Directory();
            dict.register(entry("60701190", "52998224725"), NOW);
            KeyClaim claim = assertInstanceOf(Directory.Registration.ClaimOpened.class,
                    dict.register(entry("00000000", "52998224725"), NOW.plus(Duration.ofDays(1))))
                    .claim();

            assertThrows(IllegalStateException.class,
                    () -> dict.applyCompletedClaim(claim, entry("00000000", "52998224725")));

            claim.confirm(NOW.plus(Duration.ofDays(2)));
            claim.complete(NOW.plus(Duration.ofDays(2)));
            dict.applyCompletedClaim(claim, entry("00000000", "52998224725"));

            assertEquals("00000000", dict.resolve(KEY).orElseThrow().ispb());
            assertTrue(dict.claimOn(KEY).isEmpty());
        }
    }

    @Nested
    class Claims {

        private KeyClaim portability() {
            return new KeyClaim(KEY, KeyClaim.Type.PORTABILITY, "00000000", "60701190", NOW);
        }

        private KeyClaim ownership() {
            return new KeyClaim(KEY, KeyClaim.Type.OWNERSHIP, "00000000", "60701190", NOW);
        }

        @Test
        @DisplayName("silence completes the claim, which is the whole design")
        void silenceCompletes() {
            // A bank that could block a portability by ignoring it would ignore every one, and the
            // customer would be trapped at the institution worst at answering.
            KeyClaim claim = portability();
            Instant late = NOW.plus(Duration.ofDays(8));

            assertTrue(claim.isResolutionOverdue(late));
            claim.resolveBySilence(late);

            assertEquals(KeyClaim.Status.WAITING_RESOLUTION, claim.status());
            assertTrue(claim.history().get(1).contains("did not respond"));
        }

        @Test
        @DisplayName("silence before the deadline is not silence")
        void cannotResolveEarly() {
            KeyClaim claim = portability();
            assertThrows(IllegalStateException.class,
                    () -> claim.resolveBySilence(NOW.plus(Duration.ofDays(3))));
        }

        @Test
        @DisplayName("a portability completes as soon as it resolves")
        void portabilityIsImmediate() {
            // The owner asked for it, so there is nobody to give notice to.
            KeyClaim claim = portability();
            Instant confirmed = NOW.plus(Duration.ofDays(2));
            claim.confirm(confirmed);

            assertEquals(confirmed, claim.completionDate().orElseThrow());
            claim.complete(confirmed);
            assertEquals(KeyClaim.Status.COMPLETED, claim.status());
        }

        @Test
        @DisplayName("an ownership claim waits a further period before the key moves")
        void ownershipGivesNotice() {
            // So a customer whose number really was reassigned has notice rather than discovering
            // their key gone.
            KeyClaim claim = ownership();
            Instant confirmed = NOW.plus(Duration.ofDays(2));
            claim.confirm(confirmed);

            assertEquals(confirmed.plus(Duration.ofDays(7)), claim.completionDate().orElseThrow());
            assertThrows(IllegalStateException.class,
                    () -> claim.complete(confirmed.plus(Duration.ofDays(6))));

            claim.complete(confirmed.plus(Duration.ofDays(7)));
            assertEquals(KeyClaim.Status.COMPLETED, claim.status());
        }

        @Test
        @DisplayName("a rejection ends the claim, and another claim is not the recourse")
        void rejectionIsFinal() {
            KeyClaim claim = portability();
            claim.reject(NOW.plus(Duration.ofDays(1)), "o cliente nao solicitou portabilidade");

            assertEquals(KeyClaim.Status.CANCELLED, claim.status());
            assertFalse(claim.isOpen());
            assertTrue(claim.reason().orElseThrow().contains("nao solicitou"));
            assertThrows(IllegalStateException.class,
                    () -> claim.confirm(NOW.plus(Duration.ofDays(2))));
        }

        @Test
        @DisplayName("a response after the deadline is refused")
        void lateResponses() {
            KeyClaim claim = portability();
            assertThrows(IllegalStateException.class,
                    () -> claim.confirm(NOW.plus(Duration.ofDays(8))));
        }

        @Test
        @DisplayName("the claimant can withdraw before the key moves and not after")
        void withdrawal() {
            KeyClaim claim = portability();
            claim.withdraw(NOW.plus(Duration.ofDays(1)));
            assertEquals(KeyClaim.Status.CANCELLED, claim.status());

            KeyClaim completed = portability();
            completed.confirm(NOW.plus(Duration.ofDays(1)));
            completed.complete(NOW.plus(Duration.ofDays(1)));
            assertThrows(IllegalStateException.class,
                    () -> completed.withdraw(NOW.plus(Duration.ofDays(2))));
        }

        @Test
        @DisplayName("a claim against oneself is a re-registration, not a claim")
        void refusesSelfClaims() {
            assertThrows(IllegalArgumentException.class, () -> new KeyClaim(
                    KEY, KeyClaim.Type.PORTABILITY, "60701190", "60701190", NOW));
        }

        @Test
        @DisplayName("the deadline is seven days from opening")
        void deadline() {
            assertEquals(NOW.plus(Duration.ofDays(7)), portability().resolutionDeadline());
        }
    }
}
