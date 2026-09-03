package com.numeraire.pix;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A BR Code: the Pix payload that goes into a QR code or a copy-and-paste string.
 *
 * <p>It is the EMV merchant-presented QR format with a Brazilian template inside field 26. The
 * template is identified by the string {@code br.gov.bcb.pix}, which is what tells a reader that
 * this is a Pix code rather than any other EMV QR, and the key and the description sit inside it.
 *
 * <p>Two forms exist. A static code carries the key and optionally an amount, can be printed on a
 * sign and paid any number of times. A dynamic code carries a URL instead, which the payer's app
 * fetches to get an amount, a due date and a transaction identifier that is good once -- that is
 * what a checkout uses, and it is the only form that can be reconciled against a specific order.
 *
 * <p>The payload ends with a CRC over everything before it, including the CRC's own tag and length.
 * That detail is the one every implementation gets wrong at least once: the checksum covers
 * {@code 6304} and then replaces the four characters after it.
 */
public final class BrCode {

    /** The identifier that marks a Pix template inside the EMV merchant account field. */
    public static final String PIX_GUI = "br.gov.bcb.pix";

    private static final String TAG_FORMAT = "00";
    private static final String TAG_INITIATION = "01";
    private static final String TAG_MERCHANT_ACCOUNT = "26";
    private static final String TAG_CATEGORY_CODE = "52";
    private static final String TAG_CURRENCY = "53";
    private static final String TAG_AMOUNT = "54";
    private static final String TAG_COUNTRY = "58";
    private static final String TAG_MERCHANT_NAME = "59";
    private static final String TAG_MERCHANT_CITY = "60";
    private static final String TAG_ADDITIONAL_DATA = "62";
    private static final String TAG_CRC = "63";

    private static final String SUBTAG_GUI = "00";
    private static final String SUBTAG_KEY = "01";
    private static final String SUBTAG_DESCRIPTION = "02";
    private static final String SUBTAG_URL = "25";
    private static final String SUBTAG_TXID = "05";

    private final PixKey key;
    private final String url;
    private final Money amount;
    private final String merchantName;
    private final String merchantCity;
    private final String txid;
    private final String description;
    private final boolean singleUse;
    private final String merchantCategoryCode;

    private BrCode(Builder builder) {
        this.key = builder.key;
        this.url = builder.url;
        this.amount = builder.amount;
        this.merchantName = builder.merchantName;
        this.merchantCity = builder.merchantCity;
        this.txid = builder.txid;
        this.description = builder.description;
        this.singleUse = builder.singleUse;
        this.merchantCategoryCode = builder.merchantCategoryCode;
    }

    // ------------------------------------------------------------------ building

    /** A static code: a key on a sign, payable any number of times. */
    public static Builder staticCode(PixKey key, String merchantName, String merchantCity) {
        return new Builder().key(key).merchant(merchantName, merchantCity);
    }

    /** A dynamic code: the payload carries a URL the payer's app resolves for the details. */
    public static Builder dynamicCode(String url, String merchantName, String merchantCity) {
        return new Builder().url(url).merchant(merchantName, merchantCity);
    }

    public static final class Builder {

        private PixKey key;
        private String url;
        private Money amount;
        private String merchantName = "";
        private String merchantCity = "";
        private String txid = "***";
        private String description;
        private boolean singleUse;
        private String merchantCategoryCode = "0000";

        public Builder key(PixKey key) {
            this.key = key;
            return this;
        }

        public Builder url(String url) {
            Objects.requireNonNull(url, "url");
            // The scheme is stripped: the specification carries the location without it, and a
            // payload including https:// is rejected by some readers and silently truncated by
            // others.
            this.url = url.replaceFirst("^https://", "");
            return this;
        }

        public Builder merchant(String name, String city) {
            this.merchantName = Objects.requireNonNull(name, "name");
            this.merchantCity = Objects.requireNonNull(city, "city");
            return this;
        }

        /** The amount. Omitted entirely for a code where the payer types what they owe. */
        public Builder amount(Money amount) {
            if (amount != null) {
                if (!amount.currency().equals(Currencies.BRL)) {
                    throw new IllegalArgumentException("a BR Code is in reais: " + amount);
                }
                if (!amount.isPositive()) {
                    throw new IllegalArgumentException("a BR Code amount is positive: " + amount);
                }
            }
            this.amount = amount;
            return this;
        }

        /** The transaction identifier, which is what a payment is reconciled against. */
        public Builder txid(String txid) {
            this.txid = Objects.requireNonNull(txid, "txid");
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /** Marks the code as good for one payment only. */
        public Builder singleUse(boolean singleUse) {
            this.singleUse = singleUse;
            return this;
        }

        /** The ISO 18245 merchant category code. */
        public Builder merchantCategoryCode(String code) {
            this.merchantCategoryCode = Objects.requireNonNull(code, "code");
            return this;
        }

        public BrCode build() {
            if (key == null && url == null) {
                throw new IllegalArgumentException("a BR Code carries either a key or a URL");
            }
            if (key != null && url != null) {
                throw new IllegalArgumentException(
                        "a BR Code carries a key or a URL, not both: a reader given both has no "
                                + "defined rule for which one wins");
            }
            return new BrCode(this);
        }
    }

    // ------------------------------------------------------------------ encoding

