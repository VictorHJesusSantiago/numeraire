package com.numeraire.iso20022.xml;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A small XML reader for ISO 20022 documents.
 *
 * <p>It handles elements, attributes, text, self-closing tags, comments and the XML declaration.
 * It deliberately refuses a document type declaration and any entity reference other than the five
 * XML defines -- so an external entity cannot be resolved, a nested entity cannot be expanded, and
 * a payment file taken off the network cannot make this process open a URL or read a file.
 *
 * <p>Namespaces are handled by dropping the prefix. ISO 20022 documents carry exactly one payload
 * namespace, declared on the Document element, and the prefix is decoration; keeping it would mean
 * every lookup has to guess whether the sender wrote {@code Document} or {@code ns:Document}.
 */
public final class XmlParser {

    private final String xml;
    private int position;

    private XmlParser(String xml) {
        this.xml = xml;
    }

    /** Parses a document and returns its root element. */
    public static XmlElement parse(String xml) {
        Objects.requireNonNull(xml, "xml");
        XmlParser parser = new XmlParser(xml);
        return parser.readDocument();
    }

    private XmlElement readDocument() {
        skipProlog();
        XmlElement root = readElement();
        skipWhitespaceAndComments();
        if (position < xml.length()) {
            throw new IllegalArgumentException(
                    "content after the root element at position " + position);
        }
        return root;
    }

    private void skipProlog() {
        while (true) {
            skipWhitespaceAndComments();
            if (xml.startsWith("<?", position)) {
                int end = xml.indexOf("?>", position);
                if (end < 0) {
                    throw new IllegalArgumentException("an unterminated XML declaration");
                }
                position = end + 2;
                continue;
            }
            if (xml.startsWith("<!DOCTYPE", position)) {
                // Refused rather than skipped. A document type declaration is how an external
                // entity gets in, and an ISO 20022 message has no legitimate use for one.
                throw new IllegalArgumentException(
                        "a document type declaration is refused: an ISO 20022 message has no use "
                                + "for one, and it is how an external entity reference arrives");
            }
            return;
        }
    }

    private void skipWhitespaceAndComments() {
        while (position < xml.length()) {
            if (Character.isWhitespace(xml.charAt(position))) {
                position++;
            } else if (xml.startsWith("<!--", position)) {
                int end = xml.indexOf("-->", position);
                if (end < 0) {
                    throw new IllegalArgumentException("an unterminated comment");
                }
                position = end + 3;
            } else {
                return;
            }
        }
    }

    private XmlElement readElement() {
        expect('<');
        String name = readName();
        Map<String, String> attributes = readAttributes();

        if (xml.startsWith("/>", position)) {
            position += 2;
            return new XmlElement(name, attributes, null, List.of());
        }
        expect('>');

        StringBuilder text = new StringBuilder();
        List<XmlElement> children = new ArrayList<>();

        while (true) {
            if (position >= xml.length()) {
                throw new IllegalArgumentException("the element <" + name + "> is not closed");
            }
            if (xml.startsWith("</", position)) {
                position += 2;
                String closing = readName();
                skipSpaces();
                expect('>');
                if (!closing.equals(name)) {
                    throw new IllegalArgumentException(
                            "<" + name + "> is closed by </" + closing + ">");
                }
                break;
            }
            if (xml.startsWith("<!--", position)) {
                skipWhitespaceAndComments();
                continue;
            }
            if (xml.charAt(position) == '<') {
                children.add(readElement());
                continue;
            }
            text.append(readText());
        }

        String content = text.toString().strip();
        if (!children.isEmpty()) {
            // An element with children and text is mixed content, which ISO 20022 never uses. The
            // text is dropped rather than silently attached to the wrong place.
            return new XmlElement(name, attributes, null, children);
        }
        return new XmlElement(name, attributes, content, List.of());
    }

    private Map<String, String> readAttributes() {
        Map<String, String> attributes = new LinkedHashMap<>();
        while (true) {
            skipSpaces();
            if (position >= xml.length()) {
                throw new IllegalArgumentException("an unterminated start tag");
            }
            char character = xml.charAt(position);
            if (character == '>' || character == '/') {
                return attributes;
            }
            String name = readName();
            skipSpaces();
            expect('=');
            skipSpaces();

            char quote = xml.charAt(position);
            if (quote != '"' && quote != '\'') {
                throw new IllegalArgumentException(
                        "an attribute value must be quoted, at position " + position);
            }
            position++;
            int end = xml.indexOf(quote, position);
            if (end < 0) {
                throw new IllegalArgumentException("an unterminated attribute value");
            }
            attributes.put(name, unescape(xml.substring(position, end)));
            position = end + 1;

            // A namespace declaration is kept as an attribute; the prefix on names is dropped.
            if (name.equals("xmlns") || name.startsWith("xmlns:")) {
                continue;
            }
        }
    }

    private String readName() {
        int start = position;
        while (position < xml.length()) {
            char character = xml.charAt(position);
            boolean partOfName = Character.isLetterOrDigit(character)
                    || character == '_' || character == '-' || character == '.' || character == ':';
            if (!partOfName) {
                break;
            }
            position++;
        }
        if (position == start) {
            throw new IllegalArgumentException("an element or attribute name was expected at "
                    + start);
        }
        String name = xml.substring(start, position);
        int colon = name.lastIndexOf(':');
        // The prefix is dropped: one payload namespace, and the prefix the sender chose is not
        // something every lookup should have to guess at.
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private String readText() {
        int start = position;
        while (position < xml.length() && xml.charAt(position) != '<') {
            position++;
        }
        return unescape(xml.substring(start, position));
    }

    private void skipSpaces() {
        while (position < xml.length() && Character.isWhitespace(xml.charAt(position))) {
            position++;
        }
    }

    private void expect(char character) {
        if (position >= xml.length() || xml.charAt(position) != character) {
            throw new IllegalArgumentException("'" + character + "' was expected at position "
                    + position + (position < xml.length()
                            ? " and '" + xml.charAt(position) + "' was found" : ", at the end"));
        }
        position++;
    }

    /**
     * Resolves the five entities XML defines, and refuses every other reference.
     *
     * <p>Refusing rather than passing through: an unresolved {@code &something;} in a payment file
     * means either a corrupt message or an attempt to have this process resolve something, and
     * neither should be carried silently into a beneficiary name.
     */
    static String unescape(String value) {
        if (value.indexOf('&') < 0) {
            return value;
        }
        StringBuilder out = new StringBuilder(value.length());
        int position = 0;

        while (position < value.length()) {
            char character = value.charAt(position);
            if (character != '&') {
                out.append(character);
                position++;
                continue;
            }
            int semicolon = value.indexOf(';', position);
            if (semicolon < 0) {
                throw new IllegalArgumentException("an unterminated entity reference in: " + value);
            }
            String entity = value.substring(position + 1, semicolon);
            switch (entity) {
                case "amp" -> out.append('&');
                case "lt" -> out.append('<');
                case "gt" -> out.append('>');
                case "quot" -> out.append('"');
                case "apos" -> out.append('\'');
                default -> {
                    if (entity.startsWith("#")) {
                        out.appendCodePoint(entity.startsWith("#x")
                                ? Integer.parseInt(entity.substring(2), 16)
                                : Integer.parseInt(entity.substring(1)));
                    } else {
                        throw new IllegalArgumentException(
                                "the entity &" + entity + "; is not one of the five XML defines,"
                                        + " and this parser resolves no others");
                    }
                }
            }
            position = semicolon + 1;
        }
        return out.toString();
    }
}
