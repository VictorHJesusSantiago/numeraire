package com.numeraire.cards.iso8583;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The field table: what each data element means and how long it is.
 *
 * <p>This is the 1987 version of the standard, which is what card networks still run on. The later
 * versions exist and almost nothing uses them.
 *
 * <p>A message cannot be parsed without a table like this, and every network has its own dialect of
 * it -- Visa, Mastercard and the domestic Brazilian schemes all differ on the private-use fields
 * from 60 upward. What is here is the common core plus the fields an issuer actually needs; the
 * private ones are declared as variable-length alphanumeric, which is the honest treatment for a
 * field whose meaning belongs to someone else's specification.
 */
public final class Iso8583Spec {

    private static final Map<Integer, FieldDefinition> FIELDS = new LinkedHashMap<>();

    static {
        // The bitmap itself is field 1 and is handled by the message rather than the table.
        define(FieldDefinition.llvar(2, "Primary account number", FieldType.NUMERIC, 19));
        define(FieldDefinition.fixed(3, "Processing code", FieldType.NUMERIC, 6));
        define(FieldDefinition.fixed(4, "Amount, transaction", FieldType.NUMERIC, 12));
        define(FieldDefinition.fixed(5, "Amount, settlement", FieldType.NUMERIC, 12));
        define(FieldDefinition.fixed(6, "Amount, cardholder billing", FieldType.NUMERIC, 12));
        define(FieldDefinition.fixed(7, "Transmission date and time", FieldType.NUMERIC, 10));
        define(FieldDefinition.fixed(9, "Conversion rate, settlement", FieldType.NUMERIC, 8));
        define(FieldDefinition.fixed(10, "Conversion rate, cardholder billing", FieldType.NUMERIC, 8));
        define(FieldDefinition.fixed(11, "Systems trace audit number", FieldType.NUMERIC, 6));
        define(FieldDefinition.fixed(12, "Time, local transaction", FieldType.NUMERIC, 6));
        define(FieldDefinition.fixed(13, "Date, local transaction", FieldType.NUMERIC, 4));
        define(FieldDefinition.fixed(14, "Date, expiration", FieldType.NUMERIC, 4));
        define(FieldDefinition.fixed(15, "Date, settlement", FieldType.NUMERIC, 4));
        define(FieldDefinition.fixed(18, "Merchant type", FieldType.NUMERIC, 4));
        define(FieldDefinition.fixed(19, "Acquiring country code", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(22, "Point of service entry mode", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(23, "Card sequence number", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(25, "Point of service condition code", FieldType.NUMERIC, 2));
        define(FieldDefinition.fixed(26, "Point of service capture code", FieldType.NUMERIC, 2));
        define(FieldDefinition.llvar(32, "Acquiring institution code", FieldType.NUMERIC, 11));
        define(FieldDefinition.llvar(33, "Forwarding institution code", FieldType.NUMERIC, 11));
        define(FieldDefinition.llvar(35, "Track 2 data", FieldType.TRACK, 37));
        define(FieldDefinition.lllvar(36, "Track 3 data", FieldType.TRACK, 104));
        define(FieldDefinition.fixed(37, "Retrieval reference number", FieldType.ALPHANUMERIC, 12));
        define(FieldDefinition.fixed(38, "Authorisation identification response", FieldType.ALPHANUMERIC, 6));
        define(FieldDefinition.fixed(39, "Response code", FieldType.ALPHANUMERIC, 2));
        define(FieldDefinition.fixed(41, "Card acceptor terminal identification", FieldType.ALPHANUMERIC_SPECIAL, 8));
        define(FieldDefinition.fixed(42, "Card acceptor identification code", FieldType.ALPHANUMERIC_SPECIAL, 15));
        define(FieldDefinition.fixed(43, "Card acceptor name and location", FieldType.ALPHANUMERIC_SPECIAL, 40));
        define(FieldDefinition.llvar(44, "Additional response data", FieldType.ALPHANUMERIC_SPECIAL, 25));
        define(FieldDefinition.lllvar(45, "Track 1 data", FieldType.ALPHANUMERIC_SPECIAL, 76));
        define(FieldDefinition.lllvar(48, "Additional data, private", FieldType.ALPHANUMERIC_SPECIAL, 999));
        define(FieldDefinition.fixed(49, "Currency code, transaction", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(50, "Currency code, settlement", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(51, "Currency code, cardholder billing", FieldType.NUMERIC, 3));
        define(FieldDefinition.fixed(52, "PIN data", FieldType.BINARY, 16));
        define(FieldDefinition.fixed(53, "Security related control information", FieldType.NUMERIC, 16));
        define(FieldDefinition.lllvar(54, "Additional amounts", FieldType.ALPHANUMERIC, 120));
        define(FieldDefinition.lllvar(55, "EMV data", FieldType.BINARY, 999));
        define(FieldDefinition.fixed(70, "Network management information code", FieldType.NUMERIC, 3));

        // Private use. Each network defines these differently, so they are carried as opaque
        // variable-length text rather than given a meaning this codebase cannot know.
        for (int number : new int[] {60, 61, 62, 63, 90, 95, 100, 102, 103, 120, 121, 122, 123}) {
            define(FieldDefinition.lllvar(number, "Private use " + number,
                    FieldType.ALPHANUMERIC_SPECIAL, 999));
        }
    }

    private Iso8583Spec() {
    }

    private static void define(FieldDefinition definition) {
        FIELDS.put(definition.number(), definition);
    }

    /** @throws IllegalArgumentException if the field is not in the table. */
    public static FieldDefinition require(int number) {
        FieldDefinition definition = FIELDS.get(number);
        if (definition == null) {
            throw new IllegalArgumentException("field " + number
                    + " is not defined in this table; a message containing it cannot be parsed,"
                    + " because its length is not knowable from the bytes alone");
        }
        return definition;
    }

    public static boolean isDefined(int number) {
        return FIELDS.containsKey(number);
    }

    public static Map<Integer, FieldDefinition> all() {
        return Map.copyOf(FIELDS);
    }
}
