package com.numeraire.swift;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A SWIFT MT message: five blocks, of which the fourth carries the payment.
 *
 * <pre>
 *   {1:F01BANKBRSPAXXX0000000000}   basic header -- who is sending
 *   {2:I103DEUTDEFFXXXXN}           application header -- what, to whom, how urgently
 *   {3:{108:MYREF}}                 user header -- optional references
 *   {4:                             text -- the fields, one per line, ending with a hyphen
 *   :20:REFERENCE
 *   :32A:260310USD1234,56
 *   -}
 *   {5:{CHK:0123456789AB}}          trailer -- the checksum
 * </pre>
 *
 * <p>The format is from 1977 and it shows. Fields are identified by a tag between colons at the
 * start of a line, values run to the next tag, and a field may span lines -- so a naive
 * line-by-line parser splits a beneficiary's address into fields that do not exist. The parsing
 * here is tag-driven rather than line-driven for that reason.
 *
 * <p>Block 4 ends with a line containing only a hyphen. Messages missing it are rejected by the
 * network, and a writer that omits it produces something that looks right in a file and is never
 * delivered.
 */
public final class MtMessage {

    private final String basicHeader;
    private final String applicationHeader;
    private final Map<String, String> userHeader = new LinkedHashMap<>();
    private final Map<String, String> fields = new LinkedHashMap<>();
    private final Map<String, String> trailer = new LinkedHashMap<>();

    /**
     * Every field in the order it appears, repeats included.
     *
     * <p>The map above cannot hold a tag twice, and several message types need exactly that: an
     * MT940 statement carries one :61: per movement, each optionally followed by its own :86:. A
     * map-only representation silently keeps the last one, so a statement of forty movements
     * round-trips as a statement of one -- and the balance check then fails for a reason that has
     * nothing to do with the data.
     */
    private final List<String[]> ordered = new ArrayList<>();

    public MtMessage(String basicHeader, String applicationHeader) {
        this.basicHeader = Objects.requireNonNull(basicHeader, "basicHeader");
        this.applicationHeader = Objects.requireNonNull(applicationHeader, "applicationHeader");
    }

    /**
     * Builds the headers from their parts.
     *
     * <p>The logical terminal address in block 1 is twelve characters: an eight-character BIC, a
     * one-character terminal code, and the three-character branch. The terminal code is inserted in
     * the middle rather than appended, which is the detail that makes a hand-built header wrong --
     * an eleven-character BIC does not simply go in as it stands.
     */
    public static MtMessage create(
            String senderBic, String receiverBic, String messageType, char priority) {
        String sender = logicalTerminal(senderBic);
        String receiver = logicalTerminal(receiverBic);
        return new MtMessage(
                "F01" + sender + "0000000000",
                "I" + messageType + receiver + priority);
    }

    /** Turns a BIC into the twelve-character logical terminal address block 1 carries. */
    static String logicalTerminal(String bic) {
        String value = bic.toUpperCase();
        if (value.length() == 8) {
            value = value + "XXX";
        }
        if (value.length() != 11) {
            throw new IllegalArgumentException("a BIC is eight or eleven characters: " + bic);
        }
        // The terminal code goes between the institution-country-location part and the branch.
        return value.substring(0, 8) + "A" + value.substring(8);
    }

    // ------------------------------------------------------------------ content

    /** Sets a field, replacing any existing occurrence of the tag. */
    public MtMessage field(String tag, String value) {
        Objects.requireNonNull(tag, "tag");
        Objects.requireNonNull(value, "value");
        fields.put(tag, value);
        ordered.removeIf(entry -> entry[0].equals(tag));
        ordered.add(new String[] {tag, value});
        return this;
    }

    /**
     * Appends a field, keeping any earlier occurrence of the same tag.
     *
     * <p>For the tags that legitimately repeat. {@link #field} is the wrong method for those: it
     * replaces, and a statement built with it has one line.
     */
    public MtMessage add(String tag, String value) {
        Objects.requireNonNull(tag, "tag");
        Objects.requireNonNull(value, "value");
        fields.putIfAbsent(tag, value);
        ordered.add(new String[] {tag, value});
        return this;
    }

    /** Every occurrence of a tag, in order. Empty when the tag is absent. */
    public List<String> all(String tag) {
        List<String> values = new ArrayList<>();
        for (String[] entry : ordered) {
            if (entry[0].equals(tag)) {
                values.add(entry[1]);
            }
        }
        return values;
    }

    /** Every field in the order it appears, as tag-value pairs. */
    public List<String[]> orderedFields() {
        return List.copyOf(ordered);
    }

    public MtMessage userHeader(String tag, String value) {
        userHeader.put(tag, value);
        return this;
    }

    public Optional<String> field(String tag) {
        return Optional.ofNullable(fields.get(tag));
    }

    public String requireField(String tag) {
        String value = fields.get(tag);
        if (value == null) {
            throw new IllegalArgumentException("field :" + tag + ": is not present");
        }
        return value;
    }

    public boolean has(String tag) {
        return fields.containsKey(tag);
    }

    public Map<String, String> fields() {
        return new LinkedHashMap<>(fields);
    }

    public String basicHeader() {
        return basicHeader;
    }

    public String applicationHeader() {
        return applicationHeader;
    }

    /** The three digits identifying what kind of message this is: 103, 202, 940. */
    public String messageType() {
        return applicationHeader.substring(1, 4);
    }

    public String senderBic() {
        // Block 1 is F01 then the twelve-character terminal address; the terminal code comes out.
        String terminal = basicHeader.substring(3, 15);
        return terminal.substring(0, 8) + terminal.substring(9);
    }

