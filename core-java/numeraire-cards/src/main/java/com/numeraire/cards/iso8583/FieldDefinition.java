package com.numeraire.cards.iso8583;

import java.util.Objects;

/**
 * One field's rules: what it is called, what it holds, and how long it may be.
 *
 * <p>A message is only interpretable against a definition table like this one. The bytes on the wire
 * carry no types and no names, which is why two implementations reading the same message can
 * disagree about where field 12 ends -- and why the table is data here rather than a switch
 * statement scattered through a parser.
 */
public record FieldDefinition(
        int number, String name, FieldType type, LengthType lengthType, int maxLength) {

    public FieldDefinition {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(lengthType, "lengthType");
        if (number < 1 || number > 128) {
            throw new IllegalArgumentException("an ISO 8583 field is 1 to 128: " + number);
        }
        if (maxLength < 1) {
            throw new IllegalArgumentException("a field holds at least one character");
        }
    }

    public static FieldDefinition fixed(int number, String name, FieldType type, int length) {
        return new FieldDefinition(number, name, type, LengthType.FIXED, length);
    }

    public static FieldDefinition llvar(int number, String name, FieldType type, int maxLength) {
        return new FieldDefinition(number, name, type, LengthType.LLVAR, maxLength);
    }

    public static FieldDefinition lllvar(int number, String name, FieldType type, int maxLength) {
        return new FieldDefinition(number, name, type, LengthType.LLLVAR, maxLength);
    }

    /** How many characters this field occupies on the wire, content plus any length prefix. */
    public int wireLength(String value) {
        return lengthType.isVariable()
                ? lengthType.prefixDigits() + value.length()
                : maxLength;
    }

    /** Pads a value to a fixed field's length, in the direction the type requires. */
    public String pad(String value) {
        if (lengthType.isVariable()) {
            return value;
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException("field " + number + " (" + name + ") holds "
                    + maxLength + " characters and was given " + value.length());
        }
        String padding = String.valueOf(type.padCharacter()).repeat(maxLength - value.length());
        return type.padsLeft() ? padding + value : value + padding;
    }

    @Override
    public String toString() {
        return "DE" + number + " " + name;
    }
}
