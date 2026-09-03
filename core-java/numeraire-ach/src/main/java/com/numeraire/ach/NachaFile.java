package com.numeraire.ach;

import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A NACHA file: the fixed-width format every ACH payment in the United States travels in.
 *
 * <p>Records are exactly 94 characters, in a strict nesting:
 *
 * <pre>
 *   1  file header
 *   5    batch header      one per batch, carrying the SEC code
 *   6      entry detail    one per payment
 *   8    batch control     the batch's counts, hash and totals
 *   9  file control        the file's counts, hash and totals
 *   9999...                filler, to a multiple of ten records
 * </pre>
 *
 * <p>Two things in that structure are peculiar to NACHA and both are enforced here.
 *
 * <p><b>The blocking factor is ten.</b> The file must contain a multiple of ten records, padded
 * with lines of ninety-four nines. It is a tape-era requirement that nobody has removed, and a file
 * that is not blocked is rejected by the operator without being read -- so the first a company
 * knows of it is a whole day's payroll not arriving.
 *
 * <p><b>The entry hash is a truncated sum, not a checksum.</b> It adds the first eight digits of
 * every receiving routing number and keeps the low ten digits of the total, discarding any
 * overflow. It catches a corrupted or missing entry and it is not cryptographic; treating it as
 * integrity protection is a misreading, and computing it without the truncation produces a file
 * every operator rejects once the totals grow past ten digits.
 */
public final class NachaFile {

    /** Every record is this long. */
    public static final int RECORD_LENGTH = 94;

    /** The file must be a multiple of this many records. */
    public static final int BLOCKING_FACTOR = 10;

    private final String immediateDestination;
    private final String immediateOrigin;
    private final String destinationName;
    private final String originName;
    private final LocalDate creationDate;
    private final List<Batch> batches;

    private NachaFile(Builder builder) {
        this.immediateDestination = builder.immediateDestination;
        this.immediateOrigin = builder.immediateOrigin;
        this.destinationName = builder.destinationName;
        this.originName = builder.originName;
        this.creationDate = builder.creationDate;
        this.batches = List.copyOf(builder.batches);
    }

    /** One batch: a set of entries sharing a purpose and a Standard Entry Class code. */
    public record Batch(
            SecCode secCode,
            String companyName,
            String companyIdentification,
            String entryDescription,
            LocalDate effectiveDate,
            String originatingRouting,
            List<Entry> entries) {

        public Batch {
            Objects.requireNonNull(secCode, "secCode");
            entries = List.copyOf(entries);
            if (entries.isEmpty()) {
                throw new IllegalArgumentException("a batch with no entries instructs nothing");
            }
        }

        /** The total of the debit entries. */
        public Money totalDebits() {
            Money total = Money.zero(Currencies.USD);
            for (Entry entry : entries) {
                if (entry.isDebit()) {
                    total = total.plus(entry.amount());
                }
            }
            return total;
        }

        public Money totalCredits() {
            Money total = Money.zero(Currencies.USD);
            for (Entry entry : entries) {
                if (!entry.isDebit()) {
                    total = total.plus(entry.amount());
                }
            }
            return total;
        }

        /** The sum of the first eight digits of each receiving routing number, truncated to ten. */
        public long entryHash() {
            long sum = 0;
            for (Entry entry : entries) {
                sum += Long.parseLong(entry.receivingRouting().substring(0, 8));
            }
            return sum % 10_000_000_000L;
        }
    }

    /** One payment. */
    public record Entry(
            int transactionCode,
            String receivingRouting,
            String receivingAccount,
            Money amount,
            String individualIdentification,
            String individualName,
            String traceNumber) {

        public Entry {
            Objects.requireNonNull(receivingRouting, "receivingRouting");
            Objects.requireNonNull(amount, "amount");
            if (receivingRouting.length() != 9) {
                throw new IllegalArgumentException(
                        "a routing number is nine digits: " + receivingRouting);
            }
            if (!amount.currency().equals(Currencies.USD)) {
                throw new IllegalArgumentException("ACH settles in dollars: " + amount);
            }
            if (amount.isNegative()) {
                throw new IllegalArgumentException(
                        "an ACH amount is not negative; the transaction code carries the direction");
            }
        }

        /**
         * Whether this takes money from the receiver.
         *
         * <p>The transaction code carries it: 22 and 32 credit a chequing or savings account, 27
         * and 37 debit one. Reading the amount without the code turns every payroll credit into a
         * collection.
         */
        public boolean isDebit() {
            return transactionCode == 27 || transactionCode == 37
                    || transactionCode == 28 || transactionCode == 38;
        }

        public boolean isSavings() {
            return transactionCode >= 32 && transactionCode <= 38;
        }

        /** A credit to a chequing account: payroll, a supplier payment. */
        public static Entry credit(
                String routing, String account, Money amount, String name, String trace) {
            return new Entry(22, routing, account, amount, "", name, trace);
        }

        /** A debit from a chequing account: a subscription, a utility bill. */
        public static Entry debit(
                String routing, String account, Money amount, String name, String trace) {
            return new Entry(27, routing, account, amount, "", name, trace);
        }
    }

