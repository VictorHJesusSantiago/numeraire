package com.numeraire.pix;

import com.numeraire.common.money.Money;
import java.util.Optional;

/**
 * What was read out of a BR Code payload.
 *
 * <p>Separate from {@link BrCode} because the two are not the same thing. A code being built is
 * assembled from values the merchant supplies and is guaranteed to be well formed; a code being
 * read came off a camera and may carry a key this system does not recognise, a merchant name that
 * was truncated, or an amount of zero. Making the parsed form its own type keeps those optional
 * and unvalidated fields out of the builder.
 */
public record ParsedBrCode(
        PixKey key,
        String url,
        Money amount,
        String merchantName,
        String merchantCity,
        String txid,
        String description,
        boolean singleUse) {

    public Optional<PixKey> pixKey() {
        return Optional.ofNullable(key);
    }

    public Optional<String> dynamicUrl() {
        return Optional.ofNullable(url);
    }

    /** Empty when the payer is expected to type the amount. */
    public Optional<Money> statedAmount() {
        return Optional.ofNullable(amount);
    }

    public Optional<String> statedDescription() {
        return Optional.ofNullable(description);
    }

    /** A dynamic code has to be resolved over the network before it can be paid. */
    public boolean isDynamic() {
        return url != null;
    }

    /** Whether the payer must supply the amount themselves. */
    public boolean requiresPayerToEnterAmount() {
        return amount == null && url == null;
    }

    @Override
    public String toString() {
        return "BR Code to " + (key == null ? url : key.display())
                + (amount == null ? ", amount open" : " for " + amount)
                + " (" + merchantName + ", " + merchantCity + ")";
    }
}
