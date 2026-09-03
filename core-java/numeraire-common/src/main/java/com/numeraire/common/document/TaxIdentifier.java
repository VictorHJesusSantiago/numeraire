package com.numeraire.common.document;

/**
 * A government-issued identifier for a party: CPF, CNPJ, SSN, NIF, VAT number.
 *
 * <p>The interface exists because onboarding, sanctions screening and regulatory reporting all need
 * to hold "the thing that identifies this customer to a tax authority" without knowing which
 * country's scheme it belongs to. What they must not do is compare across schemes -- the same
 * digits can be a valid identifier in two countries -- so {@link #country()} is part of identity
 * everywhere it is used as a key.
 */
public interface TaxIdentifier {

    /** Digits or characters only, with no punctuation. The form that is stored and compared. */
    String value();

    /** The ISO 3166-1 alpha-2 country whose authority issued it. */
    String country();

    /** The scheme: CPF, CNPJ, SSN, NIF. */
    String kind();

    /** The punctuated form a person recognises. */
    String formatted();

    /** The redacted form for logs, statements and support screens. */
    String masked();

    /** Whether this identifies a company rather than a person. */
    default boolean isEntity() {
        return false;
    }
}
