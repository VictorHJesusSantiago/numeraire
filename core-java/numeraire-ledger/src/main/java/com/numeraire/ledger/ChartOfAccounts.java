package com.numeraire.ledger;

import com.numeraire.common.money.CurrencyUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The set of accounts a ledger may post to, and the hierarchy they roll up through.
 *
 * <p>Registration is checked rather than implicit. A ledger that creates an account on first use
 * cannot tell a new product from a typo, and the typo becomes a real account holding real money
 * that appears in no report because nobody knows it exists. Every account here was declared.
 *
 * <p>A child's type and currency must match its parent's. The rule sounds bureaucratic and it is
 * what makes roll-up meaningful: the total of a heading is the sum of its children, which is a
 * number only if the children are all the same currency and all on the same side of the balance
 * sheet.
 */
public final class ChartOfAccounts {

    private final Map<AccountCode, LedgerAccount> accounts = new LinkedHashMap<>();

    /** Declares an account. */
    public ChartOfAccounts add(LedgerAccount account) {
        Objects.requireNonNull(account, "account");
        if (accounts.containsKey(account.code())) {
            throw new LedgerException("the account " + account.code() + " is already declared");
        }
        account.code().parent().ifPresent(parentCode -> {
            LedgerAccount parent = accounts.get(parentCode);
            if (parent == null) {
                throw new LedgerException("the account " + account.code()
                        + " has no parent: declare " + parentCode + " first");
            }
            if (parent.type() != account.type()) {
                throw new LedgerException("the account " + account.code() + " is a "
                        + account.type() + " under a " + parent.type() + " heading; a roll-up "
                        + "mixing the two is not a number that means anything");
            }
            if (!parent.currency().equals(account.currency())) {
                throw new LedgerException("the account " + account.code() + " is in "
                        + account.currency().code() + " under a " + parent.currency().code()
                        + " heading");
            }
        });
        accounts.put(account.code(), account);
        return this;
    }

    /** Declares a heading and returns it, for building a tree in one expression. */
    public ChartOfAccounts heading(String code, String name, AccountType type, CurrencyUnit currency) {
        return add(LedgerAccount.heading(AccountCode.of(code), name, type, currency));
    }

    /** Declares a postable account. */
    public ChartOfAccounts account(String code, String name, AccountType type, CurrencyUnit currency) {
        return add(LedgerAccount.postable(AccountCode.of(code), name, type, currency));
    }

    public Optional<LedgerAccount> find(AccountCode code) {
        return Optional.ofNullable(accounts.get(code));
    }

    /** @throws LedgerException if the account was never declared. */
    public LedgerAccount require(AccountCode code) {
        LedgerAccount account = accounts.get(code);
        if (account == null) {
            throw new LedgerException("no such account: " + code);
        }
        return account;
    }

    public boolean contains(AccountCode code) {
        return accounts.containsKey(code);
    }

    public int size() {
        return accounts.size();
    }

    /** Every account, in declaration order. */
    public List<LedgerAccount> all() {
        return List.copyOf(accounts.values());
    }

    /** Every account of one type. */
    public List<LedgerAccount> ofType(AccountType type) {
        List<LedgerAccount> matching = new ArrayList<>();
        for (LedgerAccount account : accounts.values()) {
            if (account.type() == type) {
                matching.add(account);
            }
        }
        return matching;
    }

    /** Every account that rolls up into the given one, itself included. */
    public List<LedgerAccount> under(AccountCode ancestor) {
        List<LedgerAccount> matching = new ArrayList<>();
        for (LedgerAccount account : accounts.values()) {
            if (account.code().isUnderOrEqualTo(ancestor)) {
                matching.add(account);
            }
        }
        return matching;
    }

    /** The accounts that postings may actually be made to: open, and not headings. */
    public List<LedgerAccount> postable() {
        List<LedgerAccount> matching = new ArrayList<>();
        for (LedgerAccount account : accounts.values()) {
            if (account.acceptsPostings()) {
                matching.add(account);
            }
        }
        return matching;
    }

    /** Closes an account. Its history stays; no further postings are accepted. */
    public void close(AccountCode code) {
        accounts.put(code, require(code).closed());
    }

    public void reopen(AccountCode code) {
        accounts.put(code, require(code).reopened());
    }

    @Override
    public String toString() {
        return "ChartOfAccounts[" + accounts.size() + " accounts]";
    }
}
