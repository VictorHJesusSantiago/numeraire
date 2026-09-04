import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  allOccurrences,
  isWorthRetrying,
  lookupOccurrence,
  needsIntervention,
  parseOccurrences,
  verdict,
} from "../src/occurrence.ts";

describe("occurrence codes", () => {
  it("a rejection for no funds is not the same as one for a closed account", () => {
    // The distinction the whole return file exists to carry. Collapsing them produces both failure
    // modes at once: endless retries of impossible payments, and abandoned payments that only
    // needed a day.
    assert.equal(lookupOccurrence("01").severity, "transient", "insuficiência de fundos");
    assert.equal(lookupOccurrence("AR").severity, "permanent", "conta encerrada");

    assert.equal(isWorthRetrying("transient"), true);
    assert.equal(isWorthRetrying("permanent"), false);
    assert.equal(needsIntervention("permanent"), true);
    assert.equal(needsIntervention("transient"), false);
  });

  it("an accepted payment needs nothing done to it", () => {
    assert.equal(lookupOccurrence("00").severity, "accepted");
    assert.equal(isWorthRetrying("accepted"), false);
    assert.equal(needsIntervention("accepted"), false);
  });

  it("an unrecognised code is never treated as success", () => {
    // Each bank adds codes beyond FEBRABAN's. Defaulting an unfamiliar one to success pays nothing
    // while reporting that it paid, which is the worst outcome available.
    const unknown = lookupOccurrence("ZZ");
    assert.equal(unknown.severity, "unknown");
    assert.equal(needsIntervention("unknown"), true);
    assert.equal(isWorthRetrying("unknown"), false);
    assert.match(unknown.description, /não reconhecido/);
  });

  it("the ten-character field holds up to five codes with no separator", () => {
    // Read as one ten-character code it matches nothing; read as five without trimming it reports
    // three phantom failures per line.
    assert.deepEqual(
      parseOccurrences("00        ").map((occurrence) => occurrence.code),
      ["00"],
    );
    assert.deepEqual(
      parseOccurrences("AEAR01    ").map((occurrence) => occurrence.code),
      ["AE", "AR", "01"],
    );
    assert.deepEqual(parseOccurrences("          "), []);
    assert.equal(parseOccurrences("AAABACADAE").length, 5, "the field holds five at most");
  });

  it("the worst code in a line decides the verdict", () => {
    // A line carrying both an acceptance and a rejection is not a success with a note attached.
    assert.equal(verdict(parseOccurrences("00        ")), "accepted");
    assert.equal(verdict(parseOccurrences("0001      ")), "transient");
    assert.equal(verdict(parseOccurrences("0001AR    ")), "permanent");
    assert.equal(verdict(parseOccurrences("00ZZ      ")), "unknown");
    assert.equal(verdict(parseOccurrences("01AR      ")), "permanent",
      "permanent outranks transient");
  });

  it("an empty occurrence field is unknown, not accepted", () => {
    assert.equal(verdict([]), "unknown");
  });

  it("every code in the table is two characters and uniquely mapped", () => {
    const codes = new Set<string>();
    for (const occurrence of allOccurrences()) {
      assert.equal(occurrence.code.length, 2, `${occurrence.code} is not two characters`);
      assert.equal(codes.has(occurrence.code), false, `${occurrence.code} appears twice`);
      codes.add(occurrence.code);
      assert.equal(lookupOccurrence(occurrence.code).description, occurrence.description);
    }
    assert.ok(codes.size > 25, "the table should cover the FEBRABAN set");
  });

  it("lookup is insensitive to case and padding, as the field arrives", () => {
    assert.equal(lookupOccurrence(" ar ").code, "AR");
    assert.equal(lookupOccurrence("ar").severity, "permanent");
  });
});
