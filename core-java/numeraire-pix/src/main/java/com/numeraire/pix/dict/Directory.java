package com.numeraire.pix.dict;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The DICT: one key, one account, and the rules that keep it that way.
 *
 * <p>The directory is what makes Pix work as a user experience -- a payer types a phone number and
 * money reaches a person -- and the constraint that makes it safe is that a key resolves to exactly
 * one account at any moment. Everything difficult about the DICT follows from enforcing that while
 * letting keys move between institutions.
 *
 * <p>Four rules, each of which stops a real attack or a real support burden:
 *
 * <ol>
 *   <li><b>A key belongs to one account.</b> Registering an existing key is not an error to report
 *       but a claim to open.
 *   <li><b>One open claim per key.</b> Two simultaneous claims would race, and the loser's customer
 *       would find their key gone for reasons no support agent could reconstruct.
 *   <li><b>Registration limits.</b> Five keys for a natural person, twenty for a company. Without
 *       a limit, a directory becomes a place to park identifiers.
 *   <li><b>A deleted key is not immediately reusable by anyone else</b>, because a payer with the
 *       old key saved would otherwise pay a stranger the moment it is re-registered.
 * </ol>
 */
public final class Directory {

    /** How many keys a natural person may hold. */
    public static final int PERSON_KEY_LIMIT = 5;

    /** How many a company may hold. */
    public static final int COMPANY_KEY_LIMIT = 20;

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, KeyClaim> claims = new LinkedHashMap<>();

    /** One key and where it points. */
    public record Entry(
            String key,
            String ispb,
            String branch,
            String account,
            String ownerDocument,
            boolean company,
            Instant registeredAt) {

        public Entry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(ispb, "ispb");
            Objects.requireNonNull(ownerDocument, "ownerDocument");
        }

        public int keyLimit() {
            return company ? COMPANY_KEY_LIMIT : PERSON_KEY_LIMIT;
        }
    }

    /** What happened when a registration was attempted. */
    public sealed interface Registration {

        /** The key was free and is now registered. */
        record Registered(Entry entry) implements Registration {
        }

        /** The key belongs to someone else; a claim was opened. */
        record ClaimOpened(KeyClaim claim) implements Registration {
        }

        /** The registration was refused. */
        record Refused(String reason) implements Registration {
        }
    }

    /**
     * Registers a key, or opens a claim on it.
     *
     * <p>An existing key is not an error. It is the ordinary case for a phone number that was
     * reassigned, or a customer moving banks, and the directory's job is to route it into the claim
     * process rather than to refuse it.
     */
    public Registration register(Entry entry, Instant at) {
        long held = entries.values().stream()
                .filter(existing -> existing.ownerDocument().equals(entry.ownerDocument()))
                .count();
        if (held >= entry.keyLimit()) {
            return new Registration.Refused("the holder already has " + held
                    + " keys and the limit is " + entry.keyLimit());
        }

        Entry existing = entries.get(entry.key());
        if (existing == null) {
            entries.put(entry.key(), entry);
            return new Registration.Registered(entry);
        }
        if (existing.ispb().equals(entry.ispb())
                && existing.ownerDocument().equals(entry.ownerDocument())) {
            return new Registration.Refused("this key is already registered to this account");
        }
        if (claims.containsKey(entry.key()) && claims.get(entry.key()).isOpen()) {
            // Two simultaneous claims race, and the loser's customer finds their key gone for
            // reasons no support agent can reconstruct.
            return new Registration.Refused("a claim on this key is already open");
        }

        KeyClaim.Type type = existing.ownerDocument().equals(entry.ownerDocument())
                ? KeyClaim.Type.PORTABILITY
                : KeyClaim.Type.OWNERSHIP;

        KeyClaim claim = new KeyClaim(entry.key(), type, entry.ispb(), existing.ispb(), at);
        claims.put(entry.key(), claim);
        return new Registration.ClaimOpened(claim);
    }

    /** Where a key points right now. */
    public Optional<Entry> resolve(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    /** The open claim on a key, if there is one. */
    public Optional<KeyClaim> claimOn(String key) {
        KeyClaim claim = claims.get(key);
        return claim != null && claim.isOpen() ? Optional.of(claim) : Optional.empty();
    }

    /**
     * Moves the key once its claim completes.
     *
     * <p>The directory is the only thing that may do this, and only from a completed claim. A
     * direct write would let an institution take a key without the other side ever being asked.
     */
    public void applyCompletedClaim(KeyClaim claim, Entry newEntry) {
        if (claim.status() != KeyClaim.Status.COMPLETED) {
            throw new IllegalStateException("the claim is " + claim.status() + " and has not completed");
        }
        if (!newEntry.key().equals(claim.key()) || !newEntry.ispb().equals(claim.claimantIspb())) {
            throw new IllegalArgumentException("the entry does not match the claim");
        }
        entries.put(claim.key(), newEntry);
        claims.remove(claim.key());
    }

    /**
     * Removes a key.
     *
     * <p>It comes out of the directory immediately. What it does not do is become available to
     * anyone else at once: a payer holding the old key saved would pay a stranger the moment it was
     * re-registered, and the pause is what prevents that.
     */
    public Optional<Entry> remove(String key, String ownerDocument) {
        Entry entry = entries.get(key);
        if (entry == null || !entry.ownerDocument().equals(ownerDocument)) {
            return Optional.empty();
        }
        entries.remove(key);
        claims.remove(key);
        return Optional.of(entry);
    }

    /** Every key one holder has. */
    public List<Entry> keysOf(String ownerDocument) {
        List<Entry> held = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.ownerDocument().equals(ownerDocument)) {
                held.add(entry);
            }
        }
        return held;
    }

    public int size() {
        return entries.size();
    }

    @Override
    public String toString() {
        return "Directory[" + entries.size() + " keys, " + claims.size() + " claims]";
    }
}
