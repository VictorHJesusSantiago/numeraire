package com.numeraire.app;

import com.numeraire.accounts.AccountKind;
import com.numeraire.accounts.AccountStatus;
import com.numeraire.accounts.BankAccount;
import com.numeraire.accounts.BranchAccountNumber;
import com.numeraire.accounts.DebitDecision;
import com.numeraire.accounts.Hold;
import com.numeraire.common.identifier.Ulid;
import com.numeraire.common.money.Currencies;
import com.numeraire.common.money.Money;
import com.numeraire.common.time.Business252;
import com.numeraire.common.time.BusinessCalendar;
import com.numeraire.ledger.AccountCode;
import com.numeraire.ledger.AccountType;
import com.numeraire.ledger.ChartOfAccounts;
import com.numeraire.ledger.EntryId;
import com.numeraire.ledger.JournalEntry;
import com.numeraire.ledger.Ledger;
import com.numeraire.ledger.StatementLine;
import com.numeraire.pix.BrCode;
import com.numeraire.pix.EndToEndId;
import com.numeraire.pix.ParsedBrCode;
import com.numeraire.pix.PixKey;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A day's worth of money moving through the platform, narrated.
 *
 * <p>It exists because a passing test suite proves the parts work and says nothing about whether
 * they fit together. This walks one payment from a QR code to a settled, reconciled ledger entry
 * and prints what happened at each step, including the two places where the system refuses.
 */
public final class Demo {

