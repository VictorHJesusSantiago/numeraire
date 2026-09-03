package com.numeraire.ledger;

/**
 * Thrown when an entry is posted under a reference that already exists.
 *
 * <p>It carries the identifier of the entry that is already there, because the caller nearly always
 * wants it: a redelivered payment message is not an error to report but the same payment arriving
 * twice, and the right response is to return what was posted the first time. That is what
 * {@code Ledger.postOnce} does; this exception is for the callers that genuinely expected the
 * reference to be new.
 */
public class DuplicateEntryException extends LedgerException {

    private static final long serialVersionUID = 1L;

    private final String reference;
    private final EntryId existing;

    public DuplicateEntryException(String reference, EntryId existing) {
        super("the reference " + reference + " is already posted as " + existing);
        this.reference = reference;
        this.existing = existing;
    }

    public String reference() {
        return reference;
    }

    /** The entry that already holds the reference. */
    public EntryId existing() {
        return existing;
    }
}
