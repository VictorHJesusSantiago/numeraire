import { strict as assert } from "node:assert";
import { describe, it } from "node:test";

import {
  assertSafeToSend,
  decide,
  escapeHtml,
  isQuietHour,
  maskTail,
  NotificationError,
  render,
  securityChangeRecipients,
  type Notification,
  type Preferences,
} from "../src/notify.ts";

/** Midday UTC, which is 09:00 in São Paulo. */
const MIDDAY = Math.floor(Date.parse("2026-03-10T12:00:00Z") / 1000);
/** 02:00 UTC, which is 23:00 the previous day in São Paulo. */
const LATE = Math.floor(Date.parse("2026-03-11T02:00:00Z") / 1000);

const PREFERENCES: Preferences = {
  customerId: "cus-ana",
  muted: [],
  quietFrom: 22,
  quietTo: 7,
  timezoneOffsetMinutes: -180,
};

function notification(overrides: Partial<Notification> = {}): Notification {
  return {
    customerId: "cus-ana",
    event: "pix.sent",
    severity: "TRANSACTIONAL",
    channels: ["PUSH", "EMAIL"],
    title: "Pix enviado",
    body: "Voce enviou R$ 38,50 para Padaria Aurora",
    at: MIDDAY,
    ...overrides,
  };
}

describe("what a notification may carry", () => {
  it("a full card number is refused", () => {
    // A push is readable on a locked screen and an SMS by whoever holds the phone -- which, in a
    // device theft, is the attacker.
    assert.throws(
      () => assertSafeToSend(notification({ body: "Compra no cartao 4111111111111111" })),
      NotificationError,
    );
  });

  it("a full CPF is refused", () => {
    assert.throws(
      () => assertSafeToSend(notification({ body: "Pix para o CPF 52998224725" })),
      NotificationError,
    );
  });

  it("a one-time code is refused", () => {
    assert.throws(
      () => assertSafeToSend(notification({ body: "Seu codigo: 483920" })),
      NotificationError,
    );
    assert.throws(
      () => assertSafeToSend(notification({ body: "Altere sua senha agora" })),
      NotificationError,
    );
  });

  it("a masked number passes", () => {
    assert.doesNotThrow(() =>
      assertSafeToSend(notification({ body: "Compra no cartao ****1111" })),
    );
    assert.equal(maskTail("4111 1111 1111 1111"), "****1111");
    assert.equal(maskTail("529.982.247-25"), "****4725");
    assert.equal(maskTail("12"), "**");
  });

  it("an ordinary transaction message passes", () => {
    assert.doesNotThrow(() => assertSafeToSend(notification()));
  });
});

describe("whether to send", () => {
  it("a security notification ignores every preference", () => {
    // A customer who silenced notifications did not consent to being robbed quietly.
    const silenced: Preferences = { ...PREFERENCES, muted: ["PUSH", "EMAIL", "SMS", "IN_APP"] };
    const decision = decide(
      notification({ severity: "SECURITY", event: "device.new", at: LATE }),
      silenced,
      500,
    );

    assert.equal(decision.send, true);
    assert.deepEqual(decision.send === true ? decision.channels : [], ["PUSH", "EMAIL"]);
  });

  it("a security notification ignores the rate limit too", () => {
    // A limiter drops the alert during exactly the burst that indicates an attack.
    const decision = decide(
      notification({ severity: "SECURITY" }),
      PREFERENCES,
      10_000,
    );
    assert.equal(decision.send, true);
  });

  it("a muted channel is dropped and the rest still go", () => {
    const decision = decide(
      notification(),
      { ...PREFERENCES, muted: ["PUSH"] },
      0,
    );

    assert.equal(decision.send, true);
    assert.deepEqual(decision.send === true ? decision.channels : [], ["EMAIL"]);
  });

  it("every channel muted means nothing is sent", () => {
    const decision = decide(notification(), { ...PREFERENCES, muted: ["PUSH", "EMAIL"] }, 0);
    assert.equal(decision.send, false);
  });

  it("quiet hours hold informational notifications and not transactional ones", () => {
    const informational = decide(
      notification({ severity: "INFORMATIONAL", at: LATE }),
      PREFERENCES,
      0,
    );
    assert.equal(informational.send, false);

    const transactional = decide(notification({ at: LATE }), PREFERENCES, 0);
    assert.equal(transactional.send, true, "a transaction alert is not marketing");
  });

  it("a quiet window that wraps midnight actually silences", () => {
    // 22 to 7 is the normal case, and the naive comparison silences nothing at all for it.
    assert.equal(isQuietHour(LATE, PREFERENCES), true, "23:00 local");
    assert.equal(isQuietHour(MIDDAY, PREFERENCES), false, "09:00 local");

    const daytimeWindow: Preferences = { ...PREFERENCES, quietFrom: 9, quietTo: 17 };
    assert.equal(isQuietHour(MIDDAY, daytimeWindow), true);
    assert.equal(isQuietHour(LATE, daytimeWindow), false);
  });

  it("no quiet window means never quiet", () => {
    const always: Preferences = { customerId: "c", muted: [], timezoneOffsetMinutes: -180 };
    assert.equal(isQuietHour(LATE, always), false);
  });

  it("the rate limit stops routine noise", () => {
    assert.equal(decide(notification(), PREFERENCES, 19).send, true);
    assert.equal(decide(notification(), PREFERENCES, 20).send, false);
  });
});

describe("where a security change goes", () => {
  it("to the old address as well as the new one", () => {
    // Notifying only the new address tells the attacker and nobody else. It is the failure mode of
    // every account-takeover flow that does not do this.
    assert.deepEqual(
      securityChangeRecipients("ana@old.com", "attacker@new.com"),
      ["attacker@new.com", "ana@old.com"],
    );
  });

  it("only once when the address did not change", () => {
    assert.deepEqual(securityChangeRecipients("ana@old.com", "ana@old.com"), ["ana@old.com"]);
    assert.deepEqual(securityChangeRecipients(undefined, "ana@new.com"), ["ana@new.com"]);
  });
});

describe("templates", () => {
  it("every substitution is escaped, because a payer chooses the text", () => {
    // A template engine that interpolates raw values into an HTML email hands that payer the
    // customer's inbox.
    const rendered = render("<p>Recebido de {{name}}</p>", {
      name: '<img src=x onerror="alert(1)">',
    });

    assert.ok(!rendered.includes("<img"), rendered);
    assert.ok(rendered.includes("&lt;img"), rendered);
  });

  it("a missing value is an error rather than an empty gap", () => {
    // An email reading "Voce enviou  para " went out because a value was silently undefined.
    assert.throws(() => render("Voce enviou {{amount}} para {{name}}", { amount: "R$ 10,00" }),
      NotificationError);
  });

  it("plain values pass through", () => {
    assert.equal(
      render("Voce enviou {{amount}} para {{name}}", {
        amount: "R$ 38,50",
        name: "Padaria Aurora",
      }),
      "Voce enviou R$ 38,50 para Padaria Aurora",
    );
  });

  it("the ampersand is escaped first", () => {
    assert.equal(escapeHtml("Smith & Sons <Ltda>"), "Smith &amp; Sons &lt;Ltda&gt;");
    assert.equal(escapeHtml("&lt;"), "&amp;lt;");
  });
});
