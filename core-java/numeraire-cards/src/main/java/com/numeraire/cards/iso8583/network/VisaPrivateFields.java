package com.numeraire.cards.iso8583.network;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Visa's fields 62 and 63: fixed-position subfields, with no tags at all.
 *
 * <p>This is the counterpart to {@link MastercardPds} and the reason each network needs its own
 * type. Mastercard's private data is tag-length-value and self-describing: a parser that does not
 * recognise tag 0198 can still skip it correctly, because the length says how far. Visa's is
 * <b>positional</b> — subfield 2 is characters 3 to 10 because the specification says so, and there
 * is nothing in the data that says it.
 *
 * <p>The consequences run in opposite directions, and neither format is simply better:
 *
 * <ul>
 *   <li>Mastercard's survives an unknown subelement and dies on a wrong length.
 *   <li>Visa's survives a wrong value and dies on a wrong <i>version</i> of the specification —
 *       because if Visa adds a subfield in the middle, every position after it moves, and a parser
 *       reading the old layout finds well-formed values in the wrong fields. It does not throw. It
 *       returns an authorisation code that is really part of a timestamp.
 * </ul>
 *
 * <p>That last failure is the dangerous one, and it is why this class validates the total length
 * rather than reading whatever it is given: a field 62 of unexpected length is a specification
 * mismatch, and it is far better to refuse it than to return confident nonsense.
 */
public final class VisaPrivateFields {

    /** A positional subfield: where it starts, how long it is, what it means. */
    public record Subfield(String name, int offset, int length, String description) {

        public Subfield {
            if (offset < 0 || length <= 0) {
                throw new IllegalArgumentException(
                        "a subfield has a non-negative offset and a positive length: " + name);
            }
        }

        public int end() {
            return offset + length;
        }
    }

    /** Field 62 — custom payment service. */
    public static final int FIELD_62_LENGTH = 20;

    private static final Map<String, Subfield> FIELD_62 = new LinkedHashMap<>();

    /** Field 63 — network data. */
    public static final int FIELD_63_LENGTH = 16;

    private static final Map<String, Subfield> FIELD_63 = new LinkedHashMap<>();

    static {
        define(FIELD_62, new Subfield("authorisationCharacteristics", 0, 1,
                "Authorisation characteristics indicator"));
        define(FIELD_62, new Subfield("transactionIdentifier", 1, 15,
                "Transaction identifier, the key that links authorisation to clearing"));
        define(FIELD_62, new Subfield("validationCode", 16, 4,
                "Validation code, which detects an altered clearing record"));

        define(FIELD_63, new Subfield("networkIdentificationCode", 0, 4, "Network identification"));
        define(FIELD_63, new Subfield("timeZoneDifferential", 4, 4, "Time zone differential"));
        define(FIELD_63, new Subfield("stipReasonCode", 8, 4, "Stand-in processing reason"));
        define(FIELD_63, new Subfield("stipTransactionType", 12, 4, "Stand-in transaction type"));
    }

    private static void define(Map<String, Subfield> layout, Subfield subfield) {
        layout.put(subfield.name(), subfield);
    }

    private final Map<String, Subfield> layout;
    private final String raw;

    private VisaPrivateFields(Map<String, Subfield> layout, String raw) {
        this.layout = layout;
        this.raw = raw;
    }

    /**
     * Reads a field 62.
     *
     * @throws IllegalArgumentException when the length is not what the specification says, because
     *         a positional layout of the wrong length is a specification mismatch and reading it
     *         returns values from the wrong fields without any error at all.
     */
    public static VisaPrivateFields field62(String value) {
        return of(FIELD_62, value, FIELD_62_LENGTH, "62");
    }

    /** Reads a field 63. */
    public static VisaPrivateFields field63(String value) {
        return of(FIELD_63, value, FIELD_63_LENGTH, "63");
    }

    private static VisaPrivateFields of(Map<String, Subfield> layout, String value,
            int expectedLength, String fieldNumber) {
        if (value == null) {
            throw new IllegalArgumentException("a field " + fieldNumber + " is required");
        }
        if (value.length() != expectedLength) {
            throw new IllegalArgumentException(
                    "Visa field " + fieldNumber + " is " + expectedLength + " characters and this "
                            + "is " + value.length() + "; a positional layout of the wrong length "
                            + "reads every subfield from the wrong place and reports no error, so "
                            + "it is refused instead");
        }
        return new VisaPrivateFields(layout, value);
    }

    /**
     * A subfield's value.
     *
     * <p>By name, never by offset. A caller doing its own arithmetic is a caller that will not be
     * updated when the layout changes.
     */
    public String get(String name) {
        Subfield subfield = layout.get(name);
        if (subfield == null) {
            throw new IllegalArgumentException("no subfield named '" + name + "' in this field");
        }
        return raw.substring(subfield.offset(), subfield.end());
    }

    /** A subfield's value with its padding removed. */
    public String trimmed(String name) {
        return get(name).trim();
    }

    /** The subfield definitions, in layout order. */
    public Map<String, Subfield> layout() {
        return Map.copyOf(layout);
    }

    /** The whole field as it arrived. */
    public String raw() {
        return raw;
    }

    /**
     * Builds a field 62 from its parts.
     *
     * <p>Each part is padded to its own width, and one that is too long is refused. Silently cutting
     * a transaction identifier produces a clearing record that cannot be matched to its
     * authorisation — the one thing field 62 exists to make possible.
     */
    public static String buildField62(String authorisationCharacteristics,
            String transactionIdentifier, String validationCode) {
        StringBuilder built = new StringBuilder();
        appendPadded(built, FIELD_62.get("authorisationCharacteristics"),
                authorisationCharacteristics);
        appendPadded(built, FIELD_62.get("transactionIdentifier"), transactionIdentifier);
        appendPadded(built, FIELD_62.get("validationCode"), validationCode);
        return built.toString();
    }

    private static void appendPadded(StringBuilder target, Subfield subfield, String value) {
        String text = value == null ? "" : value;
        if (text.length() > subfield.length()) {
            throw new IllegalArgumentException(
                    subfield.name() + " holds " + subfield.length() + " characters and '" + text
                            + "' has " + text.length() + "; cutting it would break the link between"
                            + " the authorisation and its clearing");
        }
        target.append(String.format("%-" + subfield.length() + "s", text));
    }

    /** The subfield layout for field 62. */
    public static Map<String, Subfield> field62Layout() {
        return Map.copyOf(FIELD_62);
    }

    /** The subfield layout for field 63. */
    public static Map<String, Subfield> field63Layout() {
        return Map.copyOf(FIELD_63);
    }

    /** Whether a subfield of this name exists here. */
    public Optional<Subfield> subfield(String name) {
        return Optional.ofNullable(layout.get(name));
    }

    @Override
    public String toString() {
        return "Visa private field[" + raw.length() + " characters, " + layout.size()
                + " subfields]";
    }
}
