/**
 * The other return file: what the bank did with a boleto.
 *
 * A CNAB return for cobrança is a different table from the one for payments, and conflating them is
 * a common integration bug — the codes overlap numerically and mean unrelated things. `02` in a
 * payment return is a cancellation by the payer; `02` here is the bank confirming it registered the
 * boleto. Same two characters, opposite implications.
 *
 * Each line carries two codes rather than one, and both are needed:
 *
 * - the **movement code**, saying what happened — registered, rejected, paid, written off,
 *   protested;
 * - the **rejection motive**, saying why, and it is only meaningful when the movement is a refusal.
 *
 * A system that reads the movement alone can tell a company that four hundred boletos were rejected
 * without being able to say that three hundred of them share one cause: a malformed payer document
 * the company's own export produced.
 *
 * **The distinction that decides money** is which movements are *financial*. A registration
 * confirmation moves nothing; a liquidation means somebody paid. Treating registration as payment
 * marks an invoice settled that nobody has paid, and it is the single most expensive way to read
 * this file wrong. So `isFinancial` is asked separately from `isSuccess`, because a registration is
 * a success and is not money.
 *
 * **And the credited amount is not the boleto's amount.** A boleto paid after its due date arrives
 * with interest and a fine added; one paid with a discount arrives short. The return line carries
 * the amount actually credited, and reconciling against the face value rather than against that
 * number produces a permanent trickle of unexplained differences.
 */

export type MovementKind =
  | "registration"
  | "rejection"
  | "settlement"
  | "write-off"
  | "protest"
  | "instruction"
  | "unknown";

export type Movement = {
  readonly code: string;
  readonly description: string;
  readonly kind: MovementKind;
  /** Whether money reached the beneficiary's account. */
  readonly financial: boolean;
};

/**
 * The FEBRABAN movement codes for a cobrança return.
 *
 * Banks extend this list, which is why an unrecognised code comes back as `unknown` and never as a
 * settlement: a code guessed as payment marks an invoice paid on no evidence at all.
 */
const MOVEMENTS: readonly Movement[] = [
  { code: "02", description: "Entrada confirmada", kind: "registration", financial: false },
  { code: "03", description: "Entrada rejeitada", kind: "rejection", financial: false },
  { code: "04", description: "Transferência de carteira, entrada", kind: "registration", financial: false },
  { code: "05", description: "Transferência de carteira, baixa", kind: "write-off", financial: false },
  { code: "06", description: "Liquidação", kind: "settlement", financial: true },
  { code: "07", description: "Confirmação do recebimento da instrução de desconto", kind: "instruction", financial: false },
  { code: "08", description: "Liquidação em cartório", kind: "settlement", financial: true },
  { code: "09", description: "Baixa", kind: "write-off", financial: false },
  { code: "11", description: "Títulos em carteira (em ser)", kind: "registration", financial: false },
  { code: "12", description: "Confirmação de abatimento", kind: "instruction", financial: false },
  { code: "13", description: "Cancelamento de abatimento", kind: "instruction", financial: false },
  { code: "14", description: "Alteração de vencimento", kind: "instruction", financial: false },
  { code: "15", description: "Liquidação em cartório", kind: "settlement", financial: true },
  { code: "17", description: "Liquidação após baixa", kind: "settlement", financial: true },
  { code: "19", description: "Confirmação de instrução de protesto", kind: "protest", financial: false },
  { code: "20", description: "Confirmação de sustação de protesto", kind: "protest", financial: false },
  { code: "23", description: "Remessa a cartório", kind: "protest", financial: false },
  { code: "24", description: "Retirada de cartório", kind: "protest", financial: false },
  { code: "25", description: "Protesto sustado judicialmente", kind: "protest", financial: false },
  { code: "26", description: "Instrução rejeitada", kind: "rejection", financial: false },
  { code: "27", description: "Confirmação de alteração de dados", kind: "instruction", financial: false },
  { code: "28", description: "Débito de tarifas e custas", kind: "instruction", financial: false },
  { code: "29", description: "Ocorrência do pagador", kind: "instruction", financial: false },
  { code: "30", description: "Alteração de dados rejeitada", kind: "rejection", financial: false },
  { code: "32", description: "Instrução de protesto rejeitada", kind: "rejection", financial: false },
  { code: "33", description: "Confirmação de pedido de alteração de outros dados", kind: "instruction", financial: false },
  { code: "34", description: "Retirada de cartório por solicitação do beneficiário", kind: "protest", financial: false },
  { code: "35", description: "Cancelamento do agendamento", kind: "write-off", financial: false },
];

const MOVEMENTS_BY_CODE = new Map(MOVEMENTS.map((movement) => [movement.code, movement]));

export type MotiveFault = "beneficiary" | "payer" | "bank" | "unknown";

