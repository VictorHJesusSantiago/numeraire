package com.numeraire.swift;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Block 5: the trailer, and the checksum that says the message arrived intact.
 *
 * <p>The CHK field is twelve hexadecimal characters computed over blocks 2, 3 and 4 -- the routing,
 * the user header and the text. Not over block 1, because block 1 is rewritten by every node the
 * message passes through: it carries the sending terminal and the session, and a checksum covering
 * it would fail at the first hop.
 *
 * <p>That exclusion is the detail an implementation gets wrong, and the failure is confusing: the
 * message checks out locally, is sent, and is rejected by the network with a checksum error that
 * points at the content rather than at the header nobody thought about.
 *
 * <p>The other trailer fields carry operational meaning worth honouring:
 *
 * <ul>
 *   <li><b>PDE</b> -- possible duplicate emission. The sender is not sure the message went, and has
 *       sent it again. The receiver must check before acting: a payment carrying PDE that is
 *       processed twice is a duplicate the sender warned about.
 *   <li><b>PDM</b> -- possible duplicate message, set by the network rather than the sender.
 *   <li><b>MRF</b> -- a message reference for a retrieved copy, which is not a new instruction.
 * </ul>
 */
public record Trailer(String checksum, boolean possibleDuplicateEmission,
        boolean possibleDuplicateMessage, String messageReference) {

    public Trailer {
        Objects.requireNonNull(checksum, "checksum");
        if (checksum.length() != 12) {
            throw new IllegalArgumentException(
                    "a CHK value is twelve hexadecimal characters: " + checksum);
        }
    }

    /**
     * Computes the checksum over blocks 2, 3 and 4.
     *
     * <p>Block 1 is excluded because every node rewrites it. A checksum covering it fails at the
     * first hop, and the error the network reports points at the content rather than at the header.
     *
     * <p>SWIFT's own algorithm is a proprietary MAC; this uses SHA-256 truncated to twelve hex
     * characters, which has the same shape and the same properties for the purpose here -- it
     * detects alteration and it is not a signature. Saying so is better than implying an
     * interoperability this cannot have.
     */
    public static String computeChecksum(String rendered) {
        String covered = blocksTwoThreeAndFour(rendered);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(covered.getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder(12);
            for (int i = 0; i < 6; i++) {
                hex.append(String.format("%02X", digest[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required of every JVM", impossible);
        }
    }

    /**
     * Extracts the blocks the checksum covers, in order.
     *
     * <p>Block 1 is skipped deliberately. A message whose only difference from another is its
     * block 1 has the same checksum, which is exactly right: it is the same message, sent from a
     * different terminal or in a different session.
     */
    static String blocksTwoThreeAndFour(String rendered) {
        StringBuilder covered = new StringBuilder();
        for (String block : new String[] {"2", "3", "4"}) {
            extractBlock(rendered, block).ifPresent(content ->
                    covered.append('{').append(block).append(':').append(content).append('}'));
        }
        return covered.toString();
    }

    private static Optional<String> extractBlock(String rendered, String tag) {
        String opening = "{" + tag + ":";
        int start = rendered.indexOf(opening);
        if (start < 0) {
            return Optional.empty();
        }

        int depth = 1;
        int scan = start + opening.length();
        while (scan < rendered.length() && depth > 0) {
            char character = rendered.charAt(scan);
            if (character == '{') {
                depth++;
            } else if (character == '}') {
                depth--;
            }
            scan++;
        }
        return depth == 0
                ? Optional.of(rendered.substring(start + opening.length(), scan - 1))
                : Optional.empty();
    }

    /** A trailer for a message being sent for the first time. */
    public static Trailer forMessage(String rendered) {
        return new Trailer(computeChecksum(rendered), false, false, null);
    }

    /**
     * A trailer marking a message the sender is resending.
     *
     * <p>The receiver must check before acting. A payment carrying PDE that is processed twice is a
     * duplicate the sender explicitly warned about.
     */
    public static Trailer possibleDuplicate(String rendered) {
        return new Trailer(computeChecksum(rendered), true, false, null);
    }

    /** Whether the receiver must check for a duplicate before acting on the message. */
    public boolean requiresDuplicateCheck() {
        return possibleDuplicateEmission || possibleDuplicateMessage;
    }

    /** Verifies a rendered message against the checksum in its own trailer. */
    public static boolean verify(String rendered) {
        Optional<String> block5 = extractBlock(rendered, "5");
        if (block5.isEmpty()) {
            return false;
        }
        String declared = fieldIn(block5.get(), "CHK");
        return declared != null && declared.equals(computeChecksum(rendered));
    }

    /** Reads a trailer out of a rendered message. */
    public static Optional<Trailer> parse(String rendered) {
        Optional<String> block5 = extractBlock(rendered, "5");
        if (block5.isEmpty()) {
            return Optional.empty();
        }
        String content = block5.get();
        String checksum = fieldIn(content, "CHK");
        if (checksum == null) {
            return Optional.empty();
        }
        return Optional.of(new Trailer(checksum,
                content.contains("{PDE:"), content.contains("{PDM:"),
                fieldIn(content, "MRF")));
    }

    private static String fieldIn(String block, String tag) {
        String opening = "{" + tag + ":";
        int start = block.indexOf(opening);
        if (start < 0) {
            return null;
        }
        int end = block.indexOf('}', start);
        return end < 0 ? null : block.substring(start + opening.length(), end);
    }

    /** Renders block 5. */
    public String render() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("CHK", checksum);
        if (possibleDuplicateEmission) {
            fields.put("PDE", "");
        }
        if (possibleDuplicateMessage) {
            fields.put("PDM", "");
        }
        if (messageReference != null) {
            fields.put("MRF", messageReference);
        }

        StringBuilder block = new StringBuilder("{5:");
        for (Map.Entry<String, String> field : fields.entrySet()) {
            block.append('{').append(field.getKey()).append(':').append(field.getValue())
                    .append('}');
        }
        return block.append('}').toString();
    }

    /** Appends the trailer to a rendered message. */
    public static String seal(String rendered) {
        return rendered + forMessage(rendered).render();
    }

    @Override
    public String toString() {
        return "Trailer[CHK=" + checksum + (possibleDuplicateEmission ? ", PDE" : "") + "]";
    }
}
