/**
 * Maker-checker: the control that stops one person moving money on their own.
 *
 * Every consequential action in a bank is proposed by one person and approved by another, and the
 * two must be different people. It is not a workflow nicety — it is the control that made the
 * Barings and Société Générale losses possible in their absence, and it is what an auditor looks
 * for first.
 *
 * The rules that make it real rather than decorative:
 *
 * 1. **The approver is never the maker.** Obvious, and the check has to exist in code because the
 *    same person holding both roles is exactly what an insider arranges.
 * 2. **Above a threshold, two approvers.** One person can be persuaded; two who do not know each
 *    other is a different proposition. The threshold is a policy choice and it is stated rather
 *    than buried.
 * 3. **An approval is for a specific proposal, not for a person.** Changing the amount after
 *    approval invalidates it — otherwise the approval is a signature on a blank cheque.
 * 4. **Approvals expire.** An approval given a month ago was given against circumstances that no
 *    longer hold.
 *
 * Written as pure functions over plain data so the rules can be tested without a browser.
 */

/**
 * @typedef {object} Proposal
 * @property {string} id
 * @property {string} action
 * @property {string} makerId
 * @property {bigint} amountMinorUnits
 * @property {number} createdAt seconds
 * @property {string} fingerprint hash of the fields that matter
 * @property {{approverId: string, at: number, fingerprint: string}[]} approvals
 * @property {"PENDING"|"APPROVED"|"REJECTED"|"EXECUTED"|"EXPIRED"} status
 * @property {string|null} rejectedBy
 */

/** How long an approval stands before it must be given again. */
export const APPROVAL_VALIDITY_SECONDS = 24 * 60 * 60;

/** Above this, two approvers are required rather than one. */
export const DUAL_APPROVAL_THRESHOLD = 10_000_000n;

/**
 * A fingerprint of the fields that decide what the action does.
 *
 * An approval is for a specific proposal. If the amount or the destination changes afterwards, the
 * approval must not carry over -- otherwise it is a signature on a blank cheque.
 *
 * @param {{action: string, amountMinorUnits: bigint, target: string}} fields
 * @returns {string}
 */
export function fingerprint(fields) {
  const canonical = `${fields.action}|${fields.amountMinorUnits}|${fields.target}`;
  let hash = 2166136261;
  for (let i = 0; i < canonical.length; i++) {
    hash ^= canonical.charCodeAt(i);
    hash = Math.imul(hash, 16777619) >>> 0;
  }
  return hash.toString(16).padStart(8, "0");
}

/**
 * @param {{id: string, action: string, makerId: string, amountMinorUnits: bigint,
 *   target: string, at: number}} input
 * @returns {Proposal}
 */
export function propose(input) {
  return {
    id: input.id,
    action: input.action,
    makerId: input.makerId,
    amountMinorUnits: input.amountMinorUnits,
    createdAt: input.at,
    fingerprint: fingerprint({
      action: input.action,
      amountMinorUnits: input.amountMinorUnits,
      target: input.target,
    }),
    approvals: [],
    status: "PENDING",
    rejectedBy: null,
  };
}

/**
 * How many approvers this proposal needs.
 *
 * One person can be persuaded; two who do not know each other is a different proposition.
 *
 * @param {Proposal} proposal
 * @returns {number}
 */
export function approvalsRequired(proposal) {
  return proposal.amountMinorUnits >= DUAL_APPROVAL_THRESHOLD ? 2 : 1;
}

/**
 * The approvals still valid at a moment: same fingerprint, not expired.
 *
 * @param {Proposal} proposal
 * @param {number} now
 * @returns {{approverId: string, at: number, fingerprint: string}[]}
 */
export function validApprovals(proposal, now) {
  return proposal.approvals.filter(
    (approval) =>
      approval.fingerprint === proposal.fingerprint &&
      now - approval.at <= APPROVAL_VALIDITY_SECONDS,
  );
}

/**
 * Records an approval, or says why it cannot be given.
 *
 * @param {Proposal} proposal
 * @param {string} approverId
 * @param {number} now
 * @returns {{ok: true, proposal: Proposal} | {ok: false, reason: string}}
 */
export function approve(proposal, approverId, now) {
  if (proposal.status !== "PENDING") {
    return { ok: false, reason: `this proposal is ${proposal.status}` };
  }
  if (approverId === proposal.makerId) {
    // The check exists in code because the same person holding both roles is exactly what an
    // insider arranges.
    return {
      ok: false,
      reason: "the approver cannot be the person who proposed it",
    };
  }
  if (proposal.approvals.some((approval) => approval.approverId === approverId)) {
    return { ok: false, reason: "this approver has already approved" };
  }

  const approvals = [
    ...proposal.approvals,
    { approverId, at: now, fingerprint: proposal.fingerprint },
  ];
  const next = { ...proposal, approvals };
  const valid = validApprovals(next, now);

  return {
    ok: true,
    proposal: {
      ...next,
      status: valid.length >= approvalsRequired(next) ? "APPROVED" : "PENDING",
    },
  };
}

/**
 * Rejects it. One rejection is enough; there is no majority.
 *
 * @param {Proposal} proposal
 * @param {string} approverId
 * @returns {{ok: true, proposal: Proposal} | {ok: false, reason: string}}
 */
export function reject(proposal, approverId) {
  if (proposal.status === "EXECUTED") {
    return { ok: false, reason: "this proposal has already been executed" };
  }
  if (approverId === proposal.makerId) {
    return { ok: false, reason: "the maker withdraws rather than rejects" };
  }
  return { ok: true, proposal: { ...proposal, status: "REJECTED", rejectedBy: approverId } };
}

/**
 * Amends a proposal, which invalidates every approval it had.
 *
 * The whole point of the fingerprint. Without this, an approval on a small amount carries over to
 * a large one.
 *
 * @param {Proposal} proposal
 * @param {{action?: string, amountMinorUnits?: bigint, target: string}} changes
 * @returns {Proposal}
 */
export function amend(proposal, changes) {
  const amended = {
    ...proposal,
    action: changes.action ?? proposal.action,
    amountMinorUnits: changes.amountMinorUnits ?? proposal.amountMinorUnits,
  };
  return {
    ...amended,
    fingerprint: fingerprint({
      action: amended.action,
      amountMinorUnits: amended.amountMinorUnits,
      target: changes.target,
    }),
    status: "PENDING",
  };
}

/**
 * Whether the proposal may be executed now.
 *
 * @param {Proposal} proposal
 * @param {number} now
 * @returns {{ok: true} | {ok: false, reason: string}}
 */
export function canExecute(proposal, now) {
  if (proposal.status === "REJECTED") {
    return { ok: false, reason: `rejected by ${proposal.rejectedBy}` };
  }
  if (proposal.status === "EXECUTED") {
    return { ok: false, reason: "already executed" };
  }
  const valid = validApprovals(proposal, now);
  const required = approvalsRequired(proposal);

  if (valid.length < required) {
    return {
      ok: false,
      reason: `${valid.length} of ${required} approvals are valid; an approval older than ` +
        `${APPROVAL_VALIDITY_SECONDS / 3600} hours was given against circumstances that no ` +
        `longer hold`,
    };
  }
  return { ok: true };
}

/**
 * @param {Proposal} proposal
 * @param {number} now
 * @returns {Proposal}
 */
export function execute(proposal, now) {
  const decision = canExecute(proposal, now);
  if (!decision.ok) {
    throw new Error(`this proposal cannot be executed: ${decision.reason}`);
  }
  return { ...proposal, status: "EXECUTED" };
}
