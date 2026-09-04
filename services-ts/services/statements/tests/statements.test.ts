import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  escapeSgml,
  formatAmount as formatOfxAmount,
  formatDate,
  impliedClosingBalance,
  OfxError,
  writeOfx,
  type OfxStatement,
  type OfxTransaction,
} from "../src/ofx.ts";
import {
  BRAZILIAN_EXCEL,
  escapeField,
  formatAmount as formatCsvAmount,
  parseCsv,
  RFC_4180,
  writeCsv,
  type StatementRow,
} from "../src/csv.ts";

const GENERATED = new Date("2026-03-11T09:00:00Z");

function statement(transactions: OfxTransaction[]): OfxStatement {
  return {
    account: {
      bankId: "60701190",
      accountId: "0001/12345678-9",
      accountType: "CHECKING",
      currency: "BRL",
    },
    from: new Date("2026-03-01T00:00:00Z"),
    to: new Date("2026-03-10T23:59:59Z"),
    closingBalanceMinorUnits: 246150n,
    transactions,
    generatedAt: GENERATED,
    timezoneOffsetMinutes: -180,
    timezoneName: "BRT",
  };
}

describe("OFX", () => {
  it("is SGML, not XML: no declaration, unclosed tags, a key-value header", () => {
    // Generating it with an XML writer produces a file that is valid XML and that no OFX reader
    // accepts.
    const file = writeOfx(statement([]));

    assert.ok(file.startsWith("OFXHEADER:100"), "the header comes before any markup");
    assert.ok(file.includes("DATA:OFXSGML"));
    assert.ok(!file.includes("<?xml"), "there is no XML declaration");
    assert.ok(file.includes("<CODE>0\r\n"), "tags are not closed");
    assert.ok(file.includes("<OFX>"));
  });

  it("dates carry their timezone, or the reader moves them across day boundaries", () => {
    assert.equal(
      formatDate(new Date("2026-03-10T15:00:00Z"), -180, "BRT"),
      "20260310120000[-3:BRT]",
    );
    assert.equal(
      formatDate(new Date("2026-03-10T15:00:00Z"), 0, "GMT"),
      "20260310150000[+0:GMT]",
    );
  });

  it("the sign carries the direction, because OFX has no debit flag", () => {
    // Sending positive amounts for both makes every withdrawal look like a deposit.
    assert.equal(formatOfxAmount(-385000n), "-3850.00");
    assert.equal(formatOfxAmount(480000n), "4800.00");
    assert.equal(formatOfxAmount(0n), "0.00");
  });

  it("a duplicated FITID is refused, because the reader would drop one", () => {
    // It is how the reader recognises a transaction it has already imported.
    const duplicated: OfxTransaction[] = [
      {
        fitId: "TX-1",
        type: "DEBIT",
        postedAt: new Date("2026-03-10T12:00:00Z"),
        amountMinorUnits: -1000n,
        name: "A",
      },
      {
        fitId: "TX-1",
        type: "DEBIT",
        postedAt: new Date("2026-03-10T13:00:00Z"),
        amountMinorUnits: -2000n,
        name: "B",
      },
    ];

    assert.throws(() => writeOfx(statement(duplicated)), OfxError);
  });

  it("an empty FITID is refused", () => {
    assert.throws(
      () =>
        writeOfx(
          statement([
            {
              fitId: "  ",
              type: "DEBIT",
              postedAt: GENERATED,
              amountMinorUnits: -100n,
              name: "X",
            },
          ]),
        ),
      OfxError,
    );
  });

  it("writes the transactions with their names and memos", () => {
    const file = writeOfx(
      statement([
        {
          fitId: "E2E-0001",
          type: "DEBIT",
          postedAt: new Date("2026-03-10T14:32:00Z"),
          amountMinorUnits: -385000n,
          name: "PADARIA AURORA",
          memo: "Pix enviado",
        },
      ]),
    );

    assert.ok(file.includes("<FITID>E2E-0001"));
    assert.ok(file.includes("<TRNAMT>-3850.00"));
    assert.ok(file.includes("<NAME>PADARIA AURORA"));
    assert.ok(file.includes("<MEMO>Pix enviado"));
    assert.ok(file.includes("<DTPOSTED>20260310113200[-3:BRT]"));
  });

  it("SGML's three reserved characters are escaped, ampersand first", () => {
    assert.equal(escapeSgml("Smith & Sons <Ltda>"), "Smith &amp; Sons &lt;Ltda&gt;");
    assert.equal(escapeSgml("&lt;"), "&amp;lt;");
  });

  it("the name field is capped at the length the format allows", () => {
    const file = writeOfx(
      statement([
        {
          fitId: "TX-LONG",
          type: "DEBIT",
          postedAt: GENERATED,
          amountMinorUnits: -100n,
          name: "X".repeat(80),
        },
      ]),
    );
    assert.ok(file.includes(`<NAME>${"X".repeat(32)}\r\n`));
  });

  it("the transactions add up to the stated closing balance", () => {
    // A statement whose transactions do not reach its stated balance will not reconcile in the
    // customer's software, and they will report it as the bank's error.
    const transactions: OfxTransaction[] = [
      { fitId: "A", type: "CREDIT", postedAt: GENERATED, amountMinorUnits: 480000n, name: "salario" },
      { fitId: "B", type: "DEBIT", postedAt: GENERATED, amountMinorUnits: -210000n, name: "aluguel" },
      { fitId: "C", type: "DEBIT", postedAt: GENERATED, amountMinorUnits: -23450n, name: "mercado" },
    ];

    assert.equal(impliedClosingBalance(0n, transactions), 246550n);
    assert.equal(impliedClosingBalance(0n, []), 0n);
  });
});

