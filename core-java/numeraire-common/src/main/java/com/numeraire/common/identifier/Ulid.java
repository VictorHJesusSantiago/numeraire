package com.numeraire.common.identifier;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A ULID: 48 bits of millisecond timestamp followed by 80 bits of randomness, in Crockford base32.
 *
 * <p>Chosen over a random UUID because identifiers in a ledger are sorted, ranged over and used as
 * keys, and a version 4 UUID is deliberately unordered. Sorting by a random key means a statement
 * query returns entries in an arbitrary order that has to be re-sorted by timestamp, and a
 * time-ranged query cannot use the key at all. A ULID sorts lexicographically in the same order it
 * was generated, so "every entry in March" is a range over the identifier itself.
 *
 * <p>Crockford's alphabet excludes I, L, O and U -- the first three because they are indistinguishable
 * from 1 and 0 when read aloud or off a screen, and U to avoid accidental obscenities. That matters
 * because these identifiers get read down a phone line to a support agent.
 *
 * <p>Generation is monotonic within a millisecond: two identifiers made in the same millisecond
 * still sort in creation order, because the random part is incremented rather than redrawn. Without
 * that, a burst of entries at the same instant sorts arbitrarily among themselves, and a statement
 * shows the credit before the debit that funded it.
 */
public final class Ulid implements Comparable<Ulid> {

    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final int[] DECODE = new int[128];

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicReference<Ulid> LAST = new AtomicReference<>();

    static {
        java.util.Arrays.fill(DECODE, -1);
        for (int i = 0; i < ALPHABET.length; i++) {
            DECODE[ALPHABET[i]] = i;
            DECODE[Character.toLowerCase(ALPHABET[i])] = i;
        }
        // Crockford's rule for reading: these characters are accepted on input and never produced.
        DECODE['I'] = DECODE['i'] = DECODE['L'] = DECODE['l'] = 1;
        DECODE['O'] = DECODE['o'] = 0;
    }

    private final long timestamp;
    private final long randomHigh;
    private final long randomLow;

    private Ulid(long timestamp, long randomHigh, long randomLow) {
        this.timestamp = timestamp;
        this.randomHigh = randomHigh;
        this.randomLow = randomLow;
    }

    // ------------------------------------------------------------------ generation

    /** A new identifier, monotonic with respect to every other one this process has made. */
    public static Ulid next() {
        return next(System.currentTimeMillis());
    }

    static Ulid next(long millis) {
        while (true) {
            Ulid previous = LAST.get();
            Ulid candidate;

            if (previous != null && previous.timestamp == millis) {
                // Same millisecond: increment rather than redraw, so creation order survives.
                long low = previous.randomLow + 1;
                long high = previous.randomHigh;
                if (low > 0xFFFF_FFFF_FFFFL) {
                    low = 0L;
                    high = previous.randomHigh + 1;
                }
                candidate = new Ulid(millis, high & 0xFFFF_FFFFL, low);
            } else if (previous != null && previous.timestamp > millis) {
                // The clock moved backwards -- an NTP correction, or a leap second smeared badly.
                // Carrying on from the previous value keeps the sequence monotonic rather than
                // handing out an identifier that sorts before one already written to the ledger.
                return next(previous.timestamp);
            } else {
                candidate = new Ulid(
                        millis,
                        RANDOM.nextLong() & 0xFFFF_FFFFL,
                        RANDOM.nextLong() & 0xFFFF_FFFF_FFFFL);
            }

            if (LAST.compareAndSet(previous, candidate)) {
                return candidate;
            }
        }
    }

    /** An identifier with a stated timestamp and randomness. For tests and for replaying history. */
    public static Ulid of(long timestampMillis, long randomHigh, long randomLow) {
        if (timestampMillis < 0 || timestampMillis > 0xFFFF_FFFF_FFFFL) {
            throw new IllegalArgumentException("a ULID timestamp is 48 bits: " + timestampMillis);
        }
        return new Ulid(timestampMillis, randomHigh & 0xFFFF_FFFFL, randomLow & 0xFFFF_FFFF_FFFFL);
    }

    // ------------------------------------------------------------------ text

    /** Parses the twenty-six character form. */
    public static Ulid parse(String text) {
        Objects.requireNonNull(text, "text");
        if (text.length() != 26) {
            throw new IllegalArgumentException("a ULID is twenty-six characters: " + text);
        }
        long timestamp = 0L;
        for (int i = 0; i < 10; i++) {
            timestamp = (timestamp << 5) | digit(text, i);
        }
        long high = 0L;
        for (int i = 10; i < 18; i++) {
            high = (high << 5) | digit(text, i);
        }
        long low = 0L;
        for (int i = 18; i < 26; i++) {
            low = (low << 5) | digit(text, i);
        }
        return new Ulid(timestamp, high & 0xFFFF_FFFFL, low & 0xFFFF_FFFF_FFFFL);
    }

    public static boolean isValid(String text) {
        if (text == null || text.length() != 26) {
            return false;
        }
        for (int i = 0; i < 26; i++) {
            char character = text.charAt(i);
            if (character > 127 || DECODE[character] < 0) {
                return false;
            }
        }
        // The first character encodes the top three bits of a 48-bit timestamp, so anything above
        // 7 describes a time past the year 10889 and is a corrupted string rather than a date.
        return DECODE[text.charAt(0)] <= 7;
    }

    private static int digit(String text, int index) {
        char character = text.charAt(index);
        int value = character > 127 ? -1 : DECODE[character];
        if (value < 0) {
            throw new IllegalArgumentException(
                    "'" + character + "' is not a Crockford base32 digit: " + text);
        }
        return value;
    }

    /** The canonical twenty-six character form. */
    public String value() {
        char[] text = new char[26];
        long remaining = timestamp;
        for (int i = 9; i >= 0; i--) {
            text[i] = ALPHABET[(int) (remaining & 0x1F)];
            remaining >>>= 5;
        }
        remaining = randomHigh;
        for (int i = 17; i >= 10; i--) {
            text[i] = ALPHABET[(int) (remaining & 0x1F)];
            remaining >>>= 5;
        }
        remaining = randomLow;
        for (int i = 25; i >= 18; i--) {
            text[i] = ALPHABET[(int) (remaining & 0x1F)];
            remaining >>>= 5;
        }
        return new String(text);
    }

    // ------------------------------------------------------------------ inspection

    public long timestampMillis() {
        return timestamp;
    }

    /** When it was generated. Recoverable from the identifier itself, unlike a random UUID. */
    public Instant instant() {
        return Instant.ofEpochMilli(timestamp);
    }

    @Override
    public int compareTo(Ulid other) {
        int byTime = Long.compare(timestamp, other.timestamp);
        if (byTime != 0) {
            return byTime;
        }
        int byHigh = Long.compareUnsigned(randomHigh, other.randomHigh);
        return byHigh != 0 ? byHigh : Long.compareUnsigned(randomLow, other.randomLow);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Ulid ulid
                && ulid.timestamp == timestamp
                && ulid.randomHigh == randomHigh
                && ulid.randomLow == randomLow;
    }

    @Override
    public int hashCode() {
        return Objects.hash(timestamp, randomHigh, randomLow);
    }

    @Override
    public String toString() {
        return value();
    }
}
