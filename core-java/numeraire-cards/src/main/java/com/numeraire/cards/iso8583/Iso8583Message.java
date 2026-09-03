package com.numeraire.cards.iso8583;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * An ISO 8583 message: a four-digit type indicator, a bitmap saying which fields are present, and
 * the fields themselves in ascending order.
 *
 * <p>The bitmap is the whole design. Sixty-four bits, one per field, and bit 1 means a second bitmap
 * follows for fields 65 to 128 -- so a message carries only the fields it needs and the reader knows
 * which those are before parsing any of them. It is a 1987 design for expensive links and it holds
 * up well.
 *
 * <p>Bits are numbered from 1, and the first bit is the most significant bit of the first byte.
 * Getting that backwards is the classic ISO 8583 bug: the message parses, the bitmap looks
 * plausible, and every field is attributed to the wrong number.
 *
 * <p>This implementation encodes the bitmap as hexadecimal characters, which is what most acquirer
 * links use in practice. The alternative is raw binary, and the difference is a property of the
 * link rather than of the standard.
 */
public final class Iso8583Message {

    private final String mti;
    private final Map<Integer, String> fields = new TreeMap<>();

    public Iso8583Message(String mti) {
        Objects.requireNonNull(mti, "mti");
        if (mti.length() != 4) {
            throw new IllegalArgumentException("a message type indicator is four digits: " + mti);
        }
        for (int i = 0; i < 4; i++) {
            char character = mti.charAt(i);
            if (character < '0' || character > '9') {
                throw new IllegalArgumentException("a message type indicator is digits: " + mti);
            }
        }
        this.mti = mti;
    }

    // ------------------------------------------------------------------ fields

    public Iso8583Message set(int field, String value) {
        Objects.requireNonNull(value, "value");
        if (field == 1) {
            throw new IllegalArgumentException(
                    "field 1 is the secondary bitmap and is derived, not set");
        }
        FieldDefinition definition = Iso8583Spec.require(field);
        if (definition.lengthType().isVariable() && value.length() > definition.maxLength()) {
            throw new IllegalArgumentException("field " + field + " (" + definition.name()
                    + ") holds at most " + definition.maxLength() + " characters, given "
                    + value.length());
        }
        fields.put(field, value);
        return this;
    }

    public Iso8583Message set(int field, long value) {
        return set(field, String.valueOf(value));
    }

    public Optional<String> get(int field) {
        return Optional.ofNullable(fields.get(field));
    }

    public String require(int field) {
        String value = fields.get(field);
        if (value == null) {
            throw new IllegalArgumentException("field " + field + " is not present");
        }
        return value;
    }

    public boolean has(int field) {
        return fields.containsKey(field);
    }

    public Map<Integer, String> fields() {
        return new LinkedHashMap<>(fields);
    }

    public String mti() {
        return mti;
    }

    // ------------------------------------------------------------------ the message type

    /** The version digit: 0 for the 1987 standard. */
    public char version() {
        return mti.charAt(0);
    }

    /** The class: 1 authorisation, 2 financial, 4 reversal, 8 network management. */
    public char messageClass() {
        return mti.charAt(1);
    }

    /** The function: 0 request, 1 request response, 2 advice, 3 advice response. */
    public char messageFunction() {
        return mti.charAt(2);
    }

    public boolean isRequest() {
        return mti.charAt(2) == '0';
    }

    public boolean isResponse() {
        return mti.charAt(2) == '1' || mti.charAt(2) == '3';
    }

    /**
     * The response message type for this request: the function digit goes up by one.
     *
     * <p>0100 becomes 0110, 0200 becomes 0210, 0400 becomes 0410. It is a rule rather than a table,
     * and writing it as a table is how a network management response ends up with the wrong type.
     */
    public String responseMti() {
        if (!isRequest()) {
            throw new IllegalStateException(mti + " is not a request, so it has no response type");
        }
        return mti.substring(0, 2) + (char) (mti.charAt(2) + 1) + mti.charAt(3);
    }

    // ------------------------------------------------------------------ the bitmap

    /** Whether any field above 64 is present, which is what forces a secondary bitmap. */
    public boolean hasSecondaryBitmap() {
        return fields.keySet().stream().anyMatch(field -> field > 64);
    }

    /**
     * The bitmap as hexadecimal: sixteen characters, or thirty-two when a secondary is needed.
     *
     * <p>Bit 1 is the most significant bit of the first byte and marks the presence of the secondary
     * bitmap; bit n marks field n. The numbering runs from 1, so field 2 is the second-most
     * significant bit -- an off-by-one here shifts every field by one position and the message still
     * parses.
     */
    public String bitmapHex() {
        boolean secondary = hasSecondaryBitmap();
        byte[] bitmap = new byte[secondary ? 16 : 8];

        if (secondary) {
            bitmap[0] |= (byte) 0x80;
        }
        for (int field : fields.keySet()) {
            int index = field - 1;
            bitmap[index / 8] |= (byte) (0x80 >> (index % 8));
        }

        StringBuilder hex = new StringBuilder(bitmap.length * 2);
        for (byte value : bitmap) {
            hex.append(String.format("%02X", value));
        }
        return hex.toString();
    }

