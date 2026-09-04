/**
 * The occurrence codes a CNAB return file carries, which are the part that means something.
 *
 * The remittance file says what a company wants; the return file says what the bank did, and it
 * says it in two-character codes packed into a ten-character field -- up to five of them, with no
 * separator. A payment rejected with `02` is not one rejected with `09`, and treating them alike
 * is how a company retries a payment that will never succeed and gives up on one that would.
 *
 * The codes divide into three groups and the division is what a processing system needs:
 *
 * - **accepted**: the bank did what was asked. Nothing to do.
 * - **rejected, permanently**: the instruction is wrong -- a closed account, an invalid document.
 *   Retrying the same file changes nothing; a human has to fix the data.
 * - **rejected, transiently**: insufficient funds, a date that has passed. The same instruction
 *   might succeed tomorrow.
 *
 * Collapsing those three into "worked" and "did not work" is the commonest mistake in a payments
 * integration, and it produces both failure modes at once: endless retries of impossible payments,
 * and abandoned payments that only needed a day.
 */

export type OccurrenceSeverity = "accepted" | "permanent" | "transient" | "unknown";

export type Occurrence = {
  readonly code: string;
  readonly description: string;
  readonly severity: OccurrenceSeverity;
};

/**
 * The FEBRABAN occurrence codes for a payment return.
 *
 * Each bank adds its own beyond these, which is why an unrecognised code is reported as unknown
 * rather than guessed at: treating an unfamiliar code as success pays nothing and reports that it
 * did, and treating it as failure retries a payment that already went out.
 */
const OCCURRENCES: readonly Occurrence[] = [
  { code: "00", description: "Crédito ou débito efetivado", severity: "accepted" },
  { code: "BD", description: "Pagamento agendado", severity: "accepted" },
  { code: "AE", description: "Título liquidado anteriormente", severity: "accepted" },

  { code: "01", description: "Insuficiência de fundos, débito não efetuado", severity: "transient" },
  { code: "02", description: "Crédito ou débito cancelado pelo pagador", severity: "permanent" },
  { code: "03", description: "Débito autorizado pela agência, efetuado", severity: "accepted" },
  { code: "AA", description: "Controle inválido", severity: "permanent" },
  { code: "AB", description: "Tipo de operação inválido", severity: "permanent" },
  { code: "AC", description: "Tipo de serviço inválido", severity: "permanent" },
  { code: "AD", description: "Forma de lançamento inválida", severity: "permanent" },
  { code: "AF", description: "Valor do documento inválido", severity: "permanent" },
  { code: "AG", description: "Valor do abatimento inválido", severity: "permanent" },
  { code: "AH", description: "Valor do desconto inválido", severity: "permanent" },
  { code: "AI", description: "Valor de mora inválido", severity: "permanent" },
  { code: "AJ", description: "Valor da multa inválido", severity: "permanent" },
  { code: "AL", description: "Código do banco favorecido inválido", severity: "permanent" },
  { code: "AM", description: "Agência do favorecido inválida", severity: "permanent" },
  { code: "AN", description: "Conta corrente do favorecido inválida", severity: "permanent" },
  { code: "AO", description: "Nome do favorecido não informado", severity: "permanent" },
  { code: "AP", description: "Data de lançamento inválida", severity: "transient" },
  { code: "AQ", description: "Tipo ou número da inscrição inválido", severity: "permanent" },
  { code: "AR", description: "Conta do favorecido encerrada", severity: "permanent" },
  { code: "AS", description: "Conta não cadastrada", severity: "permanent" },
  { code: "BC", description: "Nome do favorecido inválido", severity: "permanent" },
  { code: "BE", description: "Data de pagamento anterior à data de emissão", severity: "transient" },
  { code: "CD", description: "Divergência entre o valor e o cadastrado", severity: "permanent" },
  { code: "HA", description: "Lote não aceito", severity: "permanent" },
  { code: "HB", description: "Inscrição da empresa inválida no contrato", severity: "permanent" },
  { code: "HC", description: "Convênio com o banco inválido", severity: "permanent" },
  { code: "HD", description: "Agência ou conta corrente da empresa inválida", severity: "permanent" },
  { code: "HE", description: "Tipo de serviço inválido", severity: "permanent" },
  { code: "HF", description: "Conta corrente da empresa sem saldo", severity: "transient" },
  { code: "HG", description: "Lote de serviço fora de sequência", severity: "permanent" },
];

const BY_CODE = new Map(OCCURRENCES.map((occurrence) => [occurrence.code, occurrence]));

/**
 * Looks a code up.
 *
 * An unrecognised code comes back as unknown and never as accepted. Each bank adds codes beyond
 * FEBRABAN's, and defaulting an unfamiliar one to success pays nothing while reporting that it
 * paid -- the worst of the available outcomes.
 */
export function lookupOccurrence(code: string): Occurrence {
  const known = BY_CODE.get(code.trim().toUpperCase());
  if (known !== undefined) {
    return known;
  }
  return {
    code,
    description: `código não reconhecido: ${code}`,
    severity: "unknown",
  };
}

/**
 * Splits the ten-character occurrence field into its codes.
 *
 * Up to five two-character codes, packed with no separator and padded with spaces. A field read as
 * a single ten-character code finds nothing in any table and reports every payment as unknown; one
 * read as five codes without trimming reports three phantom failures per line.
 */
export function parseOccurrences(field: string): Occurrence[] {
  const occurrences: Occurrence[] = [];
  for (let position = 0; position + 2 <= field.length; position += 2) {
    const code = field.slice(position, position + 2).trim();
    if (code !== "") {
      occurrences.push(lookupOccurrence(code));
    }
  }
  return occurrences;
}

/**
 * The verdict for a payment, from all of its occurrence codes.
 *
 * The worst one wins, and unknown counts as worse than accepted. A line carrying both `00` and a
 * rejection is not a success with a note attached.
 */
export function verdict(occurrences: readonly Occurrence[]): OccurrenceSeverity {
  if (occurrences.length === 0) {
    return "unknown";
  }
  if (occurrences.some((occurrence) => occurrence.severity === "permanent")) {
    return "permanent";
  }
  if (occurrences.some((occurrence) => occurrence.severity === "transient")) {
    return "transient";
  }
  if (occurrences.some((occurrence) => occurrence.severity === "unknown")) {
    return "unknown";
  }
  return "accepted";
}

/** Whether the same instruction could succeed if it were sent again. */
export function isWorthRetrying(severity: OccurrenceSeverity): boolean {
  return severity === "transient";
}

/** Whether a person has to look at it before anything else happens. */
export function needsIntervention(severity: OccurrenceSeverity): boolean {
  return severity === "permanent" || severity === "unknown";
}

/** Every code this module knows, for building a reference screen. */
export function allOccurrences(): readonly Occurrence[] {
  return OCCURRENCES;
}
