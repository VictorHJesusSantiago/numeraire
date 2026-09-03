package com.numeraire.regulatory;

import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The risk weight an exposure carries under the Basel III standardised approach.
 *
 * <p>The weight is what turns a balance sheet into risk-weighted assets, and the whole capital
 * framework rests on it. A hundred reais lent to the federal government in its own currency carries
 * no capital requirement at all; a hundred reais lent unsecured to a small company carries a
 * hundred percent, and a past-due one can carry a hundred and fifty.
 *
 * <p>That is the mechanism by which capital rules shape lending, and it is also the mechanism by
 * which they are gamed: an exposure that can be re-labelled into a lighter bucket needs less
 * capital for the same economic risk. Sovereign debt at zero percent is the largest single instance
 * of it, and it is why a bank can hold an unlimited amount of its own government's bonds without
 * putting up a cent of capital.
 *
 * <p>The weights here are the standardised ones. A bank with model approval uses its own, which is
 * a different regime and a different set of arguments.
 */
public enum RiskWeight {

    /** Cash, and central bank reserves. */
    CASH("0"),

    /** A sovereign exposure in its own currency. Zero, which is a policy choice and not a fact. */
    SOVEREIGN_DOMESTIC("0"),

    /** A sovereign rated below investment grade. */
    SOVEREIGN_UNRATED("1.00"),

    /** A multilateral development bank on the qualifying list. */
    MULTILATERAL_DEVELOPMENT_BANK("0"),

    /** A short-term exposure to another bank. */
    BANK_SHORT_TERM("0.20"),

    /** An ordinary exposure to another bank. */
    BANK("0.50"),

    /** A rated corporate, investment grade. */
    CORPORATE_INVESTMENT_GRADE("0.65"),

    /** An ordinary corporate. */
    CORPORATE("1.00"),

    /** A corporate rated below investment grade. */
    CORPORATE_SPECULATIVE("1.50"),

    /** Retail lending that qualifies as part of a granular pool. */
    RETAIL("0.75"),

    /**
     * A residential mortgage within the loan-to-value threshold.
     *
     * <p>The low weight assumes the property can be sold for something like its valuation. It is
     * the assumption that failed in 2008, and the framework's answer was to make the weight depend
     * on the loan-to-value rather than to raise it uniformly.
     */
    RESIDENTIAL_MORTGAGE("0.20"),

    /** A residential mortgage above the threshold. */
    RESIDENTIAL_MORTGAGE_HIGH_LTV("0.50"),

    /** Commercial property. */
    COMMERCIAL_MORTGAGE("0.60"),

    /** An exposure ninety days past due, unsecured. */
    PAST_DUE("1.50"),

    /** Equity held in the banking book. */
    EQUITY("2.50"),

    /** Anything not otherwise classified. */
    OTHER("1.00");

    private final BigDecimal weight;

    RiskWeight(String weight) {
        this.weight = new BigDecimal(weight);
    }

    public BigDecimal weight() {
        return weight;
    }

    /** The risk-weighted amount of an exposure in this bucket. */
    public Money apply(Money exposure) {
        return exposure.times(weight, RoundingMode.HALF_UP);
    }

    /** Whether this bucket consumes no capital at all. */
    public boolean isZeroWeighted() {
        return weight.signum() == 0;
    }

    /**
     * The mortgage weight for a loan-to-value ratio.
     *
     * <p>The threshold is the point: the weight is a function of how much equity the borrower has,
     * not of the fact that a property is involved. A ninety-five percent mortgage is not the same
     * risk as a fifty percent one, and treating them alike is what the framework stopped doing.
     */
    public static RiskWeight forMortgage(BigDecimal loanToValue) {
        return loanToValue.compareTo(new BigDecimal("0.80")) <= 0
                ? RESIDENTIAL_MORTGAGE
                : RESIDENTIAL_MORTGAGE_HIGH_LTV;
    }
}
