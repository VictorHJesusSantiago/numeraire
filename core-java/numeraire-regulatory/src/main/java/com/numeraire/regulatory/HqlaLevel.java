package com.numeraire.regulatory;

import java.math.BigDecimal;

/**
 * How liquid an asset is assumed to be in a stress, and what it is assumed to lose.
 *
 * <p>The haircut is the point. An asset counts towards the buffer at what it would fetch when
 * everyone is selling, not at its market value on a calm day -- and the two diverge most for
 * exactly the assets a bank would rather count in full.
 *
 * <p>Level 1 has no haircut, which is a statement that cash and the best sovereign debt can be
 * turned into cash at par under any conditions. That assumption held in 2008 and is doing a great
 * deal of work: it is also the assumption that makes a bank's own government's debt attractive to
 * hold in unlimited quantity, alongside its zero risk weight.
 */
public enum HqlaLevel {

    /**
     * Cash, central bank reserves, and sovereign debt of the highest quality. No haircut, no cap.
     */
    LEVEL_1("0", "cash, reserves and top-quality sovereigns"),

    /**
     * Sovereign and corporate debt of good quality. A 15 percent haircut, and capped.
     *
     * <p>Corporate bonds rated AA- or better, covered bonds, and sovereign debt at a 20 percent
     * risk weight.
     */
    LEVEL_2A("0.15", "high-grade corporate and covered bonds"),

    /**
     * Lower-grade corporate debt, some equities and residential mortgage-backed securities.
     *
     * <p>A 50 percent haircut, and a tighter cap. The size of the haircut is the regulator saying
     * plainly that it does not believe these can be sold in a stress at anything like their quoted
     * price -- which is what happened to them.
     */
    LEVEL_2B("0.50", "lower-grade corporate debt, some equities and RMBS");

    private final BigDecimal haircut;
    private final String description;

    HqlaLevel(String haircut, String description) {
        this.haircut = new BigDecimal(haircut);
        this.description = description;
    }

    /** The fraction of market value assumed to be lost on sale in a stress. */
    public BigDecimal haircut() {
        return haircut;
    }

    public String description() {
        return description;
    }

    /** Whether this level is subject to the 40 percent cap on the stock. */
    public boolean isCapped() {
        return this != LEVEL_1;
    }
}
