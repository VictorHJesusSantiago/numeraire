package com.numeraire.accounts;

/**
 * How one institution computes the check digit on its account numbers.
 *
 * <p>An interface rather than a function because there is no national rule in Brazil: each bank
 * chose its own, and the schemes differ in what they cover (the account alone, or the branch too),
 * in the weights, in the modulus, and in what a remainder of ten means. Any single implementation
 * claiming to validate "a Brazilian account" is wrong for most banks.
 */
public interface CheckDigitScheme {

    /** The institution this scheme belongs to. */
    String institution();

    /** The digit this scheme computes for the given branch and account. */
    String compute(String branch, String account);

    /** Whether the supplied digit is the one this scheme computes. */
    default boolean verify(String branch, String account, String checkDigit) {
        return compute(branch, account).equalsIgnoreCase(checkDigit);
    }
}