    // ------------------------------------------------------------------ building

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String immediateDestination;
        private String immediateOrigin;
        private String destinationName = "";
        private String originName = "";
        private LocalDate creationDate = LocalDate.now();
        private final List<Batch> batches = new ArrayList<>();

        public Builder destination(String routing, String name) {
            this.immediateDestination = routing;
            this.destinationName = name;
            return this;
        }

        public Builder origin(String routing, String name) {
            this.immediateOrigin = routing;
            this.originName = name;
            return this;
        }

        public Builder creationDate(LocalDate creationDate) {
            this.creationDate = creationDate;
            return this;
        }

        public Builder batch(Batch batch) {
            batches.add(batch);
            return this;
        }

        public NachaFile build() {
            Objects.requireNonNull(immediateDestination, "immediateDestination");
            Objects.requireNonNull(immediateOrigin, "immediateOrigin");
            if (batches.isEmpty()) {
                throw new IllegalArgumentException("a file with no batches instructs nothing");
            }
            return new NachaFile(this);
        }
    }

    // ------------------------------------------------------------------ totals

    public List<Batch> batches() {
        return batches;
    }

    public int entryCount() {
        int count = 0;
        for (Batch batch : batches) {
            count += batch.entries().size();
        }
        return count;
    }

    public Money totalDebits() {
        Money total = Money.zero(Currencies.USD);
        for (Batch batch : batches) {
            total = total.plus(batch.totalDebits());
        }
        return total;
    }

    public Money totalCredits() {
        Money total = Money.zero(Currencies.USD);
        for (Batch batch : batches) {
            total = total.plus(batch.totalCredits());
        }
        return total;
    }

    /** The file's entry hash: the batches' hashes summed and truncated again. */
    public long entryHash() {
        long sum = 0;
        for (Batch batch : batches) {
            sum += batch.entryHash();
        }
        return sum % 10_000_000_000L;
    }

    // ------------------------------------------------------------------ the wire

    /** Renders the whole file, blocked to a multiple of ten records. */
    public List<String> render() {
        List<String> records = new ArrayList<>();
        records.add(fileHeader());

        int batchNumber = 1;
        for (Batch batch : batches) {
            records.add(batchHeader(batch, batchNumber));
            for (Entry entry : batch.entries()) {
                records.add(entryDetail(batch, entry));
            }
            records.add(batchControl(batch, batchNumber));
            batchNumber++;
        }
        records.add(fileControl(records.size() + 1));

        // The blocking factor. A file that is not a multiple of ten records is rejected by the
        // operator without being read, so the first anyone knows is a day's payroll not arriving.
        while (records.size() % BLOCKING_FACTOR != 0) {
            records.add("9".repeat(RECORD_LENGTH));
        }
        return records;
    }

    public String renderAsText() {
        return String.join("\n", render()) + "\n";
    }

    private String fileHeader() {
        return pad("1", 1)
                + pad("01", 2)
                + padLeft(immediateDestination, 10)
                + padLeft(immediateOrigin, 10)
                + yymmdd(creationDate)
                + pad("0000", 4)
                + pad("A", 1)
                + zeros("094", 3)
                + zeros("10", 2)
                + pad("1", 1)
                + pad(destinationName, 23)
                + pad(originName, 23)
                + pad("", 8);
    }

    private String batchHeader(Batch batch, int number) {
        return pad("5", 1)
                + pad(batch.entries().get(0).isDebit() ? "225" : "220", 3)
                + pad(batch.companyName(), 16)
                + pad("", 20)
                + pad(batch.companyIdentification(), 10)
                + pad(batch.secCode().name(), 3)
                + pad(batch.entryDescription(), 10)
                + pad("", 6)
                + yymmdd(batch.effectiveDate())
                + pad("", 3)
                + pad("1", 1)
                + padLeft(batch.originatingRouting().substring(0, 8), 8)
                + String.format("%07d", number);
    }

    private String entryDetail(Batch batch, Entry entry) {
        return pad("6", 1)
                + String.format("%02d", entry.transactionCode())
                + padLeft(entry.receivingRouting(), 9)
                + pad(entry.receivingAccount(), 17)
                + String.format("%010d", entry.amount().minorUnits())
                + pad(entry.individualIdentification(), 15)
                + pad(entry.individualName(), 22)
                + pad("", 2)
                + pad("0", 1)
                + padLeft(entry.traceNumber(), 15);
    }

    private String batchControl(Batch batch, int number) {
        return pad("8", 1)
                + pad(batch.entries().get(0).isDebit() ? "225" : "220", 3)
                + String.format("%06d", batch.entries().size())
                + String.format("%010d", batch.entryHash())
                + String.format("%012d", batch.totalDebits().minorUnits())
                + String.format("%012d", batch.totalCredits().minorUnits())
                + pad(batch.companyIdentification(), 10)
                + pad("", 19)
                + pad("", 6)
                + padLeft(batch.originatingRouting().substring(0, 8), 8)
                + String.format("%07d", number);
    }

    private String fileControl(int recordCount) {
        int blocks = (int) Math.ceil((double) recordCount / BLOCKING_FACTOR);
        return pad("9", 1)
                + String.format("%06d", batches.size())
                + String.format("%06d", blocks)
                + String.format("%08d", entryCount())
                + String.format("%010d", entryHash())
                + String.format("%012d", totalDebits().minorUnits())
                + String.format("%012d", totalCredits().minorUnits())
                + pad("", 39);
    }

    private static String yymmdd(LocalDate date) {
        return String.format("%02d%02d%02d",
                date.getYear() % 100, date.getMonthValue(), date.getDayOfMonth());
    }

    /** Alphanumeric: space-padded on the right. */
    private static String pad(String value, int length) {
        String trimmed = value.length() > length ? value.substring(0, length) : value;
        return trimmed + " ".repeat(length - trimmed.length());
    }

    /** Numeric: zero-padded on the left. */
    private static String padLeft(String value, int length) {
        String trimmed = value.length() > length
                ? value.substring(value.length() - length)
                : value;
        return "0".repeat(length - trimmed.length()) + trimmed;
    }

    private static String zeros(String value, int length) {
        return padLeft(value, length);
    }

    // ------------------------------------------------------------------ verifying

    /**
     * Checks a rendered file the way the ACH operator does.
     *
     * <p>Record length, blocking, and the control totals. Running it before sending is how an
     * originator finds out about a bad file while it can still be fixed.
     */
    public static List<String> verify(List<String> records) {
        List<String> problems = new ArrayList<>();

        for (int i = 0; i < records.size(); i++) {
            if (records.get(i).length() != RECORD_LENGTH) {
                problems.add("record " + (i + 1) + " is " + records.get(i).length()
                        + " characters and must be exactly " + RECORD_LENGTH);
            }
        }
        if (!problems.isEmpty()) {
            return problems;
        }
        if (records.size() % BLOCKING_FACTOR != 0) {
            problems.add("the file has " + records.size() + " records and must be a multiple of "
                    + BLOCKING_FACTOR + "; an unblocked file is rejected without being read");
        }

        long hash = 0;
        long debits = 0;
        long credits = 0;
        int entries = 0;

        for (String record : records) {
            if (record.charAt(0) != '6') {
                continue;
            }
            entries++;
            hash += Long.parseLong(record.substring(3, 11));
            long amount = Long.parseLong(record.substring(29, 39));
            int transactionCode = Integer.parseInt(record.substring(1, 3));
            if (transactionCode == 27 || transactionCode == 37
                    || transactionCode == 28 || transactionCode == 38) {
                debits += amount;
            } else {
                credits += amount;
            }
        }
        hash %= 10_000_000_000L;

        for (String record : records) {
            if (record.charAt(0) != '9' || record.startsWith("9".repeat(10))) {
                continue;
            }
            int declaredEntries = Integer.parseInt(record.substring(13, 21));
            long declaredHash = Long.parseLong(record.substring(21, 31));
            long declaredDebits = Long.parseLong(record.substring(31, 43));
            long declaredCredits = Long.parseLong(record.substring(43, 55));

            if (declaredEntries != entries) {
                problems.add("the file control declares " + declaredEntries
                        + " entries and the file has " + entries);
            }
            if (declaredHash != hash) {
                problems.add("the entry hash is declared as " + declaredHash
                        + " and the entries give " + hash);
            }
            if (declaredDebits != debits) {
                problems.add("the debit total is declared as " + declaredDebits
                        + " and the entries give " + debits);
            }
            if (declaredCredits != credits) {
                problems.add("the credit total is declared as " + declaredCredits
                        + " and the entries give " + credits);
            }
        }
        return problems;
    }

    @Override
    public String toString() {
        return "NachaFile[" + batches.size() + " batches, " + entryCount() + " entries, "
                + totalDebits() + " debits, " + totalCredits() + " credits]";
    }
}
