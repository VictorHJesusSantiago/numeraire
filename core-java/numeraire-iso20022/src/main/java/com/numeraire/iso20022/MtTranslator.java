package com.numeraire.iso20022;

import com.numeraire.common.money.Money;
import com.numeraire.swift.Mt103;
import com.numeraire.swift.Mt202;
import com.numeraire.swift.Mt940;
import com.numeraire.swift.Mt942;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Translates between MT103 and pacs.008, and reports what could not survive the trip.
 *
 * <p>The two messages carry the same payment and are not the same shape, so translation loses
 * information in one direction and invents structure in the other. During the migration both
 * formats are live at once and payments cross between them, which makes the losses operational
 * rather than theoretical.
 *
 * <p><b>What is lost going from ISO 20022 to MT:</b>
 *
 * <ul>
 *   <li>A creditor name of up to 140 characters has to fit MT field 59, which is four lines of 35 --
 *       and one of those lines is the account number, leaving 105. A long corporate name is
 *       truncated, and the receiving bank may not be able to identify the beneficiary.
 *   <li>Structured remittance information -- an invoice number a machine can reconcile against --
 *       becomes free text in field 70 or is dropped. This is the whole business case for the
 *       migration, and it is exactly what does not survive.
 *   <li>SLEV, the charge bearer meaning "as agreed in the service level", has no MT equivalent and
 *       is mapped to SHA, which is a guess.
 * </ul>
 *
 * <p>The losses are returned rather than logged. A translation that silently truncates a
 * beneficiary name produces a payment that will be returned days later by a bank that could not
 * identify who it was for, and by then nobody remembers that a translation happened.
 */
public final class MtTranslator {

    /** MT field 59 is four lines of 35 characters. */
    private static final int MT_LINE_LENGTH = 35;
    private static final int MT_PARTY_LINES = 4;

    private MtTranslator() {
    }

    /** What a translation produced, and what it could not carry. */
    public record Translation<T>(T message, List<String> losses) {

        public Translation {
            losses = List.copyOf(losses);
        }

        public boolean isLossless() {
            return losses.isEmpty();
        }

        /** @throws IllegalStateException if anything was lost. For callers that cannot accept it. */
        public T requireLossless() {
            if (!losses.isEmpty()) {
                throw new IllegalStateException(
                        "the translation lost information: " + String.join("; ", losses));
            }
            return message;
        }
    }

    // ------------------------------------------------------------------ MT to ISO

    /**
     * MT103 to pacs.008.
     *
     * <p>This direction loses nothing, because every MT field has somewhere to go and the ISO
     * fields are longer. What it cannot do is invent the structure the ISO message is capable of:
     * the beneficiary's name and address arrive as one blob of free text and stay that way, so the
     * result is a valid pacs.008 that carries none of the machine-readable structure that is the
     * point of the format.
     */
    public static Translation<Pacs008> toPacs008(Mt103 mt103) {
        Objects.requireNonNull(mt103, "mt103");
        List<String> losses = new ArrayList<>();

        String beneficiary = mt103.beneficiary();
        String account = null;
        String name = beneficiary;

        // Field 59 puts the account on the first line, prefixed with a slash.
        List<String> lines = beneficiary.lines().toList();
        if (!lines.isEmpty() && lines.get(0).startsWith("/")) {
            account = lines.get(0).substring(1).trim();
            name = String.join(" ", lines.subList(1, lines.size())).trim();
        }
        if (name.isEmpty()) {
            name = "UNKNOWN";
            losses.add("field 59 carried an account but no name");
        }

        String debtorName = mt103.orderingCustomer().map(details -> {
            List<String> parts = details.lines().toList();
            return parts.size() > 1 ? parts.get(1).trim() : parts.get(0).trim();
        }).orElse(null);

        losses.add("the beneficiary's name and address arrive as free text and cannot be given the "
                + "structure a pacs.008 is capable of");

        Pacs008 pacs = Pacs008.builder()
                .messageId(mt103.reference())
                .endToEndId(mt103.reference())
                .instructionId(mt103.reference())
                .amount(mt103.amount())
                .settlementDate(mt103.valueDate())
                .debtor(debtorName, null, null)
                .creditor(name, account, mt103.beneficiaryBank().orElse(null))
                .remittanceInformation(mt103.remittanceInformation().orElse(null))
                .chargeBearer(switch (mt103.charges()) {
                    case OUR -> Pacs008.ChargeBearer.DEBT;
                    case BEN -> Pacs008.ChargeBearer.CRED;
                    case SHA -> Pacs008.ChargeBearer.SHAR;
                })
                .build();

        return new Translation<>(pacs, losses);
    }