    /** The full payload, CRC included. This is the string that goes into the QR code. */
    public String encode() {
        List<Tlv> elements = new ArrayList<>();

        elements.add(Tlv.of(TAG_FORMAT, "01"));
        if (singleUse) {
            // 12 means the code may be paid once. Absent, it defaults to 11, which is reusable.
            elements.add(Tlv.of(TAG_INITIATION, "12"));
        }
        elements.add(Tlv.of(TAG_MERCHANT_ACCOUNT, merchantAccountInformation()));
        elements.add(Tlv.of(TAG_CATEGORY_CODE, merchantCategoryCode));
        elements.add(Tlv.of(TAG_CURRENCY, String.valueOf(Currencies.BRL.numericCode())));
        if (amount != null) {
            elements.add(Tlv.of(TAG_AMOUNT, amount.toDecimal().toPlainString()));
        }
        elements.add(Tlv.of(TAG_COUNTRY, "BR"));
        elements.add(Tlv.of(TAG_MERCHANT_NAME, sanitise(merchantName, 25)));
        elements.add(Tlv.of(TAG_MERCHANT_CITY, sanitise(merchantCity, 15)));
        elements.add(Tlv.of(TAG_ADDITIONAL_DATA, Tlv.of(SUBTAG_TXID, sanitise(txid, 25)).encoded()));

        String withoutCrc = Tlv.encodeAll(elements) + TAG_CRC + "04";
        // The checksum covers its own tag and length as well as everything before them.
        return withoutCrc + Crc16.hex(withoutCrc);
    }

    private String merchantAccountInformation() {
        List<Tlv> template = new ArrayList<>();
        template.add(Tlv.of(SUBTAG_GUI, PIX_GUI));
        if (key != null) {
            template.add(Tlv.of(SUBTAG_KEY, key.value()));
            if (description != null && !description.isBlank()) {
                template.add(Tlv.of(SUBTAG_DESCRIPTION, sanitise(description, 72)));
            }
        } else {
            template.add(Tlv.of(SUBTAG_URL, url));
        }
        return Tlv.encodeAll(template);
    }

    /**
     * Strips accents and trims to the field's length.
     *
     * <p>Transliterating rather than dropping: a merchant called {@code Acai} keeps its letters
     * where removing the non-ASCII characters outright would leave {@code Aa}. The length limit is
     * applied after, because it counts characters in the encoded payload.
     */
    static String sanitise(String text, int maxLength) {
        String withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("[^\\p{ASCII}]", "");
        String trimmed = withoutAccents.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    // ------------------------------------------------------------------ parsing

    /**
     * Reads a payload back, checking the CRC first.
     *
     * <p>The checksum is verified before anything is interpreted. A payload that fails it was
     * misread, and showing the payer an amount and a name recovered from corrupted data is worse
     * than showing them nothing.
     */
    public static ParsedBrCode parse(String payload) {
        Objects.requireNonNull(payload, "payload");
        if (payload.length() < 8) {
            throw new IllegalArgumentException("too short to be a BR Code: " + payload);
        }

        int crcTagPosition = payload.lastIndexOf(TAG_CRC + "04");
        if (crcTagPosition < 0 || crcTagPosition != payload.length() - 8) {
            throw new IllegalArgumentException(
                    "a BR Code ends with the CRC element 6304 followed by four hex digits");
        }

        String covered = payload.substring(0, payload.length() - 4);
        String stated = payload.substring(payload.length() - 4);
        String computed = Crc16.hex(covered);
        if (!computed.equalsIgnoreCase(stated)) {
            throw new IllegalArgumentException(
                    "the CRC does not match: the payload says " + stated + " and the content gives "
                            + computed + "; the code was misread");
        }

        Map<String, String> fields = Tlv.parseToMap(payload.substring(0, crcTagPosition));
        Map<String, String> template = new LinkedHashMap<>();
        if (fields.containsKey(TAG_MERCHANT_ACCOUNT)) {
            template = Tlv.parseToMap(fields.get(TAG_MERCHANT_ACCOUNT));
        }
        Map<String, String> additional = new LinkedHashMap<>();
        if (fields.containsKey(TAG_ADDITIONAL_DATA)) {
            additional = Tlv.parseToMap(fields.get(TAG_ADDITIONAL_DATA));
        }

        if (!PIX_GUI.equalsIgnoreCase(template.get(SUBTAG_GUI))) {
            throw new IllegalArgumentException(
                    "an EMV QR code that is not a Pix payload: the template identifier is "
                            + template.get(SUBTAG_GUI));
        }

        Money amount = null;
        if (fields.containsKey(TAG_AMOUNT)) {
            amount = Money.of(fields.get(TAG_AMOUNT), Currencies.BRL);
        }

        return new ParsedBrCode(
                Optional.ofNullable(template.get(SUBTAG_KEY)).map(PixKey::parse).orElse(null),
                template.get(SUBTAG_URL),
                amount,
                fields.getOrDefault(TAG_MERCHANT_NAME, ""),
                fields.getOrDefault(TAG_MERCHANT_CITY, ""),
                additional.getOrDefault(SUBTAG_TXID, "***"),
                template.get(SUBTAG_DESCRIPTION),
                "12".equals(fields.get(TAG_INITIATION)));
    }

    /** Whether a payload is a well-formed Pix code, without throwing. */
    public static boolean isValid(String payload) {
        try {
            parse(payload);
            return true;
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    // ------------------------------------------------------------------ inspection

    public Optional<PixKey> key() {
        return Optional.ofNullable(key);
    }

    public Optional<String> url() {
        return Optional.ofNullable(url);
    }

    public Optional<Money> amount() {
        return Optional.ofNullable(amount);
    }

    public String txid() {
        return txid;
    }

    public boolean isDynamic() {
        return url != null;
    }

    public boolean isSingleUse() {
        return singleUse;
    }

    @Override
    public String toString() {
        return encode();
    }
}
