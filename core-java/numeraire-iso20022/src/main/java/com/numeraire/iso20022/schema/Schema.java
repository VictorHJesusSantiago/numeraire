package com.numeraire.iso20022.schema;

import com.numeraire.iso20022.xml.XmlElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The constraints an ISO 20022 schema states, expressed here and checked.
 *
 * <p>This is not an XSD parser and does not claim to be. It is the constraint set the published
 * schema declares, written out so a message can be checked against it before it is sent — and the
 * distinction matters, because the alternative is discovering a violation when the counterparty
 * rejects the file.
 *
 * <p>What a schema actually constrains, and what this checks:
 *
 * <ul>
 *   <li><b>Presence and cardinality.</b> A required element that is absent, or a repeating one
 *       outside its bounds. `[1..1]`, `[0..1]`, `[1..n]` in the message definition.
 *   <li><b>Length.</b> `Max35Text` is thirty-five characters and a thirty-six character reference
 *       is rejected by the receiver, not truncated by it.
 *   <li><b>Pattern.</b> A BIC is four letters, two letters, two alphanumerics and an optional three
 *       — and an eight-character string that happens to be the right length is not a BIC.
 *   <li><b>Enumeration.</b> A charge bearer is one of four values. A fifth is not an extension
 *       point; it is a rejection.
 * </ul>
 *
 * <p><b>Checking before sending is the whole value.</b> A message that violates the schema is
 * rejected by the counterparty hours later, with a technical error that names an element rather
 * than a payment — and the operator on the receiving end of that error has to work backwards from
 * an XPath to a customer.
 */
public final class Schema {

    private final String name;
    private final List<Rule> rules = new ArrayList<>();

    public Schema(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    /** One constraint on one path. */
    private sealed interface Rule {

        String path();

        List<String> check(XmlElement document);
    }

    private record Required(String path) implements Rule {
        @Override
        public List<String> check(XmlElement document) {
            return document.path(path.split("/")).isEmpty()
                    ? List.of(path + " is required and is absent")
                    : List.of();
        }
    }

    private record MaxLength(String path, int limit) implements Rule {
        @Override
        public List<String> check(XmlElement document) {
            return document.textAt(path.split("/"))
                    .filter(value -> value.length() > limit)
                    .map(value -> List.of(path + " holds " + limit + " characters and this is "
                            + value.length() + "; the receiver rejects it rather than truncating"))
                    .orElse(List.of());
        }
    }

    private record Matches(String path, Pattern pattern, String description) implements Rule {
        @Override
        public List<String> check(XmlElement document) {
            return document.textAt(path.split("/"))
                    .filter(value -> !pattern.matcher(value).matches())
                    .map(value -> List.of(path + " must be " + description + " and is '"
                            + value + "'"))
                    .orElse(List.of());
        }
    }

    private record OneOf(String path, List<String> allowed) implements Rule {
        @Override
        public List<String> check(XmlElement document) {
            return document.textAt(path.split("/"))
                    .filter(value -> !allowed.contains(value))
                    .map(value -> List.of(path + " is one of " + allowed + " and is '" + value
                            + "'; a fifth value is not an extension point, it is a rejection"))
                    .orElse(List.of());
        }
    }

    private record Cardinality(String parentPath, String child, int min, int max) implements Rule {
        @Override
        public String path() {
            return parentPath + "/" + child;
        }

        @Override
        public List<String> check(XmlElement document) {
            XmlElement parent = parentPath.isEmpty()
                    ? document
                    : document.path(parentPath.split("/")).orElse(null);
            if (parent == null) {
                return min > 0 ? List.of(path() + " is required and its parent is absent") : List.of();
            }
            int count = parent.childrenNamed(child).size();
            if (count < min || count > max) {
                return List.of(path() + " occurs " + count + " times and the schema allows "
                        + min + " to " + max);
            }
            return List.of();
        }
    }

    private record AttributeRequired(String path, String attribute) implements Rule {
        @Override
        public List<String> check(XmlElement document) {
            return document.path(path.split("/"))
                    .filter(element -> element.attribute(attribute).isEmpty())
                    .map(element -> List.of(path + " must carry the " + attribute + " attribute"))
                    .orElse(List.of());
        }
    }

    public Schema required(String path) {
        rules.add(new Required(path));
        return this;
    }

    /** A `MaxNText` constraint. */
    public Schema maxLength(String path, int limit) {
        rules.add(new MaxLength(path, limit));
        return this;
    }

    public Schema matches(String path, String regex, String description) {
        rules.add(new Matches(path, Pattern.compile(regex), description));
        return this;
    }

    public Schema oneOf(String path, String... allowed) {
        rules.add(new OneOf(path, List.of(allowed)));
        return this;
    }

    public Schema occurs(String parentPath, String child, int min, int max) {
        rules.add(new Cardinality(parentPath, child, min, max));
        return this;
    }

    public Schema attributeRequired(String path, String attribute) {
        rules.add(new AttributeRequired(path, attribute));
        return this;
    }

    /**
     * Every violation, not the first.
     *
     * <p>An operator fixing one and resubmitting into the next is two rejections and two days. The
     * whole set is what makes a single correction possible.
     */
    public List<String> validate(XmlElement document) {
        List<String> violations = new ArrayList<>();
        for (Rule rule : rules) {
            violations.addAll(rule.check(document));
        }
        return violations;
    }

    public boolean isValid(XmlElement document) {
        return validate(document).isEmpty();
    }

    /** @throws SchemaViolation listing every violation. */
    public void require(XmlElement document) {
        List<String> violations = validate(document);
        if (!violations.isEmpty()) {
            throw new SchemaViolation(name, violations);
        }
    }

    public String name() {
        return name;
    }

    public int ruleCount() {
        return rules.size();
    }

    /** Thrown when a message does not satisfy its schema. */
    public static final class SchemaViolation extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final List<String> violations;

        public SchemaViolation(String schema, List<String> violations) {
            super(schema + ": " + String.join("; ", violations));
            this.violations = List.copyOf(violations);
        }

        public List<String> violations() {
            return violations;
        }
    }

    /** The registry of schemas this platform can check against. */
    public static final class Registry {

        private static final Map<String, Schema> SCHEMAS = new LinkedHashMap<>();

        static {
            SCHEMAS.put("pacs.008", Schemas.pacs008());
            SCHEMAS.put("pacs.002", Schemas.pacs002());
            SCHEMAS.put("pacs.004", Schemas.pacs004());
            SCHEMAS.put("camt.053", Schemas.camt053());
            SCHEMAS.put("camt.054", Schemas.camt054());
            SCHEMAS.put("camt.052", Schemas.camt052());
            SCHEMAS.put("camt.056", Schemas.camt056());
            SCHEMAS.put("camt.029", Schemas.camt029());
            SCHEMAS.put("pain.001", Schemas.pain001());
        }

        private Registry() {
        }

        public static Schema forMessage(String type) {
            Schema schema = SCHEMAS.get(type);
            if (schema == null) {
                throw new IllegalArgumentException("no schema registered for " + type);
            }
            return schema;
        }

        public static java.util.Set<String> known() {
            return java.util.Set.copyOf(SCHEMAS.keySet());
        }
    }
}