    // ------------------------------------------------------------------ ISO to MT

    /**
     * pacs.008 to MT103, reporting everything that would not fit.
     *
     * <p>This is the direction that hurts, and the losses are the point of the return value.
     */
    public static Translation<Mt103> toMt103(Pacs008 pacs, String senderBic, String receiverBic) {
        Objects.requireNonNull(pacs, "pacs");
        List<String> losses = new ArrayList<>();

        // Field 59: the account takes one of the four lines, leaving three for the name.
        int availableLines = pacs.creditorAccount() == null ? MT_PARTY_LINES : MT_PARTY_LINES - 1;
        int availableCharacters = availableLines * MT_LINE_LENGTH;

        String creditorName = pacs.creditorName();
        if (creditorName.length() > availableCharacters) {
            losses.add("the creditor's name is " + creditorName.length()
                    + " characters and MT field 59 holds " + availableCharacters
                    + " once the account line is taken; it was truncated, and the receiving bank"
                    + " may not be able to identify the beneficiary");
            creditorName = creditorName.substring(0, availableCharacters);
        }

        StringBuilder beneficiary = new StringBuilder();
        if (pacs.creditorAccount() != null) {
            beneficiary.append('/').append(pacs.creditorAccount()).append('\n');
        }
        beneficiary.append(wrap(creditorName, MT_LINE_LENGTH, availableLines));

        // Field 20 holds sixteen characters and the ISO identifiers hold thirty-five.
        String reference = pacs.endToEndId();
        if (reference.length() > 16) {
            losses.add("the end-to-end identifier is " + reference.length()
                    + " characters and MT field 20 holds 16; the payment loses the reference the"
                    + " two banks would have used to talk about it");
            reference = reference.substring(0, 16);
        }
        reference = reference.replace("/", "-");

        String remittance = pacs.remittanceInformation();
        if (remittance != null && remittance.length() > MT_LINE_LENGTH * MT_PARTY_LINES) {
            losses.add("the remittance information is " + remittance.length()
                    + " characters and MT field 70 holds " + MT_LINE_LENGTH * MT_PARTY_LINES);
            remittance = remittance.substring(0, MT_LINE_LENGTH * MT_PARTY_LINES);
        }

        Mt103.Charges charges = switch (pacs.chargeBearer()) {
            case DEBT -> Mt103.Charges.OUR;
            case CRED -> Mt103.Charges.BEN;
            case SHAR -> Mt103.Charges.SHA;
            case SLEV -> {
                losses.add("the charge bearer SLEV has no MT equivalent and was mapped to SHA,"
                        + " which is a guess about who pays the correspondent fees");
                yield Mt103.Charges.SHA;
            }
        };

        if (pacs.debtorAccount() != null && pacs.debtorName() == null) {
            losses.add("the debtor has an account and no name, which MT field 50K cannot express");
        }

        Mt103.Builder builder = Mt103.builder()
                .from(senderBic)
                .to(receiverBic)
                .reference(reference)
                .valueDate(pacs.settlementDate())
                .amount(pacs.interbankSettlementAmount())
                .beneficiary(beneficiary.toString())
                .charges(charges);

        if (pacs.debtorName() != null) {
            String debtor = pacs.debtorAccount() != null
                    ? "/" + pacs.debtorAccount() + "\n" + pacs.debtorName()
                    : pacs.debtorName();
            builder.orderingCustomer(debtor);
        }
        if (pacs.creditorAgentBic() != null) {
            builder.beneficiaryBank(pacs.creditorAgentBic());
        }
        if (remittance != null) {
            builder.remittanceInformation(remittance);
        }

        return new Translation<>(builder.build(), losses);
    }


    // ------------------------------------------------------------------ pacs.009 and MT202