export type RejectionMotive = {
  readonly code: string;
  readonly description: string;
  /** Who has to change something for the next attempt to work. */
  readonly fault: MotiveFault;
  /** Whether resubmitting the same data unchanged could ever succeed. */
  readonly retriable: boolean;
};

/**
 * Why the bank refused, when the movement says it did.
 *
 * `fault` is here because it is the field that makes a rejection report actionable. Four hundred
 * rejections attributed to the beneficiary's own file are one afternoon's work on an export
 * routine; four hundred attributed to the payer are four hundred phone calls.
 */
const MOTIVES: readonly RejectionMotive[] = [
  { code: "01", description: "Código do banco inválido", fault: "beneficiary", retriable: false },
  { code: "02", description: "Código do registro detalhe inválido", fault: "beneficiary", retriable: false },
  { code: "03", description: "Código do segmento inválido", fault: "beneficiary", retriable: false },
  { code: "04", description: "Código de movimento não permitido para a carteira", fault: "beneficiary", retriable: false },
  { code: "05", description: "Código de movimento inválido", fault: "beneficiary", retriable: false },
  { code: "06", description: "Tipo ou número de inscrição da empresa inválido", fault: "beneficiary", retriable: false },
  { code: "07", description: "Agência ou conta corrente da empresa inválida", fault: "beneficiary", retriable: false },
  { code: "08", description: "Nosso número inválido", fault: "beneficiary", retriable: false },
  { code: "09", description: "Nosso número duplicado", fault: "beneficiary", retriable: false },
  { code: "10", description: "Carteira inválida", fault: "beneficiary", retriable: false },
  { code: "15", description: "Características da cobrança incompatíveis", fault: "beneficiary", retriable: false },
  { code: "16", description: "Data de vencimento inválida", fault: "beneficiary", retriable: false },
  { code: "17", description: "Data de vencimento anterior à data de emissão", fault: "beneficiary", retriable: false },
  { code: "18", description: "Vencimento fora do prazo de operação", fault: "beneficiary", retriable: true },
  { code: "20", description: "Valor do título inválido", fault: "beneficiary", retriable: false },
  { code: "21", description: "Espécie do título inválida", fault: "beneficiary", retriable: false },
  { code: "24", description: "Data de emissão inválida", fault: "beneficiary", retriable: false },
  { code: "27", description: "Valor ou percentual de juros inválido", fault: "beneficiary", retriable: false },
  { code: "28", description: "Código do desconto inválido", fault: "beneficiary", retriable: false },
  { code: "30", description: "Desconto a conceder não confere", fault: "beneficiary", retriable: false },
  { code: "37", description: "Valor do abatimento inválido", fault: "beneficiary", retriable: false },
  { code: "38", description: "Prazo para protesto inválido", fault: "beneficiary", retriable: false },
  { code: "39", description: "Pedido de protesto não permitido para o título", fault: "beneficiary", retriable: false },
  { code: "43", description: "Prazo para baixa e devolução inválido", fault: "beneficiary", retriable: false },
  { code: "45", description: "Nome do pagador inválido", fault: "beneficiary", retriable: false },
  { code: "46", description: "Tipo ou número de inscrição do pagador inválido", fault: "payer", retriable: false },
  { code: "47", description: "Endereço do pagador não informado", fault: "payer", retriable: false },
  { code: "48", description: "CEP do pagador inválido", fault: "payer", retriable: false },
  { code: "50", description: "CEP irregular para o banco correspondente", fault: "payer", retriable: false },
  { code: "53", description: "Número de inscrição do sacador avalista inválido", fault: "beneficiary", retriable: false },
  { code: "57", description: "Código da multa inválido", fault: "beneficiary", retriable: false },
  { code: "58", description: "Data da multa inválida", fault: "beneficiary", retriable: false },
  { code: "60", description: "Movimento para título não cadastrado", fault: "beneficiary", retriable: false },
  { code: "63", description: "Entrada para título já cadastrado", fault: "beneficiary", retriable: false },
  { code: "65", description: "Limite excedido", fault: "beneficiary", retriable: true },
  { code: "66", description: "Número autorizado excedido", fault: "beneficiary", retriable: true },
  { code: "68", description: "Débito não agendado, erro nos dados de remessa", fault: "beneficiary", retriable: false },
  { code: "69", description: "Débito não agendado, pagador não consta no cadastro", fault: "payer", retriable: false },
  { code: "71", description: "Débito não agendado, contrato encerrado", fault: "payer", retriable: false },
  { code: "72", description: "Débito não agendado, saldo insuficiente", fault: "payer", retriable: true },
  { code: "AA", description: "Serviço não contratado", fault: "beneficiary", retriable: false },
  { code: "AE", description: "Título não possui abatimento", fault: "beneficiary", retriable: false },
  { code: "AG", description: "Movimento não permitido para título à vista ou contra apresentação", fault: "beneficiary", retriable: false },
  { code: "AH", description: "Registro em duplicidade", fault: "beneficiary", retriable: false },
  { code: "CD", description: "Ocorrência do pagador", fault: "payer", retriable: false },
];