    private static final String ISPB = "60701190";
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);
    private static final Instant NOW = Instant.parse("2026-03-10T14:32:00Z");

    private final Ledger ledger;
    private final BankAccount payer;
    private final BankAccount merchant;

    public Demo() {
        ChartOfAccounts chart = new ChartOfAccounts()
                .heading("1", "Ativo", AccountType.ASSET, Currencies.BRL)
                .heading("1.1", "Disponibilidades", AccountType.ASSET, Currencies.BRL)
                .account("1.1.reservas", "Reservas no BACEN", AccountType.ASSET, Currencies.BRL)
                .heading("2", "Passivo", AccountType.LIABILITY, Currencies.BRL)
                .heading("2.1", "Depositos a vista", AccountType.LIABILITY, Currencies.BRL)
                .account("2.1.ana", "Ana Ribeiro", AccountType.LIABILITY, Currencies.BRL)
                .account("2.1.padaria", "Padaria Aurora ME", AccountType.LIABILITY, Currencies.BRL)
                .heading("4", "Receitas", AccountType.INCOME, Currencies.BRL)
                .heading("4.1", "Tarifas", AccountType.INCOME, Currencies.BRL)
                .account("4.1.pix", "Tarifas Pix recebedor", AccountType.INCOME, Currencies.BRL);

        this.ledger = new Ledger(chart);
        this.payer = new BankAccount(Ulid.next(),
                BranchAccountNumber.of(ISPB, "0001", "12345678", "9", AccountKind.CURRENT),
                "cus-ana", AccountKind.CURRENT, Currencies.BRL,
                AccountCode.of("2.1.ana"), LocalDate.of(2019, 6, 3));
        this.merchant = new BankAccount(Ulid.next(),
                BranchAccountNumber.of(ISPB, "0001", "87654321", "0", AccountKind.PAYMENT),
                "cus-padaria", AccountKind.PAYMENT, Currencies.BRL,
                AccountCode.of("2.1.padaria"), LocalDate.of(2023, 2, 14));
    }

    public void run() {
        heading("numeraire -- um Pix, do QR Code ao balancete");
        openingBalances();
        theQrCode();
        theAuthorisation();
        theSettlement();
        theRefusals();
        theReturn();
        theBooks();
        theCalendar();
    }

    // ------------------------------------------------------------------ steps

    private void openingBalances() {
        heading("1. saldos de abertura");

        post("dep-ana", "deposito inicial de Ana", "1.1.reservas", "2.1.ana", brl("2500.00"));
        post("dep-padaria", "saldo da padaria", "1.1.reservas", "2.1.padaria", brl("180.00"));

        payer.setOverdraftLimit(brl("500.00"));

        System.out.printf("   %-22s %14s   limite %s%n", "Ana Ribeiro",
                balance(payer), payer.overdraftLimit());
        System.out.printf("   %-22s %14s%n", "Padaria Aurora", balance(merchant));
        System.out.println("   a padaria e conta de pagamento: o saldo nao e deposito e nao pode");
        System.out.println("   receber cheque especial -- setOverdraftLimit recusaria.");
    }

    private ParsedBrCode theQrCode() {
        heading("2. o QR Code da padaria");

        PixKey key = PixKey.cnpj("11.222.333/0001-81");
        BrCode code = BrCode.staticCode(key, "Padaria Aurora", "SAO PAULO")
                .amount(brl("38.50"))
                .txid("PEDIDO4471")
                .description("2 paes na chapa e 1 cafe")
                .singleUse(true)
                .build();

        String payload = code.encode();
        System.out.println("   " + payload);
        System.out.println();

        ParsedBrCode read = BrCode.parse(payload);
        System.out.printf("   lido de volta: %s%n", read);
        System.out.printf("   chave %s -> exibida ao pagador como %s%n",
                key.type(), key.display());
        System.out.printf("   CRC confere; um caractere alterado seria recusado antes de%n"
                + "   qualquer valor ser mostrado a Ana.%n");
        return read;
    }

    private void theAuthorisation() {
        heading("3. autorizacao");

        Money amount = brl("38.50");
        DebitDecision decision = payer.authoriseDebit(amount, balance(payer), NOW);
        System.out.printf("   debitar %s de Ana: %s%n", amount, decision);
    }

    private void theSettlement() {
        heading("4. liquidacao");

        EndToEndId e2e = EndToEndId.of(ISPB, LocalDateTime.of(2026, 3, 10, 14, 32), "a7f3k9m2p1q");
        Money amount = brl("38.50");
        Money fee = brl("0.39");

        JournalEntry entry = JournalEntry.on(TODAY)
                .describedAs("Pix PEDIDO4471 -- Padaria Aurora")
                .reference(e2e.value())
                .debit(AccountCode.of("2.1.ana"), amount, "Pix enviado")
                .credit(AccountCode.of("2.1.padaria"), amount.minus(fee), "Pix recebido")
                .credit(AccountCode.of("4.1.pix"), fee, "tarifa de recebimento")
                .build();
        ledger.post(entry);

        System.out.printf("   %s%n", e2e);
        System.out.printf("   ISPB de origem %s, criado em %s%n",
                e2e.originatingIspb(), e2e.createdMinute());
        System.out.printf("   lancamento %s, %d partidas, fecha em zero%n",
                entry.id(), entry.postings().size());
        System.out.printf("   Ana %s   Padaria %s   tarifa %s%n",
                balance(payer), balance(merchant), fee);

        System.out.println();
        System.out.println("   a mesma mensagem reentregue apos um timeout:");
        JournalEntry again = ledger.postOnce(JournalEntry.on(TODAY)
                .describedAs("Pix PEDIDO4471 -- reentrega")
                .reference(e2e.value())
                .debit(AccountCode.of("2.1.ana"), amount)
                .credit(AccountCode.of("2.1.padaria"), amount.minus(fee))
                .credit(AccountCode.of("4.1.pix"), fee)
                .build());
        System.out.printf("   devolveu %s -- o mesmo lancamento, nada se moveu de novo%n", again.id());
        System.out.printf("   Ana continua com %s%n", balance(payer));
    }

    private void theRefusals() {
        heading("5. onde o sistema recusa");

        payer.place(Hold.cardAuthorisation(brl("2000.00"), "AUTH-HOTEL-88", NOW));
        System.out.printf("   um hotel bloqueia %s no cartao de Ana%n", brl("2000.00"));
        System.out.printf("   saldo %s, disponivel %s%n",
                balance(payer), payer.availableBalance(balance(payer), NOW));

        // 1.200 cabe no saldo mais o limite e nao cabe no disponivel: e exatamente o caso em que
        // o dinheiro existe e esta comprometido, que e o que o cliente percebe como injusto.
        DebitDecision held = payer.authoriseDebit(brl("1200.00"), balance(payer), NOW);
        System.out.printf("   Pix de %s: %s%n", brl("1200.00"), held);
        System.out.printf("      codigo %s ao terminal, mensagem \"%s\" a Ana%n",
                held.responseCode(), held.declineReason().orElseThrow().customerMessage());

        DebitDecision absent = payer.authoriseDebit(brl("9000.00"), balance(payer), NOW);
        System.out.printf("   Pix de %s: %s%n", brl("9000.00"), absent);
        System.out.println("      o mesmo 51 no trilho, motivo interno diferente");

        merchant.setStatus(AccountStatus.DEBIT_BLOCKED);
        System.out.println();
        System.out.println("   a padaria entra em bloqueio judicial de debito:");
        System.out.printf("      debitos permitidos: %s   creditos permitidos: %s%n",
                merchant.status().debitsAllowed(), merchant.status().creditsAllowed());
        System.out.println("      o salario que ela recebe amanha entra; o que ela paga, nao");
        merchant.setStatus(AccountStatus.ACTIVE);
    }

    private void theReturn() {
        heading("6. devolucao");

        EntryId original = ledger.entries().get(2).id();
        JournalEntry reversal = ledger.reverse(original, TODAY, "MED: devolucao solicitada por Ana");

        System.out.printf("   estorno %s de %s%n", reversal.id(), original);
        System.out.printf("   referencia derivada: %s%n", reversal.reference().orElseThrow());
        System.out.println("   o original continua no livro -- nada foi apagado");
        System.out.printf("   Ana %s   Padaria %s%n", balance(payer), balance(merchant));

        try {
            ledger.reverse(original, TODAY, "segunda tentativa");
        } catch (RuntimeException refused) {
            System.out.printf("   estornar de novo: %s%n", refused.getMessage());
        }
    }

    private void theBooks() {
        heading("7. o extrato de Ana");
        for (StatementLine line : ledger.statement(
                AccountCode.of("2.1.ana"), TODAY.minusDays(1), TODAY.plusDays(1))) {
            System.out.printf("   %s  %s %10s   saldo %12s   %s%n",
                    line.date(), line.side().code(),
                    line.amount().toDecimal().toPlainString(),
                    line.runningBalance().toDecimal().toPlainString(),
                    line.description());
        }

        heading("8. o balancete");
        System.out.print(indent(ledger.trialBalance().render(Currencies.BRL)));
        ledger.trialBalance().requireBalanced();
        System.out.println("   debitos = creditos, verificado.");
    }

    private void theCalendar() {
        heading("9. o calendario, que decide quando o dinheiro conta");

        BusinessCalendar brazil = BusinessCalendar.brazil(2025, 2026);
        LocalDate carnival = LocalDate.of(2026, 2, 17);
        System.out.printf("   %s e Carnaval: dia util? %s%n", carnival, brazil.isBusinessDay(carnival));
        System.out.printf("   um TED enviado na sexta anterior liquida em %s%n",
                brazil.nextBusinessDay(LocalDate.of(2026, 2, 13)));

        Business252 convention = Business252.brazil(2024, 2027);
        System.out.printf("   BUS/252: 2024 teve %d dias uteis, 2025 teve %d, 2026 tem %d%n",
                convention.days(LocalDate.of(2024, 1, 1), LocalDate.of(2025, 1, 1)),
                convention.days(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)),
                convention.days(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)));
        System.out.println("   o divisor 252 e convencao, nao contagem -- por isso um ano");
        System.out.println("   nao rende exatamente a taxa contratada.");
        System.out.println();
    }

    // ------------------------------------------------------------------ helpers

    private void post(String reference, String description, String debit, String credit, Money amount) {
        ledger.post(JournalEntry.on(TODAY)
                .describedAs(description)
                .reference(reference)
                .debit(AccountCode.of(debit), amount)
                .credit(AccountCode.of(credit), amount)
                .build());
    }

    private Money balance(BankAccount account) {
        return ledger.balanceOf(account.ledgerAccount()).signed();
    }

    private static Money brl(String amount) {
        return Money.of(amount, Currencies.BRL);
    }

    private static void heading(String title) {
        System.out.println();
        System.out.println("== " + title + " "
                + "=".repeat(Math.max(0, 74 - title.length())));
    }

    private static String indent(String block) {
        StringBuilder indented = new StringBuilder();
        for (String line : block.split("\n")) {
            indented.append("   ").append(line).append('\n');
        }
        return indented.toString();
    }
}
