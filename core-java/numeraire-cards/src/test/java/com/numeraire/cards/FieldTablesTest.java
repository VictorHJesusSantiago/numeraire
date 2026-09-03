package com.numeraire.cards;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.numeraire.cards.iso8583.MerchantCategory;
import com.numeraire.cards.iso8583.PosEntryMode;
import com.numeraire.cards.iso8583.ProcessingCode;
import com.numeraire.cards.iso8583.ResponseCode;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class FieldTablesTest {

    @Nested
    @DisplayName("field 39, the response code")
    class ResponseCodes {

        @Test
        @DisplayName("approval is four codes, not one")
        void approvalIsNotJustZeroZero() {
            // A system that tests equals("00") declines transactions the issuer approved: a partial
            // approval, a VIP approval, and an approval asking to update track 3.
            long approvals = Arrays.stream(ResponseCode.values())
                    .filter(ResponseCode::isApproved)
                    .count();
            assertEquals(4, approvals);

            assertTrue(ResponseCode.PARTIAL_APPROVAL.isApproved());
            assertTrue(ResponseCode.APPROVED_VIP.isApproved());
        }

        @Test
        @DisplayName("a card the issuer wants back is never retried")
        void captureIsNeverRetriable() {
            // The retry is a second attempt on a card already reported lost or stolen, and it is
            // reported as further attempted fraud.
            for (ResponseCode code : ResponseCode.values()) {
                if (code.requiresCardCapture()) {
                    assertFalse(code.isRetriable(), code + " must not be retried");
                    assertTrue(code.retryAfterSeconds().isEmpty(), code.toString());
                }
            }
            assertEquals(4, Arrays.stream(ResponseCode.values())
                    .filter(ResponseCode::requiresCardCapture).count());
        }

        @Test
        @DisplayName("insufficient funds waits a day, because a balance does not change in nine seconds")
        void insufficientFundsBacksOffProperly() {
            assertTrue(ResponseCode.INSUFFICIENT_FUNDS.isRetriable());
            assertEquals(86_400L, ResponseCode.INSUFFICIENT_FUNDS.retryAfterSeconds().orElseThrow());

            // A wrong PIN, by contrast, can be retried the instant the customer types again.
            assertEquals(0L, ResponseCode.INCORRECT_PIN.retryAfterSeconds().orElseThrow());
        }

        @Test
        @DisplayName("a wrong card number is terminal however sure the customer is that it is fine")
        void mistypedNumbersAreTerminal() {
            assertEquals(ResponseCode.Disposition.TERMINAL, ResponseCode.INVALID_CARD_NUMBER.disposition());
            assertEquals(ResponseCode.Disposition.TERMINAL, ResponseCode.EXPIRED_CARD.disposition());
            assertEquals(ResponseCode.Disposition.TERMINAL, ResponseCode.NO_SUCH_ISSUER.disposition());
        }

        @Test
        @DisplayName("the generic decline is retriable and the specific ones are not")
        void doNotHonourIsTheRetriableOne() {
            // 05 hides many causes, some of them transient, so it is the one worth presenting
            // again. 59, suspected fraud, hides exactly one and it is not transient.
            assertTrue(ResponseCode.DO_NOT_HONOUR.isRetriable());
            assertFalse(ResponseCode.SUSPECTED_FRAUD.isRetriable());
        }

        @Test
        @DisplayName("a referral is neither an approval nor a retry")
        void referralIsItsOwnThing() {
            // Treating it as a decline loses a sale the issuer intended to allow; treating it as
            // retriable sends the same message and gets the same referral.
            ResponseCode referral = ResponseCode.REFER_TO_ISSUER;
            assertFalse(referral.isApproved());
            assertFalse(referral.isRetriable());
            assertEquals(ResponseCode.Disposition.REFERRAL, referral.disposition());
        }

        @Test
        @DisplayName("an unknown code declines terminally rather than approving or looping")
        void unknownCodesFailSafe() {
            // Networks add codes. Approving on an unrecognised answer is the worst failure and
            // retrying one forever is the second worst.
            assertTrue(ResponseCode.of("ZZ").isEmpty());
            assertEquals(ResponseCode.Disposition.TERMINAL, ResponseCode.dispositionOf("ZZ"));
            assertEquals(ResponseCode.Disposition.APPROVED, ResponseCode.dispositionOf("00"));
        }

        @Test
        @DisplayName("every code is two characters and no two codes collide")
        void theTableIsWellFormed() {
            // The static initialiser refuses duplicates; this pins the shape as well.
            Set<String> seen = new HashSet<>();
            for (ResponseCode code : ResponseCode.values()) {
                assertEquals(2, code.code().length(), code.toString());
                assertTrue(seen.add(code.code()), "duplicate " + code.code());
                assertEquals(code, ResponseCode.of(code.code()).orElseThrow());
            }
        }
    }

    @Nested
    @DisplayName("field 22, the entry mode")
    class EntryModes {

        @Test
        @DisplayName("it is two facts glued together, so the leading zero matters")
        void twoDigitsThenOne() {
            // 051 read as an integer is 51, which is a different entry mode entirely.
            PosEntryMode chip = PosEntryMode.parse("051");
            assertEquals(5, chip.panEntry());
            assertEquals(1, chip.pinCapability());
            assertEquals("051", chip.render());

            assertEquals(PosEntryMode.PanEntry.CHIP, chip.entry().orElseThrow());
            assertEquals(PosEntryMode.PinCapability.CAN_ACCEPT_PIN, chip.pin().orElseThrow());

            // Same entry method, no keypad. Not an unrelated code.
            assertEquals(PosEntryMode.PanEntry.CHIP, PosEntryMode.parse("050").entry().orElseThrow());
        }

        @Test
        @DisplayName("fallback is card-present and still does not shift liability")
        void fallbackIsTheInterestingCase() {
            // A stripe presented after a chip "failure" is what counterfeit looks like: the
            // fraudster has the stripe data and cannot clone the chip.
            PosEntryMode fallback = PosEntryMode.parse("801");
            assertTrue(fallback.isFallback());
            assertTrue(fallback.isCardPresent());
            assertFalse(fallback.carriesLiabilityShift());

            // A real chip read does both.
            PosEntryMode chip = PosEntryMode.parse("051");
            assertFalse(chip.isFallback());
            assertTrue(chip.carriesLiabilityShift());
        }

        @Test
        @DisplayName("only a genuine chip read shifts liability")
        void liabilityShiftIsNarrow() {
            for (PosEntryMode.PanEntry entry : PosEntryMode.PanEntry.values()) {
                if (entry.carriesLiabilityShift()) {
                    assertTrue(entry == PosEntryMode.PanEntry.CHIP
                                    || entry == PosEntryMode.PanEntry.CONTACTLESS_CHIP,
                            entry + " must not carry the shift");
                }
                // Nothing can shift liability without the card being present.
                if (entry.carriesLiabilityShift()) {
                    assertTrue(entry.isCardPresent(), entry.toString());
                }
            }
        }

        @Test
        @DisplayName("a keyed-in number is a card the merchant never saw")
        void manualEntryIsCardNotPresent() {
            PosEntryMode keyed = PosEntryMode.parse("012");
            assertFalse(keyed.isCardPresent());
            assertFalse(keyed.carriesLiabilityShift());

            assertFalse(PosEntryMode.parse("810").isCardPresent(), "e-commerce");
            assertFalse(PosEntryMode.parse("100").isCardPresent(), "credential on file");
        }

        @Test
        @DisplayName("an unreadable entry mode is treated as card-not-present")
        void unknownIsConservative() {
            // It declines to grant a liability shift on evidence it cannot read.
            PosEntryMode unknown = PosEntryMode.parse("991");
            assertTrue(unknown.entry().isEmpty());
            assertFalse(unknown.isCardPresent());
            assertFalse(unknown.carriesLiabilityShift());
            assertTrue(unknown.describe().contains("99"));
        }

        @Test
        @DisplayName("a broken pinpad is not a pinpad")
        void inoperativePinPad() {
            assertTrue(PosEntryMode.parse("051").canVerifyPin());
            assertFalse(PosEntryMode.parse("058").canVerifyPin());
            assertFalse(PosEntryMode.parse("052").canVerifyPin());
        }

        @Test
        @DisplayName("field 22 is three digits, and anything else is refused")
        void parsingIsStrict() {
            assertThrows(IllegalArgumentException.class, () -> PosEntryMode.parse("51"));
            assertThrows(IllegalArgumentException.class, () -> PosEntryMode.parse("0511"));
            assertThrows(IllegalArgumentException.class, () -> PosEntryMode.parse("05X"));
            assertThrows(IllegalArgumentException.class, () -> PosEntryMode.parse(null));
        }

        @Test
        @DisplayName("every entry mode round-trips through its own rendering")
        void roundTrip() {
            for (PosEntryMode.PanEntry entry : PosEntryMode.PanEntry.values()) {
                for (PosEntryMode.PinCapability pin : PosEntryMode.PinCapability.values()) {
                    PosEntryMode mode = new PosEntryMode(entry.code(), pin.code());
                    assertEquals(mode, PosEntryMode.parse(mode.render()));
                }
            }
        }
    }

    @Nested
    @DisplayName("field 3, the processing code")
    class ProcessingCodes {

        @Test
        @DisplayName("six digits carrying three facts")
        void threeHalves() {
            ProcessingCode code = ProcessingCode.parse("003000");
            assertEquals(0, code.transactionType());
            assertEquals(30, code.fromAccount());
            assertEquals(0, code.toAccount());
            assertEquals(ProcessingCode.TransactionType.PURCHASE, code.type().orElseThrow());
            assertEquals(ProcessingCode.AccountType.CREDIT, code.from().orElseThrow());
        }

        @Test
        @DisplayName("a purchase leaves the destination unspecified because it is the merchant")
        void purchaseHasNoDestinationAccount() {
            ProcessingCode purchase = ProcessingCode.purchase(ProcessingCode.AccountType.CHEQUE);
            assertEquals("001000", purchase.render());
            assertEquals(ProcessingCode.AccountType.UNSPECIFIED, purchase.to().orElseThrow());
            assertTrue(purchase.describe().contains("Conta corrente"));
        }

        @Test
        @DisplayName("a transfer needs both halves and cannot go to itself")
        void transfersNeedTwoAccounts() {
            ProcessingCode transfer = ProcessingCode.transfer(
                    ProcessingCode.AccountType.CHEQUE, ProcessingCode.AccountType.SAVINGS);
            assertEquals("221020", transfer.render());
            assertTrue(transfer.describe().contains("para Poupança"));

            assertThrows(IllegalArgumentException.class, () -> ProcessingCode.transfer(
                    ProcessingCode.AccountType.CHEQUE, ProcessingCode.AccountType.CHEQUE));
        }

        @Test
        @DisplayName("cash is a different question from whether money moves")
        void cashIsNotTheSameAsFinancial() {
            // Both are financial; only one hands over banknotes, and only one is priced as cash.
            assertTrue(ProcessingCode.purchase(ProcessingCode.AccountType.CREDIT).isFinancial());
            assertFalse(ProcessingCode.purchase(ProcessingCode.AccountType.CREDIT).dispensesCash());

            assertTrue(ProcessingCode.withdrawal(ProcessingCode.AccountType.CREDIT).dispensesCash());
            assertTrue(ProcessingCode.TransactionType.PURCHASE_WITH_CASHBACK.dispensesCash());
        }

        @Test
        @DisplayName("an enquiry carrying an amount is malformed, not merely odd")
        void enquiriesRequireZero() {
            ProcessingCode enquiry = new ProcessingCode(30, 10, 0);
            assertFalse(enquiry.isFinancial());
            assertTrue(enquiry.requiresZeroAmount());

            assertFalse(ProcessingCode.purchase(ProcessingCode.AccountType.CHEQUE)
                    .requiresZeroAmount());
        }

        @Test
        @DisplayName("money flowing towards the cardholder is its own category")
        void refundsAndDeposits() {
            assertTrue(ProcessingCode.TransactionType.REFUND.isCredit());
            assertTrue(ProcessingCode.TransactionType.DEPOSIT.isCredit());
            assertFalse(ProcessingCode.TransactionType.PURCHASE.isCredit());
        }

        @Test
        @DisplayName("an unknown transaction type is assumed to move money")
        void unknownIsAssumedFinancial() {
            // The safe way round: a code this table does not know is not waved through as a
            // zero-value enquiry.
            ProcessingCode unknown = new ProcessingCode(77, 10, 0);
            assertTrue(unknown.type().isEmpty());
            assertTrue(unknown.isFinancial());
            assertFalse(unknown.requiresZeroAmount());
        }

        @Test
        @DisplayName("field 3 is six digits, and anything else is refused")
        void parsingIsStrict() {
            assertThrows(IllegalArgumentException.class, () -> ProcessingCode.parse("3000"));
            assertThrows(IllegalArgumentException.class, () -> ProcessingCode.parse("0030001"));
            assertThrows(IllegalArgumentException.class, () -> ProcessingCode.parse("00300X"));
        }
    }

    @Nested
    @DisplayName("field 18, the merchant category")
    class MerchantCategories {

        @Test
        @DisplayName("cash wearing a purchase's clothes earns no interest-free period")
        void quasiCashIsPricedAsCash() {
            // The direct financial loss: pricing these as purchases lends money free to someone
            // who walked out with banknotes.
            assertTrue(MerchantCategory.ATM_CASH.isQuasiCash());
            assertTrue(MerchantCategory.MONEY_TRANSFER.isQuasiCash());
            assertTrue(MerchantCategory.QUASI_CASH_FOREIGN_CURRENCY.isQuasiCash());
            assertTrue(MerchantCategory.SECURITIES.isQuasiCash());

            for (MerchantCategory category : MerchantCategory.values()) {
                assertEquals(!category.isQuasiCash(), category.earnsInterestFreePeriod(),
                        category.toString());
            }
        }

        @Test
        @DisplayName("gambling is cash even though it is filed as restricted")
        void gamblingIsBothThings() {
            // Chips are cash and a funded betting account is a withdrawal, so the classification
            // has to answer both questions rather than picking one.
            assertEquals(MerchantCategory.Risk.RESTRICTED, MerchantCategory.GAMBLING.risk());
            assertTrue(MerchantCategory.GAMBLING.isQuasiCash());
            assertFalse(MerchantCategory.GAMBLING.earnsInterestFreePeriod());
        }

        @Test
        @DisplayName("a meal card buys meals and a food card buys groceries")
        void benefitCardsAreStatutorilyNarrow() {
            assertTrue(MerchantCategory.RESTAURANT.isAllowedFor(MerchantCategory.Product.MEAL_VOUCHER));
            assertTrue(MerchantCategory.FAST_FOOD.isAllowedFor(MerchantCategory.Product.MEAL_VOUCHER));
            assertFalse(MerchantCategory.GROCERY.isAllowedFor(MerchantCategory.Product.MEAL_VOUCHER));

            assertTrue(MerchantCategory.GROCERY.isAllowedFor(MerchantCategory.Product.FOOD_VOUCHER));
            assertFalse(MerchantCategory.RESTAURANT.isAllowedFor(MerchantCategory.Product.FOOD_VOUCHER));

            // Neither buys a television.
            assertFalse(MerchantCategory.ELECTRONICS.isAllowedFor(MerchantCategory.Product.MEAL_VOUCHER));
            assertFalse(MerchantCategory.JEWELLERY.isAllowedFor(MerchantCategory.Product.FOOD_VOUCHER));
        }

        @Test
        @DisplayName("the refusal names the category, because 'restricted card' explains nothing")
        void refusalIsLegible() {
            String refusal = MerchantCategory.JEWELLERY
                    .refusalFor(MerchantCategory.Product.MEAL_VOUCHER).orElseThrow();
            assertTrue(refusal.contains("Joalherias"), refusal);

            assertTrue(MerchantCategory.RESTAURANT
                    .refusalFor(MerchantCategory.Product.MEAL_VOUCHER).isEmpty());
        }

        @Test
        @DisplayName("a corporate card is barred from restricted categories and nothing else")
        void corporateCards() {
            assertFalse(MerchantCategory.GAMBLING.isAllowedFor(MerchantCategory.Product.CORPORATE));
            assertFalse(MerchantCategory.LIQUOR.isAllowedFor(MerchantCategory.Product.CORPORATE));
            assertTrue(MerchantCategory.HOTEL.isAllowedFor(MerchantCategory.Product.CORPORATE));
            assertTrue(MerchantCategory.AIRLINE.isAllowedFor(MerchantCategory.Product.CORPORATE));
        }

        @Test
        @DisplayName("an ordinary credit or debit card goes anywhere in the table")
        void ordinaryCardsAreUnrestricted() {
            for (MerchantCategory category : MerchantCategory.values()) {
                assertTrue(category.isAllowedFor(MerchantCategory.Product.CREDIT), category.toString());
                assertTrue(category.isAllowedFor(MerchantCategory.Product.DEBIT), category.toString());
            }
        }

        @Test
        @DisplayName("an unlisted code is standard, because declining every shop is worse")
        void unknownIsStandard() {
            // The restricted list is the exception and has to be explicit to be one. Treating
            // anything unlisted as restricted declines ordinary shops the table has not reached.
            assertTrue(MerchantCategory.of(5811).isEmpty());
            assertEquals(MerchantCategory.Risk.STANDARD, MerchantCategory.riskOf(5811));
        }

        @Test
        @DisplayName("every code is four digits and no two categories collide")
        void theTableIsWellFormed() {
            Set<Integer> seen = new HashSet<>();
            for (MerchantCategory category : MerchantCategory.values()) {
                assertTrue(category.code() >= 1000 && category.code() <= 9999, category.toString());
                assertTrue(seen.add(category.code()), "duplicate " + category.code());
                assertEquals(category, MerchantCategory.of(category.code()).orElseThrow());
            }
        }
    }
}
