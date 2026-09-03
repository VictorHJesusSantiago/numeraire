package com.numeraire.regulatory;

import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The net stable funding ratio: enough long-term funding for the long-term assets.
 *
 * <p>It is the LCR's other half and it asks a different question. The LCR asks whether the bank
 * survives thirty days; the NSFR asks whether its funding structure is sustainable over a year.
 * A bank can pass the first and fail the second by holding a large liquid buffer funded entirely
 * overnight -- which is precisely the position that killed the institutions of 2008, and precisely
 * what a thirty-day test cannot see.
 *
 * <p>The two sides:
 *
 * <ul>
 *   <li><b>Available stable funding</b> weights liabilities by how likely they are to still be
 *       there in a year. Capital counts at 100 percent, retail deposits at 90 or 95, wholesale
 *       funding under a year at 50 or nothing.
 *   <li><b>Required stable funding</b> weights assets by how hard they are to turn into cash and
 *       how long they tie money up. Cash requires nothing; a mortgage requires 65 percent; an
 *       encumbered asset requires 100 regardless of what it is.
 * </ul>
 *
 * <p><b>Encumbrance is the factor that surprises people.</b> An asset pledged as collateral cannot
 * be sold, so it requires full stable funding however liquid it would otherwise be. A bank that
 * pledges its government bonds for repo funding has converted a zero-requirement asset into a
 * hundred-percent one, and the repo it raised is short-term funding that counts for little on the
 * other side. Repo-funding a liquid portfolio therefore fails the NSFR twice over, which is exactly
 * the behaviour the ratio was written to stop.
 */
public final class StableFunding {

    private static final MathContext PRECISION = new MathContext(12, RoundingMode.HALF_EVEN);

    /** The minimum, as a fraction. */
    public static final BigDecimal MINIMUM = BigDecimal.ONE;

    private final CurrencyUnit currency;
    private final List<Item> funding = new ArrayList<>();
    private final List<Item> assets = new ArrayList<>();

    /** One liability or asset, with its weight. */
    public record Item(String description, Money amount, BigDecimal factor, boolean encumbered) {

        public Item {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(factor, "factor");
            if (factor.signum() < 0 || factor.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("a weight is between 0 and 1: " + factor);
            }
        }

        /** The weighted amount. An encumbered asset weighs fully whatever its own factor says. */
        public Money weighted() {
            BigDecimal effective = encumbered ? BigDecimal.ONE : factor;
            return amount.times(effective, RoundingMode.HALF_UP);
        }
    }

    /** How likely a liability is to still be there in a year. */
    public enum FundingCategory {
        /** Capital and borrowings over a year. */
        CAPITAL("1.00"),
        /** Stable retail deposits: insured, in an established relationship. */
        RETAIL_STABLE("0.95"),
        /** Less stable retail deposits. */
        RETAIL_LESS_STABLE("0.90"),
        /** Corporate and operational deposits under a year. */
        WHOLESALE_UNDER_YEAR("0.50"),
        /**
         * Funding from another financial institution, under six months.
         *
         * <p>Nothing. It is assumed not to be there, which is the same assumption the LCR makes
         * and for the same reason.
         */
        FINANCIAL_SHORT("0.00");

        private final BigDecimal factor;

        FundingCategory(String factor) {
            this.factor = new BigDecimal(factor);
        }

        public BigDecimal factor() {
            return factor;
        }
    }

    /** How much stable funding an asset ties up. */
    public enum AssetCategory {
        /** Cash and central bank reserves. */
        CASH("0.00"),
        /** Level 1 liquid assets. */
        LEVEL_1("0.05"),
        /** Level 2A liquid assets. */
        LEVEL_2A("0.15"),
        /** Level 2B liquid assets. */
        LEVEL_2B("0.50"),
        /** Loans to financial institutions, under a year. */
        FINANCIAL_LOAN_SHORT("0.15"),
        /** Performing retail and small business loans under a year. */
        RETAIL_LOAN_SHORT("0.50"),
        /** Residential mortgages and other loans over a year. */
        MORTGAGE("0.65"),
        /** Other performing loans over a year. */
        CORPORATE_LOAN_LONG("0.85"),
        /** Non-performing loans, fixed assets, anything else. */
        OTHER("1.00");

        private final BigDecimal factor;

        AssetCategory(String factor) {
            this.factor = new BigDecimal(factor);
        }

        public BigDecimal factor() {
            return factor;
        }
    }

    public StableFunding(CurrencyUnit currency) {
        this.currency = Objects.requireNonNull(currency, "currency");
    }

    public StableFunding funding(String description, FundingCategory category, Money amount) {
        funding.add(new Item(description, amount, category.factor(), false));
        return this;
    }

    public StableFunding asset(String description, AssetCategory category, Money amount) {
        assets.add(new Item(description, amount, category.factor(), false));
        return this;
    }

    /**
     * An asset pledged as collateral.
     *
     * <p>It cannot be sold, so it requires full stable funding however liquid it would otherwise
     * be. Pledging government bonds for repo funding converts a five-percent asset into a
     * hundred-percent one, and the repo raised counts for little on the other side.
     */
    public StableFunding encumbered(String description, AssetCategory category, Money amount) {
        assets.add(new Item(description, amount, category.factor(), true));
        return this;
    }

    // ------------------------------------------------------------------ the two sides

    public Money availableStableFunding() {
        Money total = Money.zero(currency);
        for (Item item : funding) {
            total = total.plus(item.weighted());
        }
        return total;
    }

    public Money requiredStableFunding() {
        Money total = Money.zero(currency);
        for (Item item : assets) {
            total = total.plus(item.weighted());
        }
        return total;
    }

    /** How much extra requirement the encumbrance created. */
    public Money encumbrancePenalty() {
        Money penalty = Money.zero(currency);
        for (Item item : assets) {
            if (item.encumbered()) {
                penalty = penalty.plus(
                        item.weighted().minus(item.amount().times(item.factor(), RoundingMode.HALF_UP)));
            }
        }
        return penalty;
    }

    public BigDecimal ratio() {
        if (requiredStableFunding().isZero()) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(availableStableFunding().minorUnits())
                .divide(BigDecimal.valueOf(requiredStableFunding().minorUnits()), PRECISION);
    }

    public boolean meetsMinimum() {
        return ratio().compareTo(MINIMUM) >= 0;
    }

    /** How much more stable funding would bring the ratio to 100 percent. */
    public Money shortfall() {
        Money required = requiredStableFunding();
        return required.isGreaterThan(availableStableFunding())
                ? required.minus(availableStableFunding())
                : Money.zero(currency);
    }

    public List<String> findings() {
        List<String> findings = new ArrayList<>();
        if (!meetsMinimum()) {
            findings.add("the net stable funding ratio is " + percent(ratio())
                    + " against a minimum of 100%: a shortfall of " + shortfall());
        }
        if (encumbrancePenalty().isPositive()) {
            findings.add("encumbrance adds " + encumbrancePenalty()
                    + " to the requirement; a pledged asset cannot be sold and requires full stable"
                    + " funding however liquid it would otherwise be");
        }
        return findings;
    }

    private static String percent(BigDecimal fraction) {
        return fraction.multiply(BigDecimal.valueOf(100))
                .setScale(1, RoundingMode.HALF_EVEN).toPlainString() + "%";
    }

    @Override
    public String toString() {
        return "NSFR " + percent(ratio()) + " (" + availableStableFunding() + " over "
                + requiredStableFunding() + ")" + (meetsMinimum() ? "" : " -- BELOW MINIMUM");
    }
}
