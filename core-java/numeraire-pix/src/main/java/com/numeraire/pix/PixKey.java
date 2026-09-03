package com.numeraire.pix;

import com.numeraire.common.document.Cnpj;
import com.numeraire.common.document.Cpf;
import java.util.Objects;
import java.util.UUID;

/**
 * A Pix key, normalised so that what the payer typed and what the directory holds compare equal.
 *
 * <p>Normalisation is the whole job of this class and it is where the real bugs are. The same key
 * arrives as {@code 529.982.247-25} and {@code 52998224725}, as {@code Fulano@Example.COM} and
 * {@code fulano@example.com}, as {@code (11) 99999-9999} and {@code +5511999999999}. Stored
 * literally, those are six keys for three accounts, and a lookup fails for a key the customer
 * definitely registered.
 *
 * <p>The type is inferred when it is not stated, because a payer pasting a key does not tell the
 * app which kind it is. Inference is ordered from the most specific pattern to the least, and an
 * ambiguous string is refused rather than guessed at.
 */
public record PixKey(PixKeyType type, String value) {

    public PixKey {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("a Pix key cannot be blank");
        }
        // The registry caps the key at 77 characters; anything longer is not a key that could have
        // been registered, whatever it looks like.
        if (value.length() > 77) {
            throw new IllegalArgumentException("a Pix key is at most 77 characters: " + value);
        }
    }

    // ------------------------------------------------------------------ construction

    public static PixKey cpf(String raw) {
        if (!Cpf.isValid(raw)) {
            throw new IllegalArgumentException("not a valid CPF for a Pix key: " + raw);
        }
        return new PixKey(PixKeyType.CPF, Cpf.of(raw).value());
    }

    public static PixKey cnpj(String raw) {
        if (!Cnpj.isValid(raw)) {
            throw new IllegalArgumentException("not a valid CNPJ for a Pix key: " + raw);
        }
        return new PixKey(PixKeyType.CNPJ, Cnpj.of(raw).value());
    }

    /**
     * An email key, lower-cased.
     *
     * <p>The local part of an address is case-sensitive by the letter of RFC 5321 and by universal
     * practice is not. Preserving case here means a customer who registers with a capital and types
     * without one cannot be paid, which is a worse outcome than the theoretical one this avoids.
     */
    public static PixKey email(String raw) {
        Objects.requireNonNull(raw, "raw");
        String normalised = raw.trim().toLowerCase();
        if (!isEmailShaped(normalised)) {
            throw new IllegalArgumentException("not a valid email for a Pix key: " + raw);
        }
        return new PixKey(PixKeyType.EMAIL, normalised);
    }

    /**
     * A phone key in E.164, with the Brazilian country code supplied when it is missing.
     *
     * <p>A local eleven-digit number is what customers type and is not a key: the directory holds
     * E.164, so the country code has to be added before any lookup can match.
     */
    public static PixKey phone(String raw) {
        Objects.requireNonNull(raw, "raw");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char character = raw.charAt(i);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }

        String number = digits.toString();
        if (raw.trim().startsWith("+")) {
            if (number.length() < 8 || number.length() > 15) {
                throw new IllegalArgumentException("not a valid E.164 number: " + raw);
            }
            return new PixKey(PixKeyType.PHONE, "+" + number);
        }
        if (number.length() == 10 || number.length() == 11) {
            return new PixKey(PixKeyType.PHONE, "+55" + number);
        }
        if (number.length() == 12 || number.length() == 13) {
            if (!number.startsWith("55")) {
                throw new IllegalArgumentException(
                        "a national number without a plus must be Brazilian: " + raw);
            }
            return new PixKey(PixKeyType.PHONE, "+" + number);
        }
        throw new IllegalArgumentException("not a valid phone number for a Pix key: " + raw);
    }

    /**
     * A random key: a UUID in its canonical lower-case form.
     *
     * <p>The version nibble is deliberately not enforced. Institutions are told to generate version
     * 4, and this class does -- but a key arriving from the directory or off a QR code is whatever
     * was registered, and refusing to read one because its version digit is not 4 rejects a payment
     * to an account that genuinely exists. The BACEN manual's own worked example carries a UUID
     * that is not version 4, which is how this was found.
     *
     * <p>Strict on what is generated, tolerant of what is received: the rule holds here as it does
     * for every other parser in this codebase.
     */
    public static PixKey random(String raw) {
        Objects.requireNonNull(raw, "raw");
        UUID uuid;
        try {
            uuid = UUID.fromString(raw.trim().toLowerCase());
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("not a valid random Pix key: " + raw);
        }
        return new PixKey(PixKeyType.RANDOM, uuid.toString());
    }

    /** Generates a new random key, as an institution does when a customer asks for one. */
    public static PixKey newRandom() {
        return new PixKey(PixKeyType.RANDOM, UUID.randomUUID().toString());
    }

    /**
     * Works out what kind of key this is and normalises it.
     *
     * <p>The order matters. A UUID is unmistakable and is checked first; an email is the only form
     * with an at sign; a string of eleven digits is a CPF and one of fourteen a CNPJ -- and a
     * ten- or eleven-digit string that is not a valid CPF is taken as a phone number, which is the
     * one genuinely ambiguous case in the scheme. An eleven-digit phone number whose digits happen
     * to satisfy the CPF checksum will be read as a CPF, and there is no way around that from the
     * string alone: the app has to ask.
     */
    public static PixKey parse(String raw) {
        Objects.requireNonNull(raw, "raw");
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("a Pix key cannot be blank");
        }

        if (trimmed.length() == 36 && trimmed.charAt(8) == '-') {
            return random(trimmed);
        }
        if (trimmed.indexOf('@') >= 0) {
            return email(trimmed);
        }
        if (trimmed.startsWith("+")) {
            return phone(trimmed);
        }

        String digits = onlyDigits(trimmed);
        if (digits.length() == trimmed.length() || hasOnlyPunctuation(trimmed)) {
            if (digits.length() == 14 && Cnpj.isValid(digits)) {
                return cnpj(digits);
            }
            if (digits.length() == 11 && Cpf.isValid(digits)) {
                return cpf(digits);
            }
            if (digits.length() == 10 || digits.length() == 11) {
                return phone(digits);
            }
        }
        throw new IllegalArgumentException("cannot tell what kind of Pix key this is: " + raw);
    }

    /** Parses without throwing, for a payer's free-text field. */
    public static java.util.Optional<PixKey> tryParse(String raw) {
        try {
            return java.util.Optional.of(parse(raw));
        } catch (RuntimeException malformed) {
            return java.util.Optional.empty();
        }
    }

    // ------------------------------------------------------------------ display

    /**
     * The key as it should be shown to a payer confirming a transfer.
     *
     * <p>A CPF key is masked. The payer is entitled to see enough to recognise who they are paying
     * and not entitled to harvest the full document number of everyone they have ever paid, which
     * is what an unmasked screen turns into.
     */
    public String display() {
        return switch (type) {
            case CPF -> "***." + value.substring(3, 6) + "." + value.substring(6, 9) + "-**";
            case CNPJ -> Cnpj.of(value).formatted();
            case EMAIL -> maskEmail();
            case PHONE -> maskPhone();
            case RANDOM -> value;
        };
    }

    private String maskEmail() {
        int at = value.indexOf('@');
        String local = value.substring(0, at);
        String domain = value.substring(at);
        if (local.length() <= 2) {
            return local.charAt(0) + "*" + domain;
        }
        return local.charAt(0) + "*".repeat(local.length() - 2)
                + local.charAt(local.length() - 1) + domain;
    }

    private String maskPhone() {
        return value.length() <= 4
                ? value
                : "+" + "*".repeat(value.length() - 5) + value.substring(value.length() - 4);
    }

    /** Whether the key belongs to a company rather than a person, as far as the type can tell. */
    public boolean isCompanyKey() {
        return type == PixKeyType.CNPJ;
    }

    // ------------------------------------------------------------------ helpers

    private static String onlyDigits(String value) {
        StringBuilder digits = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character >= '0' && character <= '9') {
                digits.append(character);
            }
        }
        return digits.toString();
    }

    private static boolean hasOnlyPunctuation(String value) {
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            boolean allowed = (character >= '0' && character <= '9')
                    || character == '.' || character == '-' || character == '/'
                    || character == '(' || character == ')' || character == ' ';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private static boolean isEmailShaped(String value) {
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@') || at == value.length() - 1) {
            return false;
        }
        String domain = value.substring(at + 1);
        int dot = domain.indexOf('.');
        if (dot <= 0 || dot == domain.length() - 1) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return type + ":" + value;
    }
}
