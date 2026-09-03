package com.numeraire.accounts;

import com.numeraire.common.identifier.Ulid;
import com.numeraire.common.money.CurrencyUnit;
import com.numeraire.common.money.Money;
import com.numeraire.ledger.AccountCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A customer's account: what the customer sees, sitting on top of a ledger account.
 *
 * <p>The two are deliberately separate. The ledger account is a bookkeeping position with a balance
 * derived from postings; this is the product -- it has a number people can be paid into, a status,
 * an overdraft limit, holds, and rules about who may move money and when. Collapsing them means
 * either the ledger grows product concerns or the product invents its own balance, and the second
 * is how a bank ends up with two numbers for the same money.
 *
 * <p>No balance is stored here. Every balance question goes to the ledger and comes back derived,
 * with the holds and the limit applied on top. A cached balance on this object would be a third
 * source of truth, and the one customers would be shown.
 */
public final class BankAccount {

    private final Ulid id;
    private final BranchAccountNumber number;
    private final String customerId;
    private final AccountKind kind;
    private final CurrencyUnit currency;
    private final AccountCode ledgerAccount;
    private final LocalDate openedOn;

    private AccountStatus status;
    private Money overdraftLimit;
    private LocalDate closedOn;
    private final List<Hold> holds = new ArrayList<>();

    public BankAccount(
            Ulid id,
            BranchAccountNumber number,
            String customerId,
            AccountKind kind,
            CurrencyUnit currency,
            AccountCode ledgerAccount,
            LocalDate openedOn) {
        this.id = Objects.requireNonNull(id, "id");
        this.number = Objects.requireNonNull(number, "number");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.ledgerAccount = Objects.requireNonNull(ledgerAccount, "ledgerAccount");
        this.openedOn = Objects.requireNonNull(openedOn, "openedOn");
        this.status = AccountStatus.ACTIVE;
        this.overdraftLimit = Money.zero(currency);
    }

    // ------------------------------------------------------------------ identity

    public Ulid id() {
        return id;
    }

    public BranchAccountNumber number() {
        return number;
    }

    public String customerId() {
        return customerId;
    }

    public AccountKind kind() {
        return kind;
    }

    public CurrencyUnit currency() {
        return currency;
    }

    /** The ledger account this product posts to. */
    public AccountCode ledgerAccount() {
        return ledgerAccount;
    }

    public LocalDate openedOn() {
        return openedOn;
    }

    public Optional<LocalDate> closedOn() {
        return Optional.ofNullable(closedOn);
    }

    // ------------------------------------------------------------------ status

