import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  amend,
  approvalsRequired,
  APPROVAL_VALIDITY_SECONDS,
  approve,
  canExecute,
  DUAL_APPROVAL_THRESHOLD,
  execute,
  fingerprint,
  propose,
  reject,
  validApprovals,
} from "../src/approval.js";

const NOW = 1_772_000_000;

function small() {
  return propose({
    id: "p-1",
    action: "RELEASE_HELD_FUNDS",
    makerId: "ana",
    amountMinorUnits: 500_000n,
    target: "acc-1",
    at: NOW,
  });
}

function large() {
  return propose({
    id: "p-2",
    action: "MANUAL_LEDGER_ADJUSTMENT",
    makerId: "ana",
    amountMinorUnits: 50_000_000n,
    target: "acc-1",
    at: NOW,
  });
}

describe("the approver is never the maker", () => {
  it("the person who proposed it cannot approve it", () => {
    // The check exists in code because the same person holding both roles is exactly what an
    // insider arranges.
    const result = approve(small(), "ana", NOW);

    assert.equal(result.ok, false);
    assert.match(result.ok === false ? result.reason : "", /cannot be the person who proposed/);
  });

  it("someone else can", () => {
    const result = approve(small(), "beatriz", NOW);
    assert.equal(result.ok, true);
    assert.equal(result.ok === true ? result.proposal.status : "", "APPROVED");
  });

  it("the same approver cannot approve twice to reach a quorum of two", () => {
    // Otherwise dual approval is single approval with extra steps.
    const first = approve(large(), "beatriz", NOW);
    assert.equal(first.ok, true);

    const again = approve(first.ok === true ? first.proposal : large(), "beatriz", NOW);
    assert.equal(again.ok, false);
    assert.match(again.ok === false ? again.reason : "", /already approved/);
  });

  it("the maker rejects by withdrawing, not by rejecting", () => {
    const result = reject(small(), "ana");
    assert.equal(result.ok, false);
  });
});

describe("how many approvers", () => {
  it("one below the threshold and two above it", () => {
    // One person can be persuaded; two who do not know each other is a different proposition.
    assert.equal(approvalsRequired(small()), 1);
    assert.equal(approvalsRequired(large()), 2);
    assert.equal(DUAL_APPROVAL_THRESHOLD, 10_000_000n);
  });

  it("a large proposal stays pending after one approval", () => {
    const first = approve(large(), "beatriz", NOW);
    assert.equal(first.ok === true ? first.proposal.status : "", "PENDING");

    const second = approve(first.ok === true ? first.proposal : large(), "carlos", NOW);
    assert.equal(second.ok === true ? second.proposal.status : "", "APPROVED");
  });

  it("a large proposal with one approval cannot be executed", () => {
    const first = approve(large(), "beatriz", NOW);
    const decision = canExecute(first.ok === true ? first.proposal : large(), NOW);

    assert.equal(decision.ok, false);
    assert.match(decision.ok === false ? decision.reason : "", /1 of 2/);
  });
});

describe("an approval is for a specific proposal", () => {
  it("amending it invalidates every approval", () => {
    // Without this, an approval on a small amount carries over to a large one -- a signature on a
    // blank cheque.
    const approved = approve(small(), "beatriz", NOW);
    assert.equal(approved.ok, true);

    const changed = amend(approved.ok === true ? approved.proposal : small(), {
      amountMinorUnits: 90_000_000n,
      target: "acc-1",
    });

    assert.equal(changed.status, "PENDING");
    assert.equal(validApprovals(changed, NOW).length, 0, "the old approval no longer applies");
    assert.equal(canExecute(changed, NOW).ok, false);
  });

  it("the fingerprint changes with the amount, the action and the target", () => {
    const base = { action: "PAY", amountMinorUnits: 100n, target: "acc-1" };

    assert.notEqual(fingerprint(base), fingerprint({ ...base, amountMinorUnits: 101n }));
    assert.notEqual(fingerprint(base), fingerprint({ ...base, target: "acc-2" }));
    assert.notEqual(fingerprint(base), fingerprint({ ...base, action: "REFUND" }));
    assert.equal(fingerprint(base), fingerprint({ ...base }));
  });

  it("an amendment raising the amount also raises the quorum", () => {
    const changed = amend(small(), { amountMinorUnits: 90_000_000n, target: "acc-1" });
    assert.equal(approvalsRequired(changed), 2);
  });
});

describe("approvals expire", () => {
  it("an approval older than a day no longer counts", () => {
    // It was given against circumstances that no longer hold.
    const approved = approve(small(), "beatriz", NOW);
    const proposal = approved.ok === true ? approved.proposal : small();

    assert.equal(canExecute(proposal, NOW + APPROVAL_VALIDITY_SECONDS).ok, true);
    assert.equal(canExecute(proposal, NOW + APPROVAL_VALIDITY_SECONDS + 1).ok, false);
  });

  it("a stale approval is reported as such rather than silently ignored", () => {
    const approved = approve(small(), "beatriz", NOW);
    const decision = canExecute(
      approved.ok === true ? approved.proposal : small(),
      NOW + APPROVAL_VALIDITY_SECONDS + 1,
    );

    assert.match(decision.ok === false ? decision.reason : "", /24 hours/);
  });
});

describe("execution", () => {
  it("an approved proposal executes", () => {
    const approved = approve(small(), "beatriz", NOW);
    const executed = execute(approved.ok === true ? approved.proposal : small(), NOW);

    assert.equal(executed.status, "EXECUTED");
    assert.equal(canExecute(executed, NOW).ok, false, "and not twice");
  });

  it("an unapproved proposal throws rather than proceeding", () => {
    assert.throws(() => execute(small(), NOW), /cannot be executed/);
  });

  it("one rejection is enough; there is no majority", () => {
    const rejected = reject(large(), "beatriz");
    assert.equal(rejected.ok === true ? rejected.proposal.status : "", "REJECTED");

    const proposal = rejected.ok === true ? rejected.proposal : large();
    assert.equal(canExecute(proposal, NOW).ok, false);
    assert.equal(approve(proposal, "carlos", NOW).ok, false, "a rejected proposal is closed");
  });

  it("an executed proposal cannot be rejected afterwards", () => {
    const approved = approve(small(), "beatriz", NOW);
    const executed = execute(approved.ok === true ? approved.proposal : small(), NOW);

    assert.equal(reject(executed, "carlos").ok, false);
  });
});