describe("CSV", () => {
  const rows: StatementRow[] = [
    {
      date: "10/03/2026",
      description: "Pix — Padaria Aurora",
      document: "E2E-0001",
      amountMinorUnits: -385000n,
      balanceMinorUnits: 246150n,
    },
  ];

  it("Brazilian Excel needs semicolons, a comma decimal and a byte order mark", () => {
    // A file written with commas opens as a single column, and accented names arrive mangled
    // without the mark. It is the commonest complaint about a CSV export in Brazil.
    const file = writeCsv(rows);

    assert.ok(file.startsWith("﻿"), "the mark makes Excel read UTF-8");
    assert.ok(file.includes(";"));
    assert.ok(file.includes("-3850,00"), "a comma decimal");
    assert.ok(!file.includes("-3850.00"));
  });

  it("the interchange dialect uses commas and a full stop", () => {
    const file = writeCsv(rows, RFC_4180);

    assert.ok(!file.startsWith("﻿"));
    assert.ok(file.includes("-3850.00"));
    assert.ok(file.includes("Data,Descricao"));
  });

  it("a formula in a description is neutralised, because the customer opens the file", () => {
    // Excel, LibreOffice and Sheets all evaluate a field starting with =, +, - or @. The customer
    // opened a bank statement and the bank handed the attacker a formula.
    const hostile: StatementRow[] = [
      {
        date: "10/03/2026",
        description: '=HYPERLINK("http://evil","Clique")',
        amountMinorUnits: -100n,
        balanceMinorUnits: 0n,
      },
    ];

    const file = writeCsv(hostile);
    assert.ok(!file.includes(";=HYPERLINK"), file);
    assert.ok(file.includes("'=HYPERLINK") || file.includes(`"'=HYPERLINK`), file);
  });

  it("every formula character is caught, not just the equals sign", () => {
    for (const prefix of ["=", "+", "-", "@"]) {
      assert.ok(
        escapeField(`${prefix}cmd`, BRAZILIAN_EXCEL).startsWith("'"),
        `${prefix} was not neutralised`,
      );
    }
    assert.ok(!escapeField("normal", BRAZILIAN_EXCEL).startsWith("'"));
  });

  it("a separator or a quote inside a field is escaped rather than shifting the columns", () => {
    // A Pix payer chooses the remittance text. Getting this wrong moves an amount into a
    // description field in the customer's spreadsheet.
    assert.equal(escapeField("a;b", BRAZILIAN_EXCEL), '"a;b"');
    assert.equal(escapeField('say "hello"', BRAZILIAN_EXCEL), '"say ""hello"""');
    assert.equal(escapeField("line\nbreak", BRAZILIAN_EXCEL), '"line\nbreak"');
    assert.equal(escapeField("plain", BRAZILIAN_EXCEL), "plain");
  });

  it("what is written reads back unchanged", () => {
    const hostile: StatementRow[] = [
      {
        date: "10/03/2026",
        description: 'Pix; "Padaria" & Cia',
        document: "E2E-0001",
        amountMinorUnits: -385000n,
        balanceMinorUnits: 246150n,
      },
    ];

    const parsed = parseCsv(writeCsv(hostile));
    assert.equal(parsed.length, 2, "a header and a row");
    assert.deepEqual(parsed[0], ["Data", "Descricao", "Documento", "Valor", "Saldo"]);
    assert.equal(parsed[1]?.[1], 'Pix; "Padaria" & Cia');
    assert.equal(parsed[1]?.[3], "-3850,00");
  });

  it("amounts format in the dialect's own decimal convention", () => {
    assert.equal(formatCsvAmount(-385000n, BRAZILIAN_EXCEL), "-3850,00");
    assert.equal(formatCsvAmount(-385000n, RFC_4180), "-3850.00");
    assert.equal(formatCsvAmount(5n, BRAZILIAN_EXCEL), "0,05");
    assert.equal(formatCsvAmount(1000n, BRAZILIAN_EXCEL, 0), "1000");
  });

  it("an empty statement still writes its header", () => {
    const parsed = parseCsv(writeCsv([]));
    assert.equal(parsed.length, 1);
    assert.equal(parsed[0]?.length, 5);
  });
});
