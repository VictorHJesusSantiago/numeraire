package com.numeraire.accounts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.common.identifier.Ulid;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.ledger.AccountCode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Instant NOW = Instant.parse("2026-03-10T14:00:00Z");
    private static final String ISPB = "60701190";

    private BankAccount account;

    @BeforeEach
    void setUp() {
        account = new BankAccount(
                Ulid.next(),
                BranchAccountNumber.of(ISPB, "0001", "12345678", "9", AccountKind.CURRENT),
                "cus-1",
                AccountKind.CURRENT,
                Currencies.BRL,
                AccountCode.of("2.1.deposits"),
                LocalDate.of(2020, 1, 15));
    }

    private static Money brl(long major) {
        return Money.major(major, Currencies.BRL);
    }

    @Nested
    class CheckDigits {

        @Test
        @DisplayName("a scheme verifies the digit it computes")
        void schemesAreSelfConsistent() {
            // No published vector is asserted here: each bank's scheme is undocumented publicly and
            // asserting an invented "real" account number would be testing a guess. What is checked
            // is the property that matters -- the digit computed is the digit accepted.
            CheckDigitScheme itau = Modulo10Scheme.itau();
            String digit = itau.compute("0001", "12345");
            assertTrue(itau.verify("0001", "12345", digit));
        }

        @Test
        @DisplayName("modulo eleven catches every single wrong digit and every transposition")
        void modulo11CatchesTypos() {
            // This is why banks use modulo eleven rather than ten. Both properties are checked
            // exhaustively over a sample rather than on one example.
            Modulo11Scheme scheme = Modulo11Scheme.bradesco();
            Random random = new Random(7);

            for (int trial = 0; trial < 2_000; trial++) {
                StringBuilder account = new StringBuilder();
                for (int i = 0; i < 7; i++) {
                    account.append(random.nextInt(10));
                }
                String correct = scheme.compute("0001", account.toString());

                // Every single-digit change must be rejected.
                for (int position = 0; position < 7; position++) {
                    for (int replacement = 0; replacement < 10; replacement++) {
                        if (account.charAt(position) - '0' == replacement) {
                            continue;
                        }
                        StringBuilder wrong = new StringBuilder(account);
                        wrong.setCharAt(position, (char) ('0' + replacement));
                        assertFalse(scheme.verify("0001", wrong.toString(), correct),
                                "accepted " + wrong + " under the digit for " + account);
                    }
                }

                // Every transposition of adjacent digits must be rejected.
                for (int position = 0; position < 6; position++) {
                    if (account.charAt(position) == account.charAt(position + 1)) {
                        continue;
                    }
                    StringBuilder swapped = new StringBuilder(account);
                    swapped.setCharAt(position, account.charAt(position + 1));
                    swapped.setCharAt(position + 1, account.charAt(position));
                    assertFalse(scheme.verify("0001", swapped.toString(), correct),
                            "accepted the transposition " + swapped + " for " + account);
                }
            }
        }

        @Test
        @DisplayName("a remainder that would be ten is not silently mapped to zero")
        void handlesTheTenthRemainder() {
            // Mapping it to zero collides with accounts whose digit is genuinely zero, and the
            // collision is silent. Bradesco writes P.
            Modulo11Scheme bradesco = Modulo11Scheme.bradesco();
            boolean sawP = false;
            for (int account = 0; account < 500 && !sawP; account++) {
                sawP = bradesco.compute("0001", String.valueOf(account)).equals("P");
            }
            assertTrue(sawP, "no account in the sample produced the exceptional digit");
        }

        @Test
        @DisplayName("the digit-sum step in the modulo ten scheme is not optional")
        void modulo10ReducesProducts() {
            // Dropping the reduction gives the right answer for about one account in ten, which is
            // worse than always being wrong because it passes a casual test.
            Modulo10Scheme itau = Modulo10Scheme.itau();
            int agreements = 0;
            for (int account = 10000; account < 10100; account++) {
                String withReduction = itau.compute("0001", String.valueOf(account));
                String withoutReduction = naiveWithoutDigitSum("0001", String.valueOf(account));
                if (withReduction.equals(withoutReduction)) {
                    agreements++;
                }
            }
            assertTrue(agreements < 100, "the two are not the same algorithm");
            assertTrue(agreements > 0, "and they do coincide sometimes, which is the trap");
        }

        private String naiveWithoutDigitSum(String branch, String account) {
            String digits = branch + "0".repeat(5 - account.length()) + account;
            int sum = 0;
            int weight = 2;
            for (int i = 0; i < digits.length(); i++) {
                sum += (digits.charAt(i) - '0') * weight;
                weight = weight == 2 ? 1 : 2;
            }
            return String.valueOf((10 - (sum % 10)) % 10);
        }

        @Test
        @DisplayName("the number holds its parts and masks for display")
        void formatsAndMasks() {
            BranchAccountNumber number =
                    BranchAccountNumber.parse(ISPB, "0001/12345678-9", AccountKind.CURRENT);
            assertEquals("0001", number.branch());
            assertEquals("12345678", number.account());
            assertEquals("9", number.checkDigit());
            assertEquals("0001/12345678-9", number.formatted());
            assertEquals("0001/****5678-9", number.masked());
        }

        @Test
        @DisplayName("a malformed number is refused")
        void refusesMalformed() {
            assertThrows(IllegalArgumentException.class,
                    () -> BranchAccountNumber.of("6070119", "0001", "1", "2", AccountKind.CURRENT));
            assertThrows(IllegalArgumentException.class,
                    () -> BranchAccountNumber.of(ISPB, "0001", "12A45", "2", AccountKind.CURRENT));
            assertThrows(IllegalArgumentException.class,
                    () -> BranchAccountNumber.of(ISPB, "0001", "12345", "99", AccountKind.CURRENT));
        }

        @Test
        @DisplayName("X is accepted as a check digit, because some schemes produce it")
        void acceptsXAsADigit() {
            BranchAccountNumber number =
                    BranchAccountNumber.of(ISPB, "0001", "12345678", "X", AccountKind.CURRENT);
            assertEquals("X", number.checkDigit());
        }
    }

    @Nested
    class AvailableBalance {

        @Test
        @DisplayName("a hold reduces what can be spent without changing the balance")
        void holdsReduceAvailability() {
            account.place(Hold.cardAuthorisation(brl(300), "AUTH-1", NOW));

            assertEquals(brl(300), account.heldAmount(NOW));
            assertEquals(brl(700), account.availableBalance(brl(1000), NOW));
            assertTrue(account.canDebit(brl(700), brl(1000), NOW));
            assertFalse(account.canDebit(brl(701), brl(1000), NOW),
                    "the balance is a thousand and this is why the card is declined");
        }

        @Test
        @DisplayName("the overdraft raises what can be spent below zero")
        void overdraftExtendsAvailability() {
            account.setOverdraftLimit(brl(500));

            assertEquals(brl(600), account.availableBalance(brl(100), NOW));
            assertTrue(account.canDebit(brl(600), brl(100), NOW));
            assertFalse(account.canDebit(brl(601), brl(100), NOW));
        }

        @Test
        @DisplayName("an expiring hold releases itself and the money comes back")
        void holdsExpire() {
            account.place(Hold.cardAuthorisation(brl(300), "AUTH-1", NOW));
            Instant eightDaysLater = NOW.plus(Duration.ofDays(8));

            assertEquals(brl(0), account.heldAmount(eightDaysLater));
            assertEquals(brl(1000), account.availableBalance(brl(1000), eightDaysLater),
                    "an authorisation the merchant abandoned must not hold the money forever");

            assertEquals(1, account.expireHolds(eightDaysLater).size());
            assertTrue(account.holds().isEmpty());
        }

        @Test
        @DisplayName("a judicial hold does not expire, and cannot be given an expiry")
        void legalHoldsDoNotExpire() {
            Hold order = Hold.indefinite(
                    brl(400), HoldReason.JUDICIAL, "proc-123", NOW, "penhora online");
            account.place(order);

            assertEquals(brl(400), account.heldAmount(NOW.plus(Duration.ofDays(3650))));
            assertThrows(IllegalArgumentException.class, () -> Hold.expiring(
                    brl(400), HoldReason.JUDICIAL, "proc-123", NOW, Duration.ofDays(7)));
        }

        @Test
        @DisplayName("a hold is released in full, never reduced")
        void holdsReleaseInFull() {
            // The fuel pump case: a hundred reserved, forty charged. The hold goes entirely and the
            // settlement posts separately. Reducing it instead leaves a residue nothing clears.
            account.place(Hold.cardAuthorisation(brl(100), "AUTH-FUEL", NOW));
            assertEquals(brl(100), account.heldAmount(NOW));

            Hold released = account.releaseByReference("AUTH-FUEL").orElseThrow();
            assertEquals(brl(100), released.amount());
            assertEquals(brl(0), account.heldAmount(NOW));
            assertTrue(account.releaseByReference("AUTH-FUEL").isEmpty(), "released only once");
        }
    }

    @Nested
    class Authorisation {

        @Test
        @DisplayName("held money and absent money decline differently")
        void distinguishesHeldFromAbsent() {
            // Both are ISO 8583 code 51 on the wire, and the customer is told different things:
            // "a hotel is holding your money" is not "you are broke".
            account.place(Hold.cardAuthorisation(brl(900), "AUTH-HOTEL", NOW));

            DebitDecision held = account.authoriseDebit(brl(500), brl(1000), NOW);
            assertTrue(held.isRefused());
            assertEquals(DeclineReason.FUNDS_ON_HOLD, held.declineReason().orElseThrow());

            DebitDecision absent = account.authoriseDebit(brl(5000), brl(1000), NOW);
            assertEquals(DeclineReason.INSUFFICIENT_FUNDS, absent.declineReason().orElseThrow());

            assertEquals("51", held.responseCode());
            assertEquals("51", absent.responseCode(), "the rails have one code for both");
        }

        @Test
        @DisplayName("a frozen account declines with a different code from an empty one")
        void blockedIsNotTheSameAsEmpty() {
            account.setStatus(AccountStatus.DEBIT_BLOCKED);

            DebitDecision decision = account.authoriseDebit(brl(10), brl(1000), NOW);
            assertTrue(decision.isRefused());
            assertEquals(DeclineReason.ACCOUNT_BLOCKED, decision.declineReason().orElseThrow());
            assertEquals("62", decision.responseCode(), "the terminal is told the card is restricted");
        }

        @Test
        @DisplayName("a frozen account still takes credits")
        void blockingIsNotSymmetric() {
            // Refusing an incoming salary because the account is under investigation is a harm the
            // block was never meant to cause.
            account.setStatus(AccountStatus.DEBIT_BLOCKED);
            assertTrue(account.canCredit());
            assertFalse(account.status().debitsAllowed());

            account.setStatus(AccountStatus.FROZEN);
            assertFalse(account.canCredit(), "a full freeze does stop credits");
        }

        @Test
        @DisplayName("an approved decision reports what would be left")
        void approvalCarriesTheRemainder() {
            DebitDecision decision = account.authoriseDebit(brl(300), brl(1000), NOW);
            assertTrue(decision.approved());
            assertEquals(brl(700), decision.availableBalance());
            assertEquals("00", decision.responseCode());
            decision.require();
        }

        @Test
        @DisplayName("a refusal throws with the reason when the caller demands success")
        void refusalCanThrow() {
            InsufficientFundsException refusal = assertThrows(InsufficientFundsException.class,
                    () -> account.authoriseDebit(brl(5000), brl(100), NOW).require());
            assertEquals(DeclineReason.INSUFFICIENT_FUNDS, refusal.reason());
            assertEquals(brl(100), refusal.availableBalance());
        }

        @Test
        @DisplayName("zero and wrong-currency debits are refused before anything else")
        void refusesMalformedDebits() {
            assertEquals(DeclineReason.INVALID_AMOUNT,
                    account.authoriseDebit(brl(0), brl(1000), NOW).declineReason().orElseThrow());
            assertEquals(DeclineReason.CURRENCY_MISMATCH,
                    account.authoriseDebit(Money.major(10, Currencies.USD), brl(1000), NOW)
                            .declineReason().orElseThrow());
        }
    }

    @Nested
    class ProductRules {

        @Test
        @DisplayName("a payment account cannot be given an overdraft")
        void paymentAccountsHaveNoOverdraft() {
            // The balance at a payment institution is not a deposit: it must be segregated at the
            // central bank rather than lent, so there is nothing to lend the customer against it.
            BankAccount payment = new BankAccount(
                    Ulid.next(),
                    BranchAccountNumber.of(ISPB, "0001", "555", "0", AccountKind.PAYMENT),
                    "cus-2", AccountKind.PAYMENT, Currencies.BRL,
                    AccountCode.of("2.2.payment"), LocalDate.of(2024, 5, 1));

            AccountException refusal = assertThrows(AccountException.class,
                    () -> payment.setOverdraftLimit(brl(100)));
            assertTrue(refusal.getMessage().contains("not a deposit"), refusal.getMessage());
            assertFalse(AccountKind.PAYMENT.isDeposit());
            assertTrue(AccountKind.CURRENT.isDeposit());
        }

        @Test
        @DisplayName("an account holding money cannot be closed")
        void closingRequiresAZeroBalance() {
            assertThrows(AccountException.class,
                    () -> account.close(LocalDate.of(2026, 3, 10), brl(50), NOW));

            account.place(Hold.cardAuthorisation(brl(10), "AUTH", NOW));
            assertThrows(AccountException.class,
                    () -> account.close(LocalDate.of(2026, 3, 10), brl(0), NOW));

            account.releaseByReference("AUTH");
            account.close(LocalDate.of(2026, 3, 10), brl(0), NOW);
            assertEquals(AccountStatus.CLOSED, account.status());
        }

        @Test
        @DisplayName("a closed account cannot be reopened by a status change")
        void closureIsFinal() {
            account.close(LocalDate.of(2026, 3, 10), brl(0), NOW);
            assertThrows(AccountException.class, () -> account.setStatus(AccountStatus.ACTIVE));
        }

        @Test
        @DisplayName("an account being closed pays out but takes nothing new in")
        void closingAllowsOutwardOnly() {
            account.setStatus(AccountStatus.CLOSING);
            assertTrue(account.status().debitsAllowed());
            assertFalse(account.canCredit());
        }

        @Test
        @DisplayName("a limit or a hold in the wrong currency is refused")
        void currencyIsEnforced() {
            assertThrows(IllegalArgumentException.class,
                    () -> account.setOverdraftLimit(Money.major(100, Currencies.USD)));
            assertThrows(IllegalArgumentException.class, () -> account.place(
                    Hold.cardAuthorisation(Money.major(100, Currencies.USD), "AUTH", NOW)));
            assertThrows(IllegalArgumentException.class,
                    () -> account.setOverdraftLimit(brl(-100)));
        }
    }
}