    /**
     * pacs.009 to MT202, or MT202COV when it carries a cover.
     *
     * <p>The bank-to-bank leg translates far more cleanly than the customer one, for the plain
     * reason that there is less in it: two institutions identified by BIC, an amount, a date. BICs
     * are eleven characters in both formats and do not truncate.
     *
     * <p>What does not survive is the <b>structure of the underlying customers on a cover</b>.
     * MT202COV carries them as free text -- no account, no address, no identifier. A correspondent
     * screening a name against a sanctions list is screening a free-text line that may have been
     * truncated, which is exactly the weakness the ISO message was meant to remove. The truncation
     * is reported because a screening system given a shortened name produces a false negative in
     * silence.
     *
     * <p>The underlying payment's reference does survive: it goes in <b>field 21</b>, which is the
     * only thing tying the funds to the instruction they cover. A cover without it arrives as money
     * the receiving bank cannot match to anything, so this refuses to build one rather than
     * producing a message that will sit in a suspense account.
     */
    public static Translation<Mt202> toMt202(Pacs009 pacs, String senderBic, String receiverBic) {
        Objects.requireNonNull(pacs, "pacs");
        List<String> losses = new ArrayList<>();

        Mt202.Builder builder = Mt202.builder()
                .from(senderBic)
                .to(receiverBic)
                .reference(truncateReference(pacs.endToEndId(), losses))
                .valueDate(pacs.settlementDate())
                .amount(pacs.settlementAmount())
                .beneficiaryInstitution(pacs.creditorAgent());

        if (pacs.debtorAgent() != null) {
            builder.orderingInstitution(pacs.debtorAgent());
        }
        pacs.intermediary().ifPresent(builder::intermediary);

        if (pacs.isCover()) {
            String debtor = truncateForScreening(pacs.underlyingDebtor(), losses, "payer");
            String creditor = truncateForScreening(pacs.underlyingCreditor(), losses, "beneficiary");
            builder.cover(debtor, creditor);

            if (pacs.underlyingEndToEndId() == null) {
                // Field 21 is the only link between the funds and the instruction they cover.
                throw new IllegalArgumentException(
                        "a cover with no underlying end-to-end identifier cannot fill MT202 field "
                                + "21, and a cover without field 21 arrives as money the receiving "
                                + "bank cannot match to anything");
            }
            String related = pacs.underlyingEndToEndId();
            if (related.length() > 16) {
                losses.add("the underlying end-to-end identifier is " + related.length()
                        + " characters and MT field 21 holds 16; the cover still points at its "
                        + "instruction, but by a shortened reference");
                related = related.substring(0, 16);
            }
            builder.relatedReference(related.replace("/", "-"));
        }

        if (pacs.instructionForCreditorAgent() != null) {
            losses.add("the instruction for the creditor agent has no dedicated MT202 field and "
                    + "was dropped");
        }

        return new Translation<>(builder.build(), losses);
    }

    private static String truncateForScreening(String name, List<String> losses, String role) {
        int limit = MT_LINE_LENGTH * MT_PARTY_LINES;
        if (name != null && name.length() > limit) {
            // A screening system given a shortened name produces a false negative in silence.
            losses.add("the underlying " + role + " name is " + name.length()
                    + " characters and MT202COV holds " + limit
                    + "; it was truncated, and a sanctions check against a shortened name fails "
                    + "quietly rather than loudly");
            return name.substring(0, limit);
        }
        return name;
    }

    /**
     * MT202 to pacs.009.
     *
     * <p>A cover in, a cover out. The one judgement this direction has to make is that an MT202
     * carrying its second sequence <i>is</i> a COV -- the header does not distinguish them, the
     * presence of the underlying customers does.
     */
    public static Translation<Pacs009> toPacs009(Mt202 mt202) {
        Objects.requireNonNull(mt202, "mt202");
        List<String> losses = new ArrayList<>();

        Pacs009.Builder builder = Pacs009.builder()
                .endToEndId(mt202.reference())
                .amount(mt202.amount())
                .settlementDate(mt202.valueDate())
                .agents(mt202.orderingInstitution().orElse(null), mt202.beneficiaryInstitution());

        mt202.intermediary().ifPresent(builder::intermediary);

        if (mt202.isCoverPayment()) {
            // Field 21 carried the underlying reference across, so the resulting pacs.009 can
            // still say which customer payment it funds. What it cannot recover is the structure
            // the names had before they became free text.
            builder.covering(mt202.underlyingCustomer().orElse(null),
                    mt202.underlyingBeneficiary().orElse(null), mt202.relatedReference());
            losses.add("the underlying parties come back as free text; the account, address and "
                    + "identifiers a pacs.008 would have carried are not recoverable from the MT");
        }

        return new Translation<>(builder.build(), losses);
    }

    // ------------------------------------------------------------------ statements

