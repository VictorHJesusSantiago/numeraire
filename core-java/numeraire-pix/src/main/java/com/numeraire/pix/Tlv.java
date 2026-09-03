package com.numeraire.pix;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The tag-length-value encoding the EMV QR specification uses, and the BR Code with it.
 *
 * <p>Each element is a two-digit tag, a two-digit decimal length, and that many characters of
 * value. Some values are themselves a sequence of elements -- the merchant account information and
 * the additional data field both are -- so the structure nests.
 *
 * <p>The length being two decimal digits rather than a byte is the constraint that shapes
 * everything: no single value can exceed 99 characters, and the length counts characters rather
 * than bytes. A payload containing a multi-byte character therefore has a length that disagrees
 * with its byte count, which is why the specification restricts the payload to ASCII and why a
 * merchant name with an accent has to be transliterated before it is encoded rather than after.
 */
public record Tlv(String tag, String value) {

    public Tlv {
        Objects.requireNonNull(tag, "tag");
        Objects.requireNonNull(value, "value");
        if (tag.length() != 2 || !isDigits(tag)) {
            throw new IllegalArgumentException("an EMV tag is two digits: " + tag);
        }
        if (value.length() > 99) {
            throw new IllegalArgumentException(
                    "an EMV value is at most 99 characters, and tag " + tag + " has "
                            + value.length() + "; the length field cannot express more");
        }
    }

    public static Tlv of(String tag, String value) {
        return new Tlv(tag, value);
    }

    /** The encoded form: tag, two-digit length, value. */
    public String encoded() {
        return tag + String.format("%02d", value.length()) + value;
    }

    /** Parses a sequence of elements, in the order they appear. */
    public static List<Tlv> parseAll(String payload) {
        Objects.requireNonNull(payload, "payload");
        List<Tlv> elements = new ArrayList<>();
        int position = 0;

        while (position < payload.length()) {
            if (position + 4 > payload.length()) {
                throw new IllegalArgumentException(
                        "a truncated element at position " + position + ": " + payload.substring(position));
            }
            String tag = payload.substring(position, position + 2);
            String lengthText = payload.substring(position + 2, position + 4);
            if (!isDigits(lengthText)) {
                throw new IllegalArgumentException(
                        "a non-numeric length at position " + (position + 2) + ": " + lengthText);
            }
            int length = Integer.parseInt(lengthText);
            int end = position + 4 + length;
            if (end > payload.length()) {
                // The commonest corruption in a scanned QR code: a length that runs off the end.
                // Reporting where it happened is what makes it diagnosable at all.
                throw new IllegalArgumentException("the element " + tag + " claims " + length
                        + " characters but only " + (payload.length() - position - 4) + " remain");
            }
            elements.add(new Tlv(tag, payload.substring(position + 4, end)));
            position = end;
        }
        return elements;
    }

    /** Parses a sequence into a map by tag, keeping the first occurrence of a repeated tag. */
    public static Map<String, String> parseToMap(String payload) {
        Map<String, String> byTag = new LinkedHashMap<>();
        for (Tlv element : parseAll(payload)) {
            byTag.putIfAbsent(element.tag(), element.value());
        }
        return byTag;
    }

    /** Encodes a sequence of elements back into a payload. */
    public static String encodeAll(List<Tlv> elements) {
        StringBuilder payload = new StringBuilder();
        for (Tlv element : elements) {
            payload.append(element.encoded());
        }
        return payload.toString();
    }

    /** Whether this element's value is itself a sequence of elements. */
    public boolean isComposite() {
        try {
            return !parseAll(value).isEmpty();
        } catch (RuntimeException notComposite) {
            return false;
        }
    }

    /** The nested elements, for a composite value. */
    public List<Tlv> children() {
        return parseAll(value);
    }

    private static boolean isDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character < '0' || character > '9') {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return tag + "(" + value.length() + ")=" + value;
    }
}
