package com.numeraire.compliance;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * An entry on a sanctions list: a name, the aliases it is also known by, and who listed it.
 *
 * <p>The aliases are not an optional extra. A sanctions list carries them precisely because the
 * subject is known by several spellings and several names, and screening only the primary name
 * misses the alias a payment was deliberately written under. Each alias is screened as if it were
 * a separate entry.
 *
 * <p>The date of birth is here because it is the main tool for clearing a false positive. A common
 * name matches many customers, and the reviewer's first question is whether the dates agree -- so
 * an entry without one produces alerts that cannot be cleared quickly and a queue that grows.
 */
public record SanctionedParty(
        String id,
        String programme,
        String primaryName,
        List<String> aliases,
        LocalDate dateOfBirth,
        String country,
        PartyKind kind) {

    public enum PartyKind {
        INDIVIDUAL, ENTITY, VESSEL, AIRCRAFT
    }

    public SanctionedParty {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(programme, "programme");
        Objects.requireNonNull(primaryName, "primaryName");
        Objects.requireNonNull(kind, "kind");
        aliases = List.copyOf(aliases == null ? List.of() : aliases);
    }

    public static SanctionedParty individual(
            String id, String programme, String name, String... aliases) {
        return new SanctionedParty(id, programme, name, List.of(aliases), null, null,
                PartyKind.INDIVIDUAL);
    }

    public static SanctionedParty entity(
            String id, String programme, String name, String... aliases) {
        return new SanctionedParty(id, programme, name, List.of(aliases), null, null,
                PartyKind.ENTITY);
    }

    /** Every name this party is screened under: the primary one and each alias. */
    public List<String> allNames() {
        List<String> names = new java.util.ArrayList<>();
        names.add(primaryName);
        names.addAll(aliases);
        return names;
    }

    @Override
    public String toString() {
        return id + " " + primaryName + " (" + programme + ")";
    }
}