    public AccountStatus status() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        Objects.requireNonNull(status, "status");
        if (this.status == AccountStatus.CLOSED) {
            throw new AccountException("the account " + number.formatted()
                    + " is closed and its status cannot change");
        }
        this.status = status;
    }

    /**
     * Closes the account. The balance must already be zero and nothing may be on hold.
     *
     * <p>The instant is a parameter rather than {@code Instant.now()}. Reading the clock inside a
     * domain object hides a dependency that decides the outcome -- whether a hold has expired is
     * the difference between closing the account and refusing to -- and makes the behaviour
     * untestable and unreproducible.
     */
    public void close(LocalDate on, Money currentBalance, Instant now) {
        if (!currentBalance.isZero()) {
            throw new AccountException("the account " + number.formatted()
                    + " still holds " + currentBalance + " and cannot be closed");
        }
        if (!activeHolds(now).isEmpty()) {
            throw new AccountException("the account " + number.formatted()
                    + " has funds on hold and cannot be closed");
        }
        this.status = AccountStatus.CLOSED;
        this.closedOn = on;
    }

    // ------------------------------------------------------------------ overdraft

    /** The cheque especial: how far below zero the account may go. Stored as a positive amount. */
    public Money overdraftLimit() {
        return overdraftLimit;
    }

    public void setOverdraftLimit(Money limit) {
        Objects.requireNonNull(limit, "limit");
        if (limit.isNegative()) {
            throw new IllegalArgumentException("an overdraft limit is stated positively: " + limit);
        }
        if (!limit.hasSameCurrencyAs(Money.zero(currency))) {
            throw new IllegalArgumentException("the limit is in " + limit.currency().code()
                    + " and the account is in " + currency.code());
        }
        if (limit.isPositive() && !kind.mayOverdraw()) {
            throw new AccountException("a " + kind.portugueseName()
                    + " cannot have an overdraft: the balance is not a deposit the bank may lend against");
        }
        this.overdraftLimit = limit;
    }

    // ------------------------------------------------------------------ holds

    public void place(Hold hold) {
        Objects.requireNonNull(hold, "hold");
        if (!hold.amount().hasSameCurrencyAs(Money.zero(currency))) {
            throw new IllegalArgumentException("a hold in " + hold.amount().currency().code()
                    + " on an account in " + currency.code());
        }
        holds.add(hold);
    }

    /**
     * Releases a hold in full.
     *
     * <p>In full, never partially. A card authorisation settled for less than it reserved releases
     * everything and the settlement posts on its own; reducing the hold instead leaves a residue
     * that nothing clears, and the available balance is quietly short forever.
     */
    public Optional<Hold> release(Ulid holdId) {
        for (int i = 0; i < holds.size(); i++) {
            if (holds.get(i).id().equals(holdId)) {
                return Optional.of(holds.remove(i));
            }
        }
        return Optional.empty();
    }

    /** Releases the hold placed under an external reference -- an authorisation code. */
    public Optional<Hold> releaseByReference(String reference) {
        for (int i = 0; i < holds.size(); i++) {
            if (reference.equals(holds.get(i).reference())) {
                return Optional.of(holds.remove(i));
            }
        }
        return Optional.empty();
    }

    /** Drops every hold that has expired, and returns them. */
    public List<Hold> expireHolds(Instant now) {
        List<Hold> expired = new ArrayList<>();
        holds.removeIf(hold -> {
            if (hold.isExpired(now)) {
                expired.add(hold);
                return true;
            }
            return false;
        });
        return expired;
    }

    public List<Hold> holds() {
        return Collections.unmodifiableList(holds);
    }

    public List<Hold> activeHolds(Instant now) {
        List<Hold> active = new ArrayList<>();
        for (Hold hold : holds) {
            if (hold.isActiveAt(now)) {
                active.add(hold);
            }
        }
        return active;
    }

    /** The total on hold right now. */
    public Money heldAmount(Instant now) {
        Money total = Money.zero(currency);
        for (Hold hold : activeHolds(now)) {
            total = total.plus(hold.amount());
        }
        return total;
    }

    // ------------------------------------------------------------------ availability

    /**
     * What the customer can actually spend: the balance, less what is held, plus the overdraft.
     *
     * <p>This is the number a card authorisation is checked against and the number a customer means
     * by "my balance". It can legitimately be negative -- an account overdrawn beyond its limit by
     * a fee, or one whose holds exceed its balance because a judicial order arrived after the money
     * had been spent.
     */
    public Money availableBalance(Money ledgerBalance, Instant now) {
        return ledgerBalance.minus(heldAmount(now)).plus(overdraftLimit);
    }

    /** Whether a debit of that amount would be within the available balance. */
    public boolean canDebit(Money amount, Money ledgerBalance, Instant now) {
        if (!status.debitsAllowed()) {
            return false;
        }
        return availableBalance(ledgerBalance, now).isGreaterThanOrEqual(amount);
    }

    /**
     * Checks a debit and says why it was refused, rather than returning a bare false.
     *
     * <p>The reason travels: a card authorisation declined for insufficient funds carries a
     * different ISO 8583 response code from one declined because the account is frozen, and the
     * cardholder is told different things. Collapsing them to a boolean means the network gets the
     * generic decline and the customer gets no useful information.
     */
    public DebitDecision authoriseDebit(Money amount, Money ledgerBalance, Instant now) {
        if (!amount.isPositive()) {
            return DebitDecision.refused(DeclineReason.INVALID_AMOUNT, Money.zero(currency));
        }
        if (!amount.hasSameCurrencyAs(Money.zero(currency))) {
            return DebitDecision.refused(DeclineReason.CURRENCY_MISMATCH, Money.zero(currency));
        }
        if (status == AccountStatus.CLOSED) {
            return DebitDecision.refused(DeclineReason.ACCOUNT_CLOSED, Money.zero(currency));
        }
        if (!status.debitsAllowed()) {
            return DebitDecision.refused(DeclineReason.ACCOUNT_BLOCKED, Money.zero(currency));
        }

        Money available = availableBalance(ledgerBalance, now);
        if (available.isLessThan(amount)) {
            // Distinguishing the two makes the decline message honest: money that exists but is
            // spoken for is not the same as money that is not there.
            boolean heldRatherThanAbsent =
                    ledgerBalance.plus(overdraftLimit).isGreaterThanOrEqual(amount);
            return DebitDecision.refused(
                    heldRatherThanAbsent ? DeclineReason.FUNDS_ON_HOLD : DeclineReason.INSUFFICIENT_FUNDS,
                    available);
        }
        return DebitDecision.approved(available.minus(amount));
    }

    public boolean canCredit() {
        return status.creditsAllowed();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof BankAccount account && account.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return number.formatted() + " " + kind + " " + currency.code() + " [" + status + "]";
    }
}
