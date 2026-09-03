package com.numeraire.cards.iso8583.network;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Mastercard's field 48: private data subelements, which are tag-length-value.
 *
 * <p>Every network defines the private fields differently, and field 48 is where the difference is
 * sharpest. Mastercard packs it as a run of <b>PDS</b> entries — a four-digit tag, a two-digit
 * length, then that many characters of data — repeated until the field runs out. Visa's field 62
 * with the same job is fixed-position subfields with no tags at all (see {@link VisaPrivateFields}).
 * They are the same field number carrying incompatible structures, which is why each network is a
 * type rather than a configuration flag.
 *
 * <p><b>The length prefix is the whole risk.</b> A run of TLV entries has no separators and no
 * terminator: the only thing telling the parser where entry two begins is the length of entry one.
 * A length one character wrong does not corrupt one subelement — it shifts every subsequent tag by
 * one character, and the parser then reads a length out of the middle of somebody's data and
 * either walks off the end of the field or, much worse, produces a plausible-looking set of
 * subelements that are entirely fictional. So this parser refuses a malformed run rather than
 * returning what it managed to read, because a partial parse of a TLV run is not partial data, it
 * is wrong data.
 */
public final class MastercardPds {

    /** The tags this codebase knows the meaning of. */
    private static final Map<String, String> KNOWN_TAGS = new LinkedHashMap<>();

    static {
        KNOWN_TAGS.put("0023", "Terminal type");
        KNOWN_TAGS.put("0025", "Card data input capability");
        KNOWN_TAGS.put("0026", "Cardholder authentication capability");
        KNOWN_TAGS.put("0043", "Program registration identifier");
        KNOWN_TAGS.put("0044", "Cardholder verification method");
        KNOWN_TAGS.put("0052", "Cardholder identification method");
        KNOWN_TAGS.put("0105", "Multi-clearing sequence number");
        KNOWN_TAGS.put("0122", "Supporting document indicator");
        KNOWN_TAGS.put("0126", "Wallet program data");
        KNOWN_TAGS.put("0148", "Merchant advice code");
        KNOWN_TAGS.put("0158", "Business activity");
        KNOWN_TAGS.put("0165", "Settlement indicator");
        KNOWN_TAGS.put("0170", "Account status");
        KNOWN_TAGS.put("0198", "Transaction integrity classification");
    }

    /** One subelement. */
    public record Subelement(String tag, String value) {

        public Subelement {
            if (tag == null || !tag.matches("\\d{4}")) {
                throw new IllegalArgumentException("a PDS tag is four digits and this is '" + tag + "'");
            }
            if (value == null) {
                throw new IllegalArgumentException("a PDS value is required, even if empty");
            }
            if (value.length() > 99) {
                // The length prefix is two digits, so ninety-nine characters is the ceiling. A
                // longer value cannot be expressed and must not be silently cut.
                throw new IllegalArgumentException(
                        "a PDS length is two digits, so a value holds 99 characters and '" + tag
                                + "' has " + value.length());
            }
        }

        /** The tag's meaning, when this codebase knows it. */
        public Optional<String> description() {
            return Optional.ofNullable(KNOWN_TAGS.get(tag));
        }

        /** The entry as it travels: tag, two-digit length, value. */
        public String render() {
            return tag + String.format("%02d", value.length()) + value;
        }
    }

    private final List<Subelement> subelements = new ArrayList<>();

    /** Adds a subelement. Order is preserved, because Mastercard's is significant. */
    public MastercardPds add(String tag, String value) {
        subelements.add(new Subelement(tag, value));
        return this;
    }

    public List<Subelement> subelements() {
        return List.copyOf(subelements);
    }

    /**
     * The first value carried under a tag.
     *
     * <p>First, not only: a tag may legitimately repeat, and {@link #all(String)} returns the rest.
     */
    public Optional<String> value(String tag) {
        return subelements.stream()
                .filter(subelement -> subelement.tag().equals(tag))
                .map(Subelement::value)
                .findFirst();
    }

    /** Every value carried under a tag, in order. */
    public List<String> all(String tag) {
        return subelements.stream()
                .filter(subelement -> subelement.tag().equals(tag))
                .map(Subelement::value)
                .toList();
    }

    /** The whole field, ready to be placed in field 48. */
    public String render() {
        StringBuilder rendered = new StringBuilder();
        for (Subelement subelement : subelements) {
            rendered.append(subelement.render());
        }
        return rendered.toString();
    }

    /**
     * Parses a field 48.
     *
     * <p>Refuses a malformed run outright. A partial parse of a TLV stream is not partial data: once
     * one length is wrong every subsequent tag is read from the middle of somebody else's value, and
     * the result is a plausible set of subelements that never existed.
     *
     * @throws IllegalArgumentException naming the offset, because that is what an operator needs to
     *         find the byte that broke.
     */
    public static MastercardPds parse(String field48) {
        if (field48 == null) {
            throw new IllegalArgumentException("a field 48 is required");
        }
        MastercardPds pds = new MastercardPds();
        int position = 0;
        while (position < field48.length()) {
            if (field48.length() - position < 6) {
                throw new IllegalArgumentException(
                        "a PDS entry is at least six characters (four of tag, two of length) and "
                                + (field48.length() - position) + " remain at offset " + position);
            }
            String tag = field48.substring(position, position + 4);
            if (!tag.matches("\\d{4}")) {
                throw new IllegalArgumentException(
                        "a PDS tag is four digits and '" + tag + "' is at offset " + position);
            }
            String lengthText = field48.substring(position + 4, position + 6);
            if (!lengthText.matches("\\d{2}")) {
                throw new IllegalArgumentException(
                        "a PDS length is two digits and '" + lengthText + "' is at offset "
                                + (position + 4));
            }
            int length = Integer.parseInt(lengthText);
            int start = position + 6;
            if (start + length > field48.length()) {
                // The characteristic failure: a length that runs past the end of the field. It
                // means an earlier length was wrong, so nothing read so far can be trusted.
                throw new IllegalArgumentException(
                        "tag " + tag + " at offset " + position + " declares " + length
                                + " characters and only " + (field48.length() - start)
                                + " remain; an earlier length must be wrong, so the whole run is"
                                + " rejected rather than partially returned");
            }
            pds.add(tag, field48.substring(start, start + length));
            position = start + length;
        }
        return pds;
    }

    /** The tags this codebase can name. */
    public static Map<String, String> knownTags() {
        return Map.copyOf(KNOWN_TAGS);
    }

    public int size() {
        return subelements.size();
    }

    @Override
    public String toString() {
        return "Mastercard PDS[" + subelements.size() + " subelements]";
    }
}