    /**
     * camt.053 to MT940.
     *
     * <p>Statements translate better than payments and worse than they look. The balances and the
     * lines map one to one; what does not is the <b>structure inside an entry</b>. An MT940 line
     * has a sixteen-character reference and one free-text field. A camt.053 entry has a reference,
     * a bank transaction code and additional information, and everything past the first two
     * collapses into text -- so a reconciliation engine that was matching on structured fields has
     * nothing left to match on.
     */
    public static Translation<Mt940> toMt940(Camt053 statement, String senderBic,
            String receiverBic) {
        Objects.requireNonNull(statement, "statement");
        List<String> losses = new ArrayList<>();

        Mt940.Builder builder = Mt940.builder()
                .from(senderBic)
                .to(receiverBic)
                .reference(truncateReference(statement.statementId(), losses))
                .account(statement.accountIdentification())
                .opening(statement.openingBalance(), statement.openingDate());

        for (Camt053.Entry entry : statement.entries()) {
            String reference = entry.reference();
            if (reference != null && reference.length() > 16) {
                losses.add("entry reference " + reference + " is " + reference.length()
                        + " characters and an MT940 line holds 16");
                reference = reference.substring(0, 16);
            }
            String code = entry.bankTransactionCode() == null ? "NTRF" : entry.bankTransactionCode();
            // Built as a full line rather than through credit()/debit(), which would set the entry
            // date equal to the value date. A back-valued entry has them apart, and collapsing them
            // erases the back-valuing the camt.053 went to the trouble of stating.
            builder.line(new Mt940.StatementLine(entry.valueDate(), entry.bookingDate(),
                    entry.credit(), entry.amount(), code, reference,
                    entry.additionalInformation()));
        }

        Mt940 mt940 = builder.build();

        // The self-check worth having: the two must agree about the closing balance, and if they
        // do not, the translation dropped or duplicated a movement.
        if (!mt940.closingBalance().equals(statement.closingBalance())) {
            throw new IllegalStateException(
                    "the translated MT940 closes at " + mt940.closingBalance()
                            + " and the camt.053 closes at " + statement.closingBalance()
                            + "; a movement was lost in translation");
        }

        return new Translation<>(mt940, losses);
    }

    /**
     * camt.052 to MT942.
     *
     * <p>What pairs these two is not a field mapping, it is a <b>concept</b>: both are interim and
     * neither can produce a closing balance. What differs is why. An MT942 omits everything below a
     * floor limit -- deliberately partial, and the omission invisible. A camt.052 carries everything
     * it knows and marks the uncertain half as pending.
     *
     * <p>So the translation loses the booked/pending distinction entirely. MT942 has no way to say
     * "this may never happen", and every line arrives looking equally real. That is reported on
     * every translation carrying a pending entry, because a treasury system reading the MT942 will
     * fund against money that has not arrived.
     */
    public static Translation<Mt942> toMt942(Camt052 report, Money floorLimit, String senderBic,
            String receiverBic) {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(floorLimit, "floorLimit");
        List<String> losses = new ArrayList<>();

        Mt942.Builder builder = Mt942.builder()
                .from(senderBic)
                .to(receiverBic)
                .reference(truncateReference(report.reportId(), losses))
                .account(report.account())
                .floorLimit(floorLimit)
                .on(report.businessDate());

        int belowFloor = 0;
        for (Camt052.Entry entry : report.entries()) {
            if (entry.status() == Camt052.Entry.Status.INFORMATION) {
                continue;
            }
            if (entry.amount().isLessThan(floorLimit)) {
                belowFloor++;
                continue;
            }
            String code = entry.bankTransactionCode() == null ? "NTRF" : entry.bankTransactionCode();
            if (entry.credit()) {
                builder.credit(entry.valueDate(), entry.amount(), code, entry.reference());
            } else {
                builder.debit(entry.valueDate(), entry.amount(), code, entry.reference());
            }
        }

        if (!report.pendingEntries().isEmpty()) {
            losses.add("MT942 cannot mark an entry as pending, so " + report.pendingEntries().size()
                    + " provisional movement(s) arrive looking as certain as the booked ones; a "
                    + "treasury system reading this will fund against money that has not arrived");
        }
        if (belowFloor > 0) {
            losses.add(belowFloor + " movement(s) fall below the floor limit of " + floorLimit
                    + " and were omitted, which is what a floor limit does and is invisible to the "
                    + "receiver");
        }

        return new Translation<>(builder.build(), losses);
    }

    private static String truncateReference(String reference, List<String> losses) {
        if (reference == null) {
            return "NONREF";
        }
        if (reference.length() > 16) {
            losses.add("the identifier " + reference + " is " + reference.length()
                    + " characters and MT field 20 holds 16");
            return reference.substring(0, 16).replace("/", "-");
        }
        return reference.replace("/", "-");
    }

    /** Breaks text into lines of at most the given length, keeping at most that many. */
    private static String wrap(String text, int lineLength, int maxLines) {
        List<String> lines = new ArrayList<>();
        int position = 0;
        while (position < text.length() && lines.size() < maxLines) {
            int end = Math.min(position + lineLength, text.length());
            lines.add(text.substring(position, end));
            position = end;
        }
        return String.join("\n", lines);
    }
}