const MOTIVES_BY_CODE = new Map(MOTIVES.map((motive) => [motive.code, motive]));

/**
 * Looks up a movement code.
 *
 * An unrecognised code is `unknown` and never financial. Marking an invoice paid on a code the
 * table does not carry is the one failure this module exists to prevent.
 */
export function lookupMovement(code: string): Movement {
  const known = MOVEMENTS_BY_CODE.get(code.trim().toUpperCase());
  if (known !== undefined) {
    return known;
  }
  return {
    code,
    description: `movimento não reconhecido: ${code}`,
    kind: "unknown",
    financial: false,
  };
}

/** Looks up a rejection motive. */
export function lookupMotive(code: string): RejectionMotive {
  const known = MOTIVES_BY_CODE.get(code.trim().toUpperCase());
  if (known !== undefined) {
    return known;
  }
  return {
    code,
    description: `motivo não reconhecido: ${code}`,
    fault: "unknown",
    retriable: false,
  };
}

/**
 * Splits the rejection motive field into its codes.
 *
 * Ten characters holding up to five two-character motives, packed with no separator — the same
 * shape as the payment occurrence field, and the same two failure modes: read as one code it finds
 * nothing, read without trimming it reports phantom rejections for the padding.
 */
export function parseMotives(field: string): RejectionMotive[] {
  const motives: RejectionMotive[] = [];
  for (let position = 0; position + 2 <= field.length; position += 2) {
    const code = field.slice(position, position + 2).trim();
    if (code !== "" && code !== "00") {
      motives.push(lookupMotive(code));
    }
  }
  return motives;
}

export type ReturnLine = {
  readonly movement: Movement;
  readonly motives: readonly RejectionMotive[];
};

/**
 * Reads one return line's pair of fields.
 *
 * Motives are only kept when the movement is actually a refusal. A settlement line's motive field
 * carries padding or a bank's own housekeeping value, and surfacing that as a rejection reason
 * against a boleto somebody paid is how a reconciliation report loses its credibility.
 */
export function readLine(movementCode: string, motiveField: string): ReturnLine {
  const movement = lookupMovement(movementCode);
  return {
    movement,
    motives: movement.kind === "rejection" ? parseMotives(motiveField) : [],
  };
}

/** Whether the bank did what was asked. A registration is a success and is not money. */
export function isSuccess(movement: Movement): boolean {
  return movement.kind !== "rejection" && movement.kind !== "unknown";
}

/** Whether money reached the account. Asked separately, and on purpose. */
export function isFinancial(movement: Movement): boolean {
  return movement.financial;
}

/**
 * Whether resubmitting the same instruction unchanged could work.
 *
 * A line with no motives is not retriable: a rejection whose cause was not stated is one nobody has
 * diagnosed, and retrying it blind is the loop this table exists to break. Every motive has to be
 * retriable for the line to be — one permanent cause is enough to make the resubmission pointless.
 */
export function isRetriable(line: ReturnLine): boolean {
  if (line.movement.kind !== "rejection") {
    return false;
  }
  return line.motives.length > 0 && line.motives.every((motive) => motive.retriable);
}

/**
 * Groups the rejections in a return file by cause, commonest first.
 *
 * The report a company can act on. Four hundred rejections listed one per line is a wall; four
 * hundred rejections that are three causes is an afternoon's work.
 */
export function summariseRejections(
  lines: readonly ReturnLine[],
): { motive: RejectionMotive; count: number }[] {
  const counts = new Map<string, { motive: RejectionMotive; count: number }>();
  for (const line of lines) {
    for (const motive of line.motives) {
      const existing = counts.get(motive.code);
      if (existing === undefined) {
        counts.set(motive.code, { motive, count: 1 });
      } else {
        existing.count += 1;
      }
    }
  }
  return [...counts.values()].sort(
    (a, b) => b.count - a.count || a.motive.code.localeCompare(b.motive.code),
  );
}

/**
 * The difference between what a boleto was for and what actually arrived.
 *
 * Positive when more was credited than the face value — interest and a fine on a late payment;
 * negative when less arrived, which is a discount or an abatement. Both are normal and both are
 * invisible to a system that reconciles against the face value, which then carries a permanent
 * trickle of small unexplained differences nobody ever gets to the bottom of.
 *
 * Amounts are integer minor units, like everywhere else in this codebase.
 */
export function settlementDifference(faceValue: bigint, creditedAmount: bigint): bigint {
  return creditedAmount - faceValue;
}

/** Every movement code the table carries. */
export function allMovements(): readonly Movement[] {
  return MOVEMENTS;
}

/** Every rejection motive the table carries. */
export function allMotives(): readonly RejectionMotive[] {
  return MOTIVES;
}