    public String receiverBic() {
        String terminal = applicationHeader.substring(4, 16);
        return terminal.substring(0, 8) + terminal.substring(9);
    }

    // ------------------------------------------------------------------ the wire

    /** Renders the message in the block format the network carries. */
    public String render() {
        StringBuilder text = new StringBuilder();
        text.append("{1:").append(basicHeader).append('}');
        text.append("{2:").append(applicationHeader).append('}');

        if (!userHeader.isEmpty()) {
            text.append("{3:");
            for (Map.Entry<String, String> entry : userHeader.entrySet()) {
                text.append('{').append(entry.getKey()).append(':').append(entry.getValue())
                        .append('}');
            }
            text.append('}');
        }

        text.append("{4:\r\n");
        // The ordered list rather than the map, so a tag that legitimately repeats -- :61: and
        // :86: on a statement -- is rendered once per occurrence rather than once in total.
        for (String[] entry : ordered) {
            text.append(':').append(entry[0]).append(':').append(entry[1]).append("\r\n");
        }
        // The lone hyphen closes block 4. Without it the network rejects the message.
        text.append("-}");

        if (!trailer.isEmpty()) {
            text.append("{5:");
            for (Map.Entry<String, String> entry : trailer.entrySet()) {
                text.append('{').append(entry.getKey()).append(':').append(entry.getValue())
                        .append('}');
            }
            text.append('}');
        }
        return text.toString();
    }

    /** Reads a rendered message back. */
    public static MtMessage parse(String raw) {
        Objects.requireNonNull(raw, "raw");
        Map<String, String> blocks = splitBlocks(raw);

        String basic = blocks.get("1");
        String application = blocks.get("2");
        if (basic == null || application == null) {
            throw new IllegalArgumentException(
                    "an MT message needs blocks 1 and 2; found " + blocks.keySet());
        }

        MtMessage message = new MtMessage(basic, application);

        if (blocks.containsKey("3")) {
            for (Map.Entry<String, String> entry : splitBlocks(blocks.get("3")).entrySet()) {
                message.userHeader.put(entry.getKey(), entry.getValue());
            }
        }
        if (blocks.containsKey("5")) {
            for (Map.Entry<String, String> entry : splitBlocks(blocks.get("5")).entrySet()) {
                message.trailer.put(entry.getKey(), entry.getValue());
            }
        }
        if (blocks.containsKey("4")) {
            for (String[] entry : parseText(blocks.get("4"))) {
                message.fields.putIfAbsent(entry[0], entry[1]);
                message.ordered.add(entry);
            }
        }
        return message;
    }

    /**
     * Splits {@code {tag:content}} sequences, tracking nesting.
     *
     * <p>Nesting has to be tracked because block 3 and block 5 contain braces of their own. Finding
     * the closing brace with {@code indexOf} ends block 3 at the first inner one and the rest of
     * the message is read as rubbish.
     */
    private static Map<String, String> splitBlocks(String raw) {
        Map<String, String> blocks = new LinkedHashMap<>();
        int position = 0;

        while (position < raw.length()) {
            int open = raw.indexOf('{', position);
            if (open < 0) {
                break;
            }
            int colon = raw.indexOf(':', open);
            if (colon < 0) {
                throw new IllegalArgumentException("a block with no tag at position " + open);
            }

            int depth = 1;
            int scan = colon + 1;
            while (scan < raw.length() && depth > 0) {
                char character = raw.charAt(scan);
                if (character == '{') {
                    depth++;
                } else if (character == '}') {
                    depth--;
                }
                scan++;
            }
            if (depth != 0) {
                throw new IllegalArgumentException(
                        "block " + raw.substring(open + 1, colon) + " is not closed");
            }
            blocks.put(raw.substring(open + 1, colon), raw.substring(colon + 1, scan - 1));
            position = scan;
        }
        return blocks;
    }

    /**
     * Parses block 4 by tag rather than by line.
     *
     * <p>A field's value runs to the next tag, and may span several lines: a beneficiary's name and
     * address in field 59 is four lines of one field. Splitting on newlines turns the second line
     * into a field with no tag, and the address is lost or misfiled.
     */
    private static List<String[]> parseText(String block) {
        List<String[]> fields = new ArrayList<>();
        String text = block.strip();
        if (text.endsWith("-")) {
            text = text.substring(0, text.length() - 1);
        }

        List<int[]> tagPositions = new ArrayList<>();
        for (int i = 0; i < text.length(); i++) {
            boolean startOfLine = i == 0 || text.charAt(i - 1) == '\n' || text.charAt(i - 1) == '\r';
            if (startOfLine && text.charAt(i) == ':') {
                int closing = text.indexOf(':', i + 1);
                if (closing > i && closing - i <= 5) {
                    tagPositions.add(new int[] {i, closing});
                }
            }
        }

        for (int index = 0; index < tagPositions.size(); index++) {
            int[] current = tagPositions.get(index);
            int valueStart = current[1] + 1;
            int valueEnd = index + 1 < tagPositions.size()
                    ? tagPositions.get(index + 1)[0]
                    : text.length();
            fields.add(new String[] {
                    text.substring(current[0] + 1, current[1]),
                    text.substring(valueStart, valueEnd).strip()});
        }
        return fields;
    }

    @Override
    public String toString() {
        return "MT" + messageType() + " " + senderBic() + " -> " + receiverBic()
                + " (" + fields.size() + " fields)";
    }
}
