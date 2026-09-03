package com.numeraire.accounts;

import com.numeraire.common.identifier.Ulid;
import com.numeraire.common.money.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * An amount reserved on an account: present in the balance, not available to spend.
 *
 * <p>The distinction between balance and available balance is one of the few pieces of banking that
 * customers reliably notice, because it is where "I have the money and the card was declined" comes
 * from. A hold is money the bank has already promised to someone else -- a card authorisation the
 * merchant has not yet claimed, a scheduled payment, a court order -- and the ledger balance cannot
 * express it, because nothing has moved yet.
 *
 * <p>Holds are never negative and never partially released by subtraction. A card authorisation
 * settled for less than it reserved -- a fuel pump reserving a hundred and charging forty -- is
 * released in full and the settlement posts separately. Adjusting the hold downward instead leaves
 * a residue that nothing ever clears, and the customer's available balance is permanently short by
 * a few reais nobody can account for.
 */
public record Hold(
        Ulid id,
        Money amount,
        HoldReason reason,
        String reference,
        Instant placedAt,
        Instant expiresAt,
        String note) {

    public Hold {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(placedAt, "placedAt");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("a hold is a positive amount: " + amount);
        }
        if (expiresAt != null && !reason.expires()) {
            throw new IllegalArgumentException(
                    reason + " holds do not expire; a court order the bank stops obeying after"
                            + " seven days is not a court order being obeyed");
        }
        if (expiresAt != null && expiresAt.isBefore(placedAt)) {
            throw new IllegalArgumentException("a hold cannot expire before it was placed");
        }
    }

    /** A hold that releases itself after the given period. */
    public static Hold expiring(
            Money amount, HoldReason reason, String reference, Instant placedAt,
            java.time.Duration life) {
        if (!reason.expires()) {
            throw new IllegalArgumentException(reason + " holds do not expire");
        }
        return new Hold(Ulid.next(), amount, reason, reference, placedAt, placedAt.plus(life), null);
    }

    /** A hold that stays until it is explicitly released. */
    public static Hold indefinite(
            Money amount, HoldReason reason, String reference, Instant placedAt, String note) {
        return new Hold(Ulid.next(), amount, reason, reference, placedAt, null, note);
    }

    /**
     * A card authorisation hold, with the scheme's standard life.
     *
     * <p>Seven days is the usual window for a card-present authorisation to be presented for
     * settlement. Holding indefinitely is the failure mode customers complain about; releasing too
     * early means the settlement arrives against an account that has since been emptied, and the
     * issuer takes the loss.
     */
    public static Hold cardAuthorisation(Money amount, String authorisationCode, Instant at) {
        return expiring(amount, HoldReason.CARD_AUTHORISATION, authorisationCode, at,
                java.time.Duration.ofDays(7));
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    public boolean isActiveAt(Instant now) {
        return !isExpired(now);
    }

    /** Whether this hold can be lifted through a customer channel rather than by the bank. */
    public boolean isCustomerReleasable() {
        return reason.customerReleasable();
    }

    @Override
    public String toString() {
        return amount + " held for " + reason
                + (reference == null ? "" : " (" + reference + ")")
                + (expiresAt == null ? ", indefinitely" : ", until " + expiresAt);
    }
}
