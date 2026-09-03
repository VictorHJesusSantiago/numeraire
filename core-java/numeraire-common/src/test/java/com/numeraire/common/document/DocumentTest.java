package com.numeraire.common.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DocumentTest {

    @Nested
    class CpfCheck {

        @Test
        @DisplayName("accepts real numbers, formatted or not")
        void acceptsValid() {
            assertTrue(Cpf.isValid("529.982.247-25"));
            assertTrue(Cpf.isValid("52998224725"));
            assertTrue(Cpf.isValid("111.444.777-35"));
            assertEquals("52998224725", Cpf.of("529.982.247-25").value());
            assertEquals("529.982.247-25", Cpf.of("52998224725").formatted());
        }

        @Test
        @DisplayName("rejects a single wrong digit")
        void rejectsTypos() {
            // The point of the checksum: one character out and it must not pass.
            assertFalse(Cpf.isValid("529.982.247-26"));
            assertFalse(Cpf.isValid("529.982.247-15"));
            assertFalse(Cpf.isValid("539.982.247-25"));
            assertThrows(IllegalArgumentException.class, () -> Cpf.of("529.982.247-26"));
        }

        @Test
        @DisplayName("rejects repdigits, which the arithmetic alone would accept")
        void rejectsRepdigits() {
            // 111.111.111-11 satisfies the weighted sum. It is excluded by rule, and it is exactly
            // what someone types to find out whether validation exists at all.
            assertFalse(Cpf.isValid("111.111.111-11"));
            assertFalse(Cpf.isValid("00000000000"));
            assertFalse(Cpf.isValid("99999999999"));
        }

        @Test
        @DisplayName("rejects the wrong length and empty input")
        void rejectsMalformed() {
            assertFalse(Cpf.isValid(""));
            assertFalse(Cpf.isValid(null));
            assertFalse(Cpf.isValid("5299822472"));
            assertFalse(Cpf.isValid("529982247251"));
        }

        @Test
        @DisplayName("the masked form keeps the middle and hides the rest")
        void masks() {
            assertEquals("***.982.247-**", Cpf.of("529.982.247-25").masked());
        }

        @Test
        @DisplayName("a check digit of zero comes from a remainder below two")
        void handlesZeroCheckDigit() {
            // The remainder < 2 branch. A validator written as "11 - remainder" without it produces
            // 10 or 11, which are not digits, and the number is wrongly rejected.
            assertTrue(Cpf.isValid("100.000.001-08"), "the first check digit is zero");
            assertTrue(Cpf.isValid("100.000.002-80"), "the second check digit is zero");
            assertTrue(Cpf.isValid("153.509.460-56"));
        }
    }

    @Nested
    class CnpjCheck {

        @Test
        @DisplayName("accepts real numbers")
        void acceptsValid() {
            assertTrue(Cnpj.isValid("11.222.333/0001-81"));
            assertTrue(Cnpj.isValid("11222333000181"));
            assertEquals("11.222.333/0001-81", Cnpj.of("11222333000181").formatted());
        }

        @Test
        @DisplayName("rejects a wrong digit and a repdigit")
        void rejectsInvalid() {
            assertFalse(Cnpj.isValid("11.222.333/0001-82"));
            assertFalse(Cnpj.isValid("11.222.333/0002-81"));
            assertFalse(Cnpj.isValid("11111111111111"));
            assertFalse(Cnpj.isValid("1122233300018"));
        }

        @Test
        @DisplayName("the CPF algorithm does not validate a CNPJ")
        void theTwoSchemesAreNotInterchangeable() {
            // Both are modulo eleven, and the weights differ: the CNPJ cycles 9..2 rather than
            // running down monotonically. Sharing one implementation silently accepts bad numbers.
            assertFalse(Cpf.isValid("11222333000181"));
            assertFalse(Cnpj.isValid("52998224725"));
        }

        @Test
        @DisplayName("branches of one company share a root")
        void identifiesBranches() {
            Cnpj head = Cnpj.of("11.222.333/0001-81");
            Cnpj branch = Cnpj.of("11.222.333/0002-62");

            assertTrue(head.isHeadOffice());
            assertFalse(branch.isHeadOffice());
            assertEquals("0002", branch.branch());
            assertTrue(head.sameCompanyAs(branch), "the same legal entity at two addresses");
            assertFalse(head.equals(branch), "but not the same establishment");
        }
    }

    @Nested
    class IbanCheck {

        @Test
        @DisplayName("accepts the registry's own examples")
        void acceptsValid() {
            assertTrue(Iban.isValid("GB82 WEST 1234 5698 7654 32"));
            assertTrue(Iban.isValid("DE89370400440532013000"));
            assertTrue(Iban.isValid("FR1420041010050500013M02606"));
            assertTrue(Iban.isValid("BR9700360305000010009795493P1"));
        }

        @Test
        @DisplayName("catches a transposition, which is what people actually mistype")
        void catchesTransposition() {
            // Mod-97 catches every adjacent transposition and every single wrong character. That
            // is the difference between a rejected form and money arriving at a stranger.
            assertTrue(Iban.isValid("GB82WEST12345698765432"));
            assertFalse(Iban.isValid("GB82WEST12345698765423"));
            assertFalse(Iban.isValid("GB82WEST12345698767654"));
            assertFalse(Iban.isValid("GB83WEST12345698765432"));
        }

        @Test
        @DisplayName("the country's length is enforced as well as the checksum")
        void enforcesLength() {
            // Mod-97 alone accepts a wrong-length string one time in ninety-seven.
            assertFalse(Iban.isValid("DE8937040044053201300"));
            assertFalse(Iban.isValid("GB82WEST123456987654321"));
        }

        @Test
        @DisplayName("assembling computes the same check digits the registry publishes")
        void assemblesCheckDigits() {
            assertEquals("GB82WEST12345698765432", Iban.assemble("GB", "WEST12345698765432").value());
            assertEquals("DE89370400440532013000", Iban.assemble("DE", "370400440532013000").value());
        }

        @Test
        @DisplayName("parts and display forms")
        void exposesParts() {
            Iban iban = Iban.of("GB82WEST12345698765432");
            assertEquals("GB", iban.country());
            assertEquals("82", iban.checkDigits());
            assertEquals("WEST12345698765432", iban.bban());
            assertEquals("GB82 WEST 1234 5698 7654 32", iban.formatted());
            assertEquals("GB82 **** **** 5432", iban.masked());
        }
    }

    @Nested
    class BicCheck {

        @Test
        @DisplayName("eight and eleven characters both parse, and agree on the institution")
        void parsesBothForms() {
            Bic eight = Bic.of("DEUTDEFF");
            Bic eleven = Bic.of("DEUTDEFF500");

            assertEquals("XXX", eight.branch(), "eight characters means the head office");
            assertEquals("DEUTDEFFXXX", eight.value());
            assertEquals("DEUTDEFF", eight.headOffice());
            assertTrue(eight.sameInstitutionAs(eleven), "same bank, different branch");
            assertFalse(eight.equals(eleven));
        }

        @Test
        @DisplayName("test and passive codes are not reachable")
        void refusesUnreachableCodes() {
            // Character eight: 0 is test-and-training, 1 is a passive participant. Either one on a
            // live payment is a rejection at the network rather than a delivery.
            assertTrue(Bic.of("DEUTDEFF").isReachable());
            assertTrue(Bic.of("DEUTDEF0").isTestCode());
            assertFalse(Bic.of("DEUTDEF0").isReachable());
            assertTrue(Bic.of("DEUTDEF1").isPassive());
            assertFalse(Bic.of("DEUTDEF1").isReachable());
        }

        @Test
        @DisplayName("rejects malformed codes")
        void rejectsMalformed() {
            assertFalse(Bic.isValid("DEUT"));
            assertFalse(Bic.isValid("DEUTDEFF5"));
            assertFalse(Bic.isValid("DEUT1EFF"), "the country part must be letters");
        }
    }

    @Nested
    class AbaCheck {

        @Test
        @DisplayName("accepts routing numbers in use")
        void acceptsValid() {
            assertTrue(AbaRoutingNumber.isValid("021000021"), "JPMorgan Chase");
            assertTrue(AbaRoutingNumber.isValid("011000015"), "Federal Reserve Bank of Boston");
            assertTrue(AbaRoutingNumber.isValid("121000248"), "Wells Fargo");
        }

        @Test
        @DisplayName("the 3-7-1 weighted sum must be a multiple of ten")
        void rejectsWrongDigits() {
            assertFalse(AbaRoutingNumber.isValid("021000022"));
            assertFalse(AbaRoutingNumber.isValid("021000012"));
            assertThrows(IllegalArgumentException.class, () -> AbaRoutingNumber.of("021000022"));
        }

        @Test
        @DisplayName("a prefix outside the issued ranges is rejected even if the sum works out")
        void rejectsUnissuedPrefixes() {
            // 00 is not issued. The checksum has no opinion about it, so the range is checked too.
            assertFalse(AbaRoutingNumber.isValid("000000000"));
            assertFalse(AbaRoutingNumber.isValid("501000024"));
        }
    }
}
