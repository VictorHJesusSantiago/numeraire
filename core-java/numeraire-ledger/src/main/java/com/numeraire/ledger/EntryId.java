package com.numeraire.ledger;

import com.numeraire.common.identifier.Ulid;
import java.time.Instant;
import java.util.Objects;

/**
 * The identifier of a journal entry, prefixed so it is recognisable on sight.
 *
 * <p>The prefix costs four characters and repays them every time an identifier turns up in a log, a
 * support ticket or a bug report: {@code je_01J...} is unmistakably a journal entry, where a bare
 * ULID could be an entry, a payment or a customer. Stripe's convention, and it is worth copying.
 */
public record EntryId(Ulid ulid) implements Comparable<EntryId> {

    private static final String PREFIX = "je_";

    public EntryId {
        Objects.requireNonNull(ulid, "ulid");
    }

    public static EntryId next() {
        return new EntryId(Ulid.next());
    }

    public static EntryId parse(String text) {
        Objects.requireNonNull(text, "text");
        if (!text.startsWith(PREFIX)) {
            throw new IllegalArgumentException("not a journal entry id: " + text);
        }
        return new EntryId(Ulid.parse(text.substring(PREFIX.length())));
    }

    public String value() {
        return PREFIX + ulid.value();
    }

    /** When the entry was created, recovered from the identifier itself. */
    public Instant createdAt() {
        return ulid.instant();
    }

    @Override
    public int compareTo(EntryId other) {
        return ulid.compareTo(other.ulid);
    }

    @Override
    public String toString() {
        return value();
    }
}
