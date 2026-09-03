package com.numeraire.iso20022.xml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An XML element: a name, attributes, and either text or children.
 *
 * <p>Written here rather than taken from the JDK's parsers, for one reason that matters and one
 * that does not. The one that does not is the no-dependency rule, since the JDK's XML support is
 * not a dependency. The one that does is that a general parser accepts things an ISO 20022 message
 * must never contain: a document type declaration, an external entity, an entity that expands into
 * a gigabyte. Configuring those off is possible, is easy to forget, and the failure is a payment
 * system that reads a file off the network and follows a URL it finds inside it.
 *
 * <p>This reads elements, attributes and text. It has no notion of a DTD, an entity or a processing
 * instruction, so it cannot be talked into resolving one.
 */
public record XmlElement(
        String name, Map<String, String> attributes, String text, List<XmlElement> children) {

    public XmlElement {
        Objects.requireNonNull(name, "name");
        attributes = Map.copyOf(attributes);
        children = List.copyOf(children);
    }

    /** An element with text content. */
    public static XmlElement of(String name, String text) {
        return new XmlElement(name, Map.of(), text, List.of());
    }

    /** An element with text content and one attribute -- an amount with its currency. */
    public static XmlElement of(String name, String text, String attribute, String value) {
        return new XmlElement(name, Map.of(attribute, value), text, List.of());
    }

    /** An element containing other elements. */
    public static XmlElement parent(String name, XmlElement... children) {
        List<XmlElement> present = new ArrayList<>();
        for (XmlElement child : children) {
            if (child != null) {
                present.add(child);
            }
        }
        return new XmlElement(name, Map.of(), null, present);
    }

    public static XmlElement parent(String name, List<XmlElement> children) {
        return new XmlElement(name, Map.of(), null, children);
    }

    public boolean hasText() {
        return text != null;
    }

    public Optional<String> attribute(String name) {
        return Optional.ofNullable(attributes.get(name));
    }

    /** The first child with that name. */
    public Optional<XmlElement> child(String name) {
        for (XmlElement child : children) {
            if (child.name.equals(name)) {
                return Optional.of(child);
            }
        }
        return Optional.empty();
    }

    public List<XmlElement> childrenNamed(String name) {
        List<XmlElement> matching = new ArrayList<>();
        for (XmlElement child : children) {
            if (child.name.equals(name)) {
                matching.add(child);
            }
        }
        return matching;
    }

    /**
     * Follows a path of element names: {@code path("CdtTrfTxInf", "IntrBkSttlmAmt")}.
     *
     * <p>ISO 20022 messages nest ten levels deep in ordinary use, and chained {@code child(...)}
     * calls with an {@code orElseThrow} at each step say nothing useful when one is missing.
     */
    public Optional<XmlElement> path(String... names) {
        XmlElement current = this;
        for (String name : names) {
            Optional<XmlElement> next = current.child(name);
            if (next.isEmpty()) {
                return Optional.empty();
            }
            current = next.get();
        }
        return Optional.of(current);
    }

    /** The text at a path, if the whole path exists and the element carries text. */
    public Optional<String> textAt(String... names) {
        return path(names).filter(XmlElement::hasText).map(XmlElement::text);
    }

    /** @throws IllegalArgumentException naming the path that was not found. */
    public String requireTextAt(String... names) {
        return textAt(names).orElseThrow(() -> new IllegalArgumentException(
                "the element " + String.join("/", names) + " is missing from " + name));
    }

    /** Renders the element and everything under it, indented. */
    public String render() {
        StringBuilder text = new StringBuilder();
        render(text, 0);
        return text.toString();
    }

    private void render(StringBuilder out, int depth) {
        String indent = "  ".repeat(depth);
        out.append(indent).append('<').append(name);
        for (Map.Entry<String, String> attribute : attributes.entrySet()) {
            out.append(' ').append(attribute.getKey()).append("=\"")
                    .append(escape(attribute.getValue())).append('"');
        }

        if (this.text == null && children.isEmpty()) {
            out.append("/>\n");
            return;
        }
        out.append('>');

        if (this.text != null) {
            out.append(escape(this.text)).append("</").append(name).append(">\n");
            return;
        }

        out.append('\n');
        for (XmlElement child : children) {
            child.render(out, depth + 1);
        }
        out.append(indent).append("</").append(name).append(">\n");
    }

    /**
     * Escapes the five characters XML reserves.
     *
     * <p>Ampersand first. Escaping it after the others turns the ampersand of {@code &lt;} into
     * {@code &amp;lt;}, and a beneficiary called "Smith &amp; Sons" comes out as literal markup on
     * the other side.
     */
    static String escape(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    @Override
    public String toString() {
        return "<" + name + (text != null ? ">" + text : " " + children.size() + " children");
    }
}
