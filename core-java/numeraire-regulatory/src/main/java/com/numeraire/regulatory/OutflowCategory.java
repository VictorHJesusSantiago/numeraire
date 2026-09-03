package com.numeraire.regulatory;

import java.math.BigDecimal;

/**
 * How fast a class of funding is assumed to leave in a thirty-day stress.
 *
 * <p>The spread between the rates is the whole insight of the ratio. An insured retail deposit is
 * assumed to run at 5 percent, because deposit insurance means the depositor has little reason to
 * queue; an unsecured deposit from another financial institution is assumed to run at <b>100
 * percent</b>, because in a stress institutional counterparties withdraw everything and they do it
 * first.
 *
 * <p>That is not a theoretical ordering. It is what happened: retail queues at Northern Rock made
 * the news, and the funding that actually killed it was wholesale. A bank funded by other banks is
 * assumed, correctly, to have no funding at all when it needs it.
 */
public enum OutflowCategory {

    /** Retail, covered by deposit insurance, in an established relationship. */
    RETAIL_STABLE("0.05"),

    /** Retail, uninsured or without an established relationship. */
    RETAIL_LESS_STABLE("0.10"),

    /** A retail term deposit with more than thirty days to run. */
    RETAIL_TERM("0.00"),

    /** Small business, treated like retail. */
    SMALL_BUSINESS_STABLE("0.05"),

    SMALL_BUSINESS_LESS_STABLE("0.10"),

    /**
     * A corporate deposit held for operational purposes -- payroll, clearing, custody.
     *
     * <p>Sticky because moving it means moving the operations it supports, which is why it runs at
     * a quarter rather than at forty percent.
     */
    OPERATIONAL_DEPOSIT("0.25"),

    /** A corporate deposit that is simply parked. */
    CORPORATE_NON_OPERATIONAL("0.40"),

    /** The same, from a sovereign, central bank or public sector entity. */
    SOVEREIGN_NON_OPERATIONAL("0.40"),

    /**
     * Unsecured funding from another financial institution.
     *
     * <p>All of it. A bank funded by other banks is assumed to have no funding at all when it
     * needs it, and that assumption is what the 2008 wholesale funding freeze established.
     */
    FINANCIAL_INSTITUTION("1.00"),

    /** An undrawn committed credit facility to a retail customer. */
    COMMITTED_RETAIL_FACILITY("0.05"),

    /** An undrawn committed credit facility to a company. */
    COMMITTED_CORPORATE_FACILITY("0.10"),

    /** An undrawn committed liquidity facility to a company. */
    COMMITTED_LIQUIDITY_FACILITY("0.30"),

    /** An undrawn committed facility to another financial institution. */
    COMMITTED_FINANCIAL_FACILITY("0.40"),

    /** Secured funding against Level 1 collateral: it rolls. */
    SECURED_LEVEL_1("0.00"),

    /** Secured funding against Level 2A collateral. */
    SECURED_LEVEL_2A("0.15"),

    /** Secured funding against anything else. */
    SECURED_OTHER("1.00");

    private final BigDecimal rate;

    OutflowCategory(String rate) {
        this.rate = new BigDecimal(rate);
    }

    /** The fraction assumed to leave within thirty days. */
    public BigDecimal rate() {
        return rate;
    }

    /** Whether the whole balance is assumed to go. */
    public boolean runsEntirely() {
        return rate.compareTo(BigDecimal.ONE) >= 0;
    }

    /** Whether this is retail or small-business funding, which the ratio treats as sticky. */
    public boolean isSticky() {
        return rate.compareTo(new BigDecimal("0.10")) <= 0;
    }
}
