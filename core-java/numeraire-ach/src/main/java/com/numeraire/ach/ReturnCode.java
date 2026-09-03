package com.numeraire.ach;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * NACHA return codes, and the windows that go with them.
 *
 * <p>The window is the part that matters and it is not uniform. Most returns must be made by the
 * opening of the second banking day after settlement -- two days, and then the money is the
 * originator's. But an unauthorised debit against a <b>consumer</b> account can be returned for
 * <b>sixty calendar days</b>, on the customer's written statement alone, and the originator has no
 * say in it.
 *
 * <p>That sixty-day window is why ACH debits behave so differently from wires. An originator who
 * treats a settled debit as final money is right for the two-day codes and wrong for R05, R07, R10,
 * R29 and R51, which are exactly the ones a fraudulent or disputed transaction comes back under. A
 * company that ships goods on day three against a consumer debit is exposed for another
 * fifty-seven.
 *
 * <p>An unrecognised code is never treated as acceptance. NACHA adds codes, and the ones in the R5x
 * range are scheme-specific enough that an unfamiliar one is far more likely to be a return than a
 * success.
 */
public enum ReturnCode {

    // ------------------------------------------------------------------ two banking days

    R01("Insufficient funds", Window.TWO_BANKING_DAYS, true),
    R02("Account closed", Window.TWO_BANKING_DAYS, false),
    R03("No account or unable to locate account", Window.TWO_BANKING_DAYS, false),
    R04("Invalid account number structure", Window.TWO_BANKING_DAYS, false),
    R06("Returned per the ODFI's request", Window.TWO_BANKING_DAYS, false),
    R08("Payment stopped", Window.TWO_BANKING_DAYS, false),
    R09("Uncollected funds", Window.TWO_BANKING_DAYS, true),
    R12("Account sold to another institution", Window.TWO_BANKING_DAYS, false),
    R13("Invalid ACH routing number", Window.TWO_BANKING_DAYS, false),
    R14("Representative payee deceased or unable to continue", Window.TWO_BANKING_DAYS, false),
    R15("Beneficiary or account holder deceased", Window.TWO_BANKING_DAYS, false),
    R16("Account frozen", Window.TWO_BANKING_DAYS, false),
    R20("Non-transaction account", Window.TWO_BANKING_DAYS, false),
    R23("Credit entry refused by the receiver", Window.TWO_BANKING_DAYS, false),
    R24("Duplicate entry", Window.TWO_BANKING_DAYS, false),

    // ------------------------------------------------------------------ sixty calendar days

    /** The receiver revoked the authorisation. Consumer accounts only. */
    R07("Authorisation revoked by the customer", Window.SIXTY_CALENDAR_DAYS, false),

    /** The customer says they never authorised it. The one that carries fraud. */
    R10("Customer advises the entry was not authorised", Window.SIXTY_CALENDAR_DAYS, false),

    /** The customer says the entry was improper -- wrong amount, wrong date. */
    R11("Customer advises the entry was not in accordance with the authorisation",
            Window.SIXTY_CALENDAR_DAYS, false),

    /** A stop payment on a recurring entry. */
    R05("Unauthorised debit to a consumer account using a corporate SEC code",
            Window.SIXTY_CALENDAR_DAYS, false),

    /** The corporate customer advises it was not authorised. */
    R29("Corporate customer advises the entry was not authorised",
            Window.TWO_BANKING_DAYS, false),

    /** A represented cheque entry the customer disputes. */
    R51("Item is ineligible, notice not provided, or amount not accurate",
            Window.SIXTY_CALENDAR_DAYS, false);

    /** How long the receiving institution has. */
    public enum Window {
        /** By the opening of the second banking day after settlement. */
        TWO_BANKING_DAYS(2),
        /** Sixty calendar days, on the consumer's written statement. */
        SIXTY_CALENDAR_DAYS(60);

        private final int days;

        Window(int days) {
            this.days = days;
        }

        public int days() {
            return days;
        }

        public boolean isBankingDays() {
            return this == TWO_BANKING_DAYS;
        }
    }

    private static final Map<String, ReturnCode> BY_CODE = new LinkedHashMap<>();

    static {
        for (ReturnCode code : values()) {
            BY_CODE.put(code.name(), code);
        }
    }

    private final String description;
    private final Window window;
    private final boolean worthRetrying;

    ReturnCode(String description, Window window, boolean worthRetrying) {
        this.description = description;
        this.window = window;
        this.worthRetrying = worthRetrying;
    }

    public String code() {
        return name();
    }

    public String description() {
        return description;
    }

    public Window window() {
        return window;
    }

    /**
     * Whether the entry may be presented again.
     *
     * <p>NACHA permits two retries for insufficient or uncollected funds and no more. Everything
     * else needs a fresh authorisation, and re-presenting an R10 is how an originator ends up in
     * front of the scheme's own enforcement.
     */
    public boolean isWorthRetrying() {
        return worthRetrying;
    }

    /** The maximum number of times an entry may be re-presented. */
    public int maximumRepresentments() {
        return worthRetrying ? 2 : 0;
    }

    /** Whether the return is the customer disputing rather than the account failing. */
    public boolean isCustomerDispute() {
        return window == Window.SIXTY_CALENDAR_DAYS;
    }

    public static Optional<ReturnCode> find(String code) {
        return Optional.ofNullable(BY_CODE.get(code == null ? "" : code.trim().toUpperCase()));
    }

    /**
     * Looks up a code, treating an unfamiliar one as a return rather than an acceptance.
     *
     * <p>NACHA adds codes. An unknown one in this position is far more likely to be a return the
     * table has not caught up with than a success, and defaulting to success reports money as
     * collected that came back.
     */
    public static boolean isReturn(String code) {
        return code != null && !code.isBlank();
    }
}
