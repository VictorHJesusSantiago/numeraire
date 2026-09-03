package com.numeraire.pix;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * The end-to-end identifier that follows a Pix payment from origin to settlement.
 *
 * <p>Thirty-two characters: an {@code E}, the originating institution's eight-digit ISPB, the
 * minute the payment was created as {@code yyyyMMddHHmm}, and eleven free characters the
 * institution chooses. Structured rather than random because every party in the chain has to be
 * able to talk about the same payment -- the payer's bank, the SPI, the receiver's bank, and later
 * a support agent reading it off a screen.
 *
 * <p>It is also the idempotency key. The SPI will not settle the same identifier twice, which is
 * what makes a retried message safe, and it is why the free portion must be generated with enough
 * randomness that two payments created in the same minute at the same institution cannot collide.
 * Using a counter that resets, or the time in milliseconds, produces collisions under exactly the
 * conditions that matter: a burst of payments at the top of a minute.
 *
 * <p>Only the minute is encoded, so the identifier does not distinguish two payments a second
 * apart. That is the specification, and it means the timestamp inside is a coarse creation marker
 * rather than the settlement time -- reading it as the latter is a common and wrong shortcut.
 */
public record EndToEndId(String value) {

    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    public EndToEndId {
        Objects.requireNonNull(value, "value");
        if (!isValid(value)) {
            throw new IllegalArgumentException("not a valid Pix end-to-end identifier: " + value);
        }
    }

    /** A new identifier for a payment created now at the given institution. */
    public static EndToEndId create(String ispb, LocalDateTime createdAt) {
        Objects.requireNonNull(ispb, "ispb");
        Objects.requireNonNull(createdAt, "createdAt");
        if (ispb.length() != 8) {
            throw new IllegalArgumentException("an ISPB is eight digits: " + ispb);
        }
        StringBuilder suffix = new StringBuilder(11);
        for (int i = 0; i < 11; i++) {
            suffix.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return new EndToEndId("E" + ispb + createdAt.format(MINUTE) + suffix);
    }

    public static EndToEndId create(String ispb) {
        return create(ispb, LocalDateTime.now(ZoneId.of("America/Sao_Paulo")));
    }

    /** An identifier with a stated suffix, for tests and for replaying a received message. */
    public static EndToEndId of(String ispb, LocalDateTime createdAt, String suffix) {
        if (suffix.length() != 11) {
            throw new IllegalArgumentException(
                    "the free portion is eleven characters: " + suffix);
        }
        return new EndToEndId("E" + ispb + createdAt.format(MINUTE) + suffix);
    }

    public static boolean isValid(String value) {
        if (value == null || value.length() != 32 || value.charAt(0) != 'E') {
            return false;
        }
        for (int i = 1; i <= 20; i++) {
            char character = value.charAt(i);
            if (character < '0' || character > '9') {
                return false;
            }
        }
        for (int i = 21; i < 32; i++) {
            char character = value.charAt(i);
            boolean alphanumeric = (character >= '0' && character <= '9')
                    || (character >= 'a' && character <= 'z')
                    || (character >= 'A' && character <= 'Z');
            if (!alphanumeric) {
                return false;
            }
        }
        // The minute has to be a real one. A payload claiming month 19 is corrupt, and the
        // structure is worth nothing if it is not checked.
        try {
            LocalDateTime.parse(value.substring(9, 21), MINUTE);
        } catch (RuntimeException notADate) {
            return false;
        }
        return true;
    }

    /** The institution that created the payment. */
    public String originatingIspb() {
        return value.substring(1, 9);
    }

    /**
     * The minute the payment was created, to the minute and no finer.
     *
     * <p>Not the settlement time. Pix settles in seconds but the identifier records only the minute
     * of creation, so using this as the moment money moved is wrong by up to a minute and by more
     * when a payment was queued.
     */
    public LocalDateTime createdMinute() {
        return LocalDateTime.parse(value.substring(9, 21), MINUTE);
    }

    /** The eleven characters the originating institution chose. */
    public String suffix() {
        return value.substring(21);
    }

    @Override
    public String toString() {
        return value;
    }
}
