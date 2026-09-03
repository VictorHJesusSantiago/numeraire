package com.numeraire.regulatory;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The liquidity coverage ratio: enough liquid assets to survive thirty days of a run.
 *
 * <p>It exists because 2008 was not a solvency crisis for most of the institutions that failed
 * first. Northern Rock and Bear Stearns were adequately capitalised on paper; they died because
 * short-term funding stopped rolling over and the assets they held could not be sold fast enough at
 * any price they could bear. Capital answers "is the bank worth something"; the LCR answers "can it
 * pay tomorrow", and the two are genuinely different questions.
 *
 * <p>The ratio is high-quality liquid assets over net outflows in a thirty-day stress, and it must
 * be at least 100 percent. Three rules inside it do most of the work, and each is a real
 * constraint that a naive sum ignores:
 *
 * <ol>
 *   <li><b>Level 2 assets are capped at 40 percent of the total stock</b>, and Level 2B within that
 *       at 15 percent. A bank cannot meet the ratio on corporate bonds and equities: the caps force
 *       the majority into cash and sovereigns. Summing the haircut assets without applying the caps
 *       overstates the buffer, and overstates it most for the banks holding the least liquid mix.
 *   <li><b>Inflows are capped at 75 percent of outflows.</b> A bank cannot assume its way to a
 *       ratio by counting money it expects to receive -- at least a quarter of the outflow must be
 *       covered by assets it already holds. In a real stress the inflows are exactly what stops
 *       arriving.
 *   <li><b>The outflow rate depends on who the depositor is.</b> An insured retail deposit runs at
 *       5 percent; an uninsured deposit from another financial institution runs at 100. Funding
 *       from banks is assumed to vanish entirely, which is what actually happened.
 * </ol>
 */
public final class LiquidityCoverage {

    private static final MathContext PRECISION = new MathContext(12, RoundingMode.HALF_EVEN);

    /** The minimum, as a fraction. */
    public static final BigDecimal MINIMUM = BigDecimal.ONE;

    /** Level 2 assets may not exceed this share of the total stock. */
    public static final BigDecimal LEVEL_2_CAP = new BigDecimal("0.40");

    /** Level 2B assets may not exceed this share. */
    public static final BigDecimal LEVEL_2B_CAP = new BigDecimal("0.15");

    /** Inflows may not offset more than this share of outflows. */
    public static final BigDecimal INFLOW_CAP = new BigDecimal("0.75");

    private final CurrencyUnit currency;
    private final List<LiquidAsset> assets;
    private final List<CashFlow> outflows;
    private final List<CashFlow> inflows;

    private LiquidityCoverage(
            CurrencyUnit currency, List<LiquidAsset> assets,
            List<CashFlow> outflows, List<CashFlow> inflows) {
        this.currency = currency;
        this.assets = List.copyOf(assets);
        this.outflows = List.copyOf(outflows);
        this.inflows = List.copyOf(inflows);
    }

    public static Builder in(CurrencyUnit currency) {
        return new Builder(currency);
    }

    public static Builder inReais() {
        return new Builder(Currencies.BRL);
    }

    public static final class Builder {

        private final CurrencyUnit currency;
        private final List<LiquidAsset> assets = new ArrayList<>();
        private final List<CashFlow> outflows = new ArrayList<>();
        private final List<CashFlow> inflows = new ArrayList<>();

        private Builder(CurrencyUnit currency) {
            this.currency = Objects.requireNonNull(currency, "currency");
        }

        public Builder asset(String description, HqlaLevel level, Money marketValue) {
            assets.add(new LiquidAsset(description, level, marketValue));
            return this;
        }

        public Builder outflow(String description, OutflowCategory category, Money balance) {
            outflows.add(new CashFlow(description, category.rate(), balance, category.name()));
            return this;
        }

        /** An outflow at a rate the standard does not tabulate -- a committed facility, say. */
        public Builder outflow(String description, BigDecimal rate, Money balance) {
            outflows.add(new CashFlow(description, rate, balance, "custom"));
            return this;
        }

        public Builder inflow(String description, BigDecimal rate, Money balance) {
            inflows.add(new CashFlow(description, rate, balance, "inflow"));
            return this;
        }

        public LiquidityCoverage build() {
            return new LiquidityCoverage(currency, assets, outflows, inflows);
        }
    }

    /** One holding in the liquid asset buffer. */
    public record LiquidAsset(String description, HqlaLevel level, Money marketValue) {

        /** The value after the level's haircut: what it is assumed to fetch in a stress. */
        public Money afterHaircut() {
            return marketValue.times(
                    BigDecimal.ONE.subtract(level.haircut()), RoundingMode.DOWN);
        }
    }

    /** One expected movement in the thirty-day window. */
    public record CashFlow(String description, BigDecimal rate, Money balance, String category) {

        /** The amount assumed to move: the balance times the stress rate. */
        public Money stressed() {
            return balance.times(rate, RoundingMode.HALF_UP);
        }
    }

    // ------------------------------------------------------------------ the buffer

    private Money haircutTotal(HqlaLevel level) {
        Money total = Money.zero(currency);
        for (LiquidAsset asset : assets) {
            if (asset.level() == level) {
                total = total.plus(asset.afterHaircut());
            }
        }
        return total;
    }

