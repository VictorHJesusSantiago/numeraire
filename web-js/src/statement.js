/**
 * Rendering an account statement, and running its balance backwards.
 *
 * The running balance is the interesting part. A statement is shown newest first and the balance
 * on each line is the balance *after* that movement -- so working forwards from an opening figure
 * means either reversing the list twice or holding the whole thing in memory to reverse the
 * result. Running backwards from the closing balance, which is the number already on the screen,
 * needs neither.
 *
 * The arithmetic is the mirror of the forward pass: a credit made the balance go up, so the
 * balance before it is the balance after minus the credit. Getting that sign backwards produces a
 * statement whose lines are individually plausible and whose oldest balance is wrong by twice the
 * total movement, which nobody notices until a customer adds it up.
 */

/**
 * @typedef {{ date: string, description: string, side: "D"|"C", minorUnits: bigint }} Movement
 */

/**
 * The lines of a statement, newest first, each with the balance after it.
 *
 * @param {readonly Movement[]} movements newest last, as they come from the ledger
 * @param {bigint} closingBalance the balance after the most recent movement
 * @returns {{ movement: Movement, balanceAfter: bigint }[]}
 */
export function withRunningBalance(movements, closingBalance) {
  const lines = [];
  let balance = closingBalance;

  for (let i = movements.length - 1; i >= 0; i--) {
    const movement = movements[i];
    lines.push({ movement, balanceAfter: balance });
    // Step back over this movement to get the balance the previous line closed at.
    balance = movement.side === "C"
      ? balance - movement.minorUnits
      : balance + movement.minorUnits;
  }
  return lines;
}

/**
 * The opening balance a statement period started from.
 *
 * @param {readonly Movement[]} movements
 * @param {bigint} closingBalance
 * @returns {bigint}
 */
export function openingBalance(movements, closingBalance) {
  let balance = closingBalance;
  for (const movement of movements) {
    balance = movement.side === "C"
      ? balance - movement.minorUnits
      : balance + movement.minorUnits;
  }
  return balance;
}

/**
 * Formats centavos as a Brazilian amount, without a currency symbol.
 *
 * @param {bigint} minorUnits
 * @returns {string}
 */
export function formatAmount(minorUnits) {
  const negative = minorUnits < 0n;
  const raw = (negative ? -minorUnits : minorUnits).toString().padStart(3, "0");
  const whole = raw.slice(0, raw.length - 2);
  const cents = raw.slice(raw.length - 2);

  let grouped = "";
  for (let i = 0; i < whole.length; i++) {
    if (i > 0 && (whole.length - i) % 3 === 0) {
      grouped += ".";
    }
    grouped += whole[i];
  }
  return `${negative ? "-" : ""}${grouped},${cents}`;
}

/**
 * Formats an ISO date as `dd/mm`.
 *
 * @param {string} isoDate
 * @returns {string}
 */
export function formatDate(isoDate) {
  const [, month, day] = isoDate.split("-");
  return `${day}/${month}`;
}

/**
 * Escapes text for insertion into HTML.
 *
 * A statement carries a description that came from another party -- a Pix payer chooses what the
 * remittance line says -- so it is attacker-controlled text arriving in a page. The ampersand is
 * replaced first, or the ampersand of an escaped bracket is escaped again and the markup reappears.
 *
 * @param {string} text
 * @returns {string}
 */
export function escapeHtml(text) {
  return String(text)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/**
 * The statement as table rows, newest first.
 *
 * @param {readonly Movement[]} movements
 * @param {bigint} closingBalance
 * @returns {string}
 */
export function renderStatement(movements, closingBalance) {
  return withRunningBalance(movements, closingBalance)
    .map(({ movement, balanceAfter }) => {
      const sign = movement.side === "D" ? "-" : "+";
      const cssClass = movement.side === "D" ? "d" : "c";
      return (
        "<tr>" +
        `<td>${escapeHtml(formatDate(movement.date))}</td>` +
        `<td>${escapeHtml(movement.description)}</td>` +
        `<td class="amount ${cssClass}">${sign} ${formatAmount(movement.minorUnits)}</td>` +
        `<td class="running">${formatAmount(balanceAfter)}</td>` +
        "</tr>"
      );
    })
    .join("\n");
}