    // ------------------------------------------------------------------ the wire

    /** Packs the message: type indicator, bitmap, then each present field in ascending order. */
    public String pack() {
        StringBuilder packed = new StringBuilder();
        packed.append(mti).append(bitmapHex());

        for (Map.Entry<Integer, String> entry : fields.entrySet()) {
            FieldDefinition definition = Iso8583Spec.require(entry.getKey());
            String value = entry.getValue();

            if (definition.lengthType().isVariable()) {
                packed.append(String.format(
                        "%0" + definition.lengthType().prefixDigits() + "d", value.length()));
                packed.append(value);
            } else {
                packed.append(definition.pad(value));
            }
        }
        return packed.toString();
    }

    /** Reads a packed message back. */
    public static Iso8583Message unpack(String packed) {
        Objects.requireNonNull(packed, "packed");
        if (packed.length() < 20) {
            throw new IllegalArgumentException(
                    "a message is at least a four-digit type and a sixteen-character bitmap");
        }

        Iso8583Message message = new Iso8583Message(packed.substring(0, 4));
        boolean secondary = hexNibble(packed.charAt(4)) >= 8;
        int bitmapChars = secondary ? 32 : 16;

        if (packed.length() < 4 + bitmapChars) {
            throw new IllegalArgumentException(
                    "the bitmap says a secondary follows and the message is too short for one");
        }
        String bitmapHex = packed.substring(4, 4 + bitmapChars);
        int position = 4 + bitmapChars;

        for (int field = 2; field <= bitmapChars * 4; field++) {
            if (!isSet(bitmapHex, field)) {
                continue;
            }
            FieldDefinition definition = Iso8583Spec.require(field);

            int length;
            if (definition.lengthType().isVariable()) {
                int prefix = definition.lengthType().prefixDigits();
                if (position + prefix > packed.length()) {
                    throw new IllegalArgumentException(
                            "the message ends inside the length prefix of field " + field);
                }
                length = Integer.parseInt(packed.substring(position, position + prefix));
                position += prefix;
                if (length > definition.maxLength()) {
                    throw new IllegalArgumentException("field " + field + " declares " + length
                            + " characters and its maximum is " + definition.maxLength()
                            + "; the bitmap and the content disagree");
                }
            } else {
                length = definition.maxLength();
            }

            if (position + length > packed.length()) {
                throw new IllegalArgumentException("field " + field + " needs " + length
                        + " characters and only " + (packed.length() - position) + " remain");
            }
            message.fields.put(field, packed.substring(position, position + length));
            position += length;
        }

        if (position != packed.length()) {
            throw new IllegalArgumentException((packed.length() - position)
                    + " characters remain after the last field the bitmap declares;"
                    + " the message and the bitmap do not agree");
        }
        return message;
    }

    /** Whether the given field's bit is set in a hexadecimal bitmap. */
    static boolean isSet(String bitmapHex, int field) {
        int index = field - 1;
        int nibble = hexNibble(bitmapHex.charAt(index / 4));
        return (nibble & (0x8 >> (index % 4))) != 0;
    }

    private static int hexNibble(char character) {
        if (character >= '0' && character <= '9') {
            return character - '0';
        }
        if (character >= 'A' && character <= 'F') {
            return character - 'A' + 10;
        }
        if (character >= 'a' && character <= 'f') {
            return character - 'a' + 10;
        }
        throw new IllegalArgumentException("'" + character + "' is not a hexadecimal digit");
    }

    /**
     * A readable dump, with the PAN and the PIN block masked.
     *
     * <p>Masking here rather than at the caller, because this is what gets written to a log when
     * something goes wrong, and a full PAN in a log is a reportable incident regardless of how it
     * got there.
     */
    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append("MTI ").append(mti).append('\n');
        text.append("bitmap ").append(bitmapHex()).append('\n');
        for (Map.Entry<Integer, String> entry : fields.entrySet()) {
            FieldDefinition definition = Iso8583Spec.require(entry.getKey());
            String value = entry.getValue();
            if (entry.getKey() == 2 || entry.getKey() == 35 || entry.getKey() == 45) {
                value = value.length() <= 10
                        ? "*".repeat(value.length())
                        : value.substring(0, 6) + "*".repeat(value.length() - 10)
                                + value.substring(value.length() - 4);
            } else if (entry.getKey() == 52) {
                value = "*".repeat(value.length());
            }
            text.append(String.format("  %-4s %-40s %s%n",
                    "DE" + entry.getKey(), definition.name(), value));
        }
        return text.toString();
    }

    @Override
    public String toString() {
        return "Iso8583Message[" + mti + ", " + fields.size() + " fields]";
    }
}