    /** Level 1: cash, reserves and the best sovereigns. No haircut and no cap. */
    public Money level1() {
        return haircutTotal(HqlaLevel.LEVEL_1);
    }

    /** Level 2A after its haircut, before the cap. */
    public Money level2aUncapped() {
        return haircutTotal(HqlaLevel.LEVEL_2A);
    }

    /** Level 2B after its haircut, before the cap. */
    public Money level2bUncapped() {
        return haircutTotal(HqlaLevel.LEVEL_2B);
    }

    /**
     * The stock of high-quality liquid assets, with both caps applied.
     *
     * <p>The caps bind against the total stock including the capped assets themselves, so they are
     * expressed as a proportion of Level 1: Level 2 may be at most two thirds of Level 1, which is
     * the same thing as 40 percent of the total. Applying the caps as a straight 40 percent of the
     * uncapped sum is the common error and it lets through more than the rule permits.
     */
    public Money totalStock() {
        Money level1 = level1();

        // Level 2B first: it is capped inside the Level 2 allowance, at 15 percent of the total.
        Money level2b = level2bUncapped().min(allowanceAgainst(level1, LEVEL_2B_CAP));
        Money level2 = level2aUncapped().plus(level2b)
                .min(allowanceAgainst(level1, LEVEL_2_CAP));

        return level1.plus(level2);
    }

    /**
     * How much capped asset a given Level 1 stock permits: {@code L1 * cap / (1 - cap)}.
     *
     * <p>Multiplied before it is divided, and the division is the last operation. Dividing first --
     * computing the ratio 0.15/0.85 and then applying it -- rounds at the fifteenth place and the
     * error surfaces as a whole centavo on a stock of tens of millions, which then makes a bank
     * appear a centavo short of a cap it exactly meets.
     */
    private static Money allowanceAgainst(Money level1, BigDecimal cap) {
        long numerator = cap.movePointRight(2).longValueExact();
        long denominator = 100L - numerator;
        return level1.times(numerator).dividedBy(denominator, RoundingMode.DOWN);
    }

    /** How much of the Level 2 stock the caps excluded. */
    public Money stockExcludedByCaps() {
        Money uncapped = level1().plus(level2aUncapped()).plus(level2bUncapped());
        return uncapped.minus(totalStock());
    }

    // ------------------------------------------------------------------ the flows

    public Money grossOutflows() {
        Money total = Money.zero(currency);
        for (CashFlow flow : outflows) {
            total = total.plus(flow.stressed());
        }
        return total;
    }

    public Money grossInflows() {
        Money total = Money.zero(currency);
        for (CashFlow flow : inflows) {
            total = total.plus(flow.stressed());
        }
        return total;
    }

    /**
     * Inflows, after the 75 percent cap.
     *
     * <p>A bank cannot assume its way to a ratio by counting money it expects to receive. In a real
     * stress the inflows are exactly what stops arriving, which is why at least a quarter of the
     * outflow has to be covered by assets already held.
     */
    public Money cappedInflows() {
        return grossInflows().min(grossOutflows().times(INFLOW_CAP, RoundingMode.DOWN));
    }

    /** Outflows less capped inflows: what the buffer has to cover. */
    public Money netOutflows() {
        Money net = grossOutflows().minus(cappedInflows());
        // Never negative: a bank expecting more than it pays out still needs a buffer, and the
        // floor is what the cap is for.
        return net.isNegative() ? Money.zero(currency) : net;
    }

    // ------------------------------------------------------------------ the ratio

    public BigDecimal ratio() {
        if (netOutflows().isZero()) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(totalStock().minorUnits())
                .divide(BigDecimal.valueOf(netOutflows().minorUnits()), PRECISION);
    }

    public boolean meetsMinimum() {
        return ratio().compareTo(MINIMUM) >= 0;
    }

    /** How much more liquid asset would bring the ratio to 100 percent. */
    public Money shortfall() {
        Money required = netOutflows();
        return required.isGreaterThan(totalStock())
                ? required.minus(totalStock())
                : Money.zero(currency);
    }

    /** The findings, in the words a supervisory report uses. */
    public List<String> findings() {
        List<String> findings = new ArrayList<>();
        if (!meetsMinimum()) {
            findings.add("the liquidity coverage ratio is " + percent(ratio())
                    + " against a minimum of 100%: a shortfall of " + shortfall());
        }
        if (stockExcludedByCaps().isPositive()) {
            findings.add(stockExcludedByCaps() + " of level 2 assets is excluded by the caps;"
                    + " the buffer cannot be met on corporate bonds and equities");
        }
        if (grossInflows().isGreaterThan(cappedInflows())) {
            findings.add(grossInflows().minus(cappedInflows())
                    + " of expected inflow is disregarded by the 75% cap");
        }
        return findings;
    }

    private static String percent(BigDecimal fraction) {
        return fraction.multiply(BigDecimal.valueOf(100))
                .setScale(1, RoundingMode.HALF_EVEN).toPlainString() + "%";
    }

    @Override
    public String toString() {
        return "LCR " + percent(ratio()) + " (" + totalStock() + " over " + netOutflows() + ")"
                + (meetsMinimum() ? "" : " -- BELOW MINIMUM");
    }
}
