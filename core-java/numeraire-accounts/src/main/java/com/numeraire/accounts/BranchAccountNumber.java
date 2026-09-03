package com.numeraire.accounts;

import java.util.Objects;

/**
 * A Brazilian account number: an institution, a four-digit branch, and the account with its
 * check digit.
 *
 * <p>Every Brazilian bank computes that check digit differently. There is no national standard --
 * Itau uses one modulo-ten scheme over the branch and account together, Bradesco a modulo-eleven
 * over the account alone, Caixa another over an operation code as well. A single "validate a
 * Brazilian account number" function does not exist, and pretending otherwise means either
 * rejecting valid accounts or accepting invalid ones.
 *
 * <p>So this type does not invent one. It holds the parts, checks the shape, and delegates the
 * digit to a {@link CheckDigitScheme} chosen per institution. Where no scheme is known the number
 * is carried unverified and says so, which is honest: the payment will be validated by the
 * receiving bank, and a wrong digit comes back as a rejection rather than as money delivered to a
 * stranger.
 *
 * <p>The ISPB rather than the old COMPE code is the institution key. COMPE is three digits, has run
 * out of space, and is not issued to the payment institutions that make up most of the Pix
 * directory; the ISPB is eight and identifies everyone in the SPB.
 */
public record BranchAccountNumber(
        String ispb,
        String branch,
        String account,
        String checkDigit,
        AccountKind kind) {

    public BranchAccountNumber {
        Objects.requireNonNull(ispb, "ispb");
        Objects.requireNonNull(branch, "branch");
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(checkDigit, "checkDigit");
        Objects.requireNonNull(kind, "kind");

        if (ispb.length() != 8 || !isDigits(ispb)) {
            throw new IllegalArgumentException("an ISPB is eight digits: " + ispb);
        }
        if (branch.isEmpty() || branch.length() > 5 || !isDigits(branch)) {
            throw new IllegalArgumentException("a branch is up to five digits: " + branch);
        }
        if (account.isEmpty() || account.length() > 20 || !isDigits(account)) {
            throw new IllegalArgumentException("an account number is up to twenty digits: " + account);
        }
        // The digit is one character and may be an X: several schemes use it for a remainder of ten,
        // because ten is not a digit and the alternative -- silently mapping it to zero -- collides
        // with real accounts whose digit is genuinely zero.
        if (checkDigit.length() != 1
                || !(Character.isDigit(checkDigit.charAt(0))
                        || checkDigit.equalsIgnoreCase("X"))) {
            throw new IllegalArgumentException("a check digit is one digit or X: " + checkDigit);
        }
    }

    public static BranchAccountNumber of(
            String ispb, String branch, String account, String checkDigit, AccountKind kind) {
        return new BranchAccountNumber(ispb, branch, account, checkDigit, kind);
    }

    /** Parses {@code 0001/12345678-9}. */
    public static BranchAccountNumber parse(String ispb, String text, AccountKind kind) {
        Objects.requireNonNull(text, "text");
        int slash = text.indexOf('/');
        int dash = text.lastIndexOf('-');
        if (slash < 0 || dash < slash) {
            throw new IllegalArgumentException("expected branch/account-digit, got: " + text);
        }
        return new BranchAccountNumber(
                ispb,
                text.substring(0, slash).trim(),
                text.substring(slash + 1, dash).trim(),
                text.substring(dash + 1).trim(),
                kind);
    }

    private static boolean isDigits(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** The account and its digit, which is how it is written on a transfer instruction. */
    public String accountWithDigit() {
        return account + "-" + checkDigit;
    }

    /** {@code 0001/12345678-9}. */
    public String formatted() {
        return branch + "/" + accountWithDigit();
    }

    /** What a statement shows: the branch, and only the last digits of the account. */
    public String masked() {
        String tail = account.length() <= 4 ? account : account.substring(account.length() - 4);
        return branch + "/****" + tail + "-" + checkDigit;
    }

    /** Whether a scheme verifies this number. Unknown institutions come back empty, not false. */
    public java.util.Optional<Boolean> verify(CheckDigitScheme scheme) {
        return scheme == null
                ? java.util.Optional.empty()
                : java.util.Optional.of(scheme.verify(branch, account, checkDigit));
    }

    @Override
    public String toString() {
        return "ISPB " + ispb + " " + formatted() + " (" + kind + ")";
    }
}
