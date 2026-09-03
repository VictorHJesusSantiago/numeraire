package com.numeraire.common.money;

/**
 * Thrown when two amounts in different currencies are combined.
 *
 * <p>It is unchecked and it is never caught internally. Adding dollars to reais is not a condition
 * to recover from at run time; it is a statement that some earlier code lost track of what it was
 * holding, and the only safe response is to stop before the number reaches a ledger. Converting
 * between currencies is an explicit operation with a rate, a timestamp and a spread -- see the fx
 * module -- and it never happens implicitly as a side effect of an addition.
 */
public class CurrencyMismatchException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final CurrencyUnit left;
    private final CurrencyUnit right;

    public CurrencyMismatchException(CurrencyUnit left, CurrencyUnit right) {
        super("cannot combine " + left.code() + " with " + right.code()
                + ": convert explicitly through the fx module");
        this.left = left;
        this.right = right;
    }

    public CurrencyUnit left() {
        return left;
    }

    public CurrencyUnit right() {
        return right;
    }
}
