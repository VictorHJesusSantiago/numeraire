/**
 * Working out what kind of Pix key a payer has typed, in the browser.
 *
 * The same rules as the Java core, and here for a reason worth stating: this is the only place the
 * duplication is justified. A payer typing a key wants to be told immediately what kind it is and
 * whether it looks wrong -- waiting for a round trip to find out a digit is missing makes the
 * field feel broken, and people abandon the transfer.
 *
 * The server checks again and the server's answer is the one that counts. This is a courtesy, not
 * a control.
 */

/** @typedef {"cpf"|"cnpj"|"email"|"phone"|"random"|"unknown"} PixKeyKind */

/**
 * @param {string} raw
 * @returns {PixKeyKind}
 */
export function classifyKey(raw) {
  const text = (raw ?? "").trim();
  if (text === "") {
    return "unknown";
  }

  if (text.length === 36 && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(text)) {
    return "random";
  }
  if (text.includes("@")) {
    return isEmailShaped(text) ? "email" : "unknown";
  }

  const digits = text.replace(/\D/g, "");

  if (text.startsWith("+")) {
    return digits.length >= 8 && digits.length <= 15 ? "phone" : "unknown";
  }
  if (!/^[\d.\-/()\s]+$/.test(text)) {
    return "unknown";
  }
  if (digits.length === 14) {
    return isValidCnpj(digits) ? "cnpj" : "unknown";
  }
  if (digits.length === 11) {
    // The one genuinely ambiguous case: eleven digits are a CPF if the check digits agree and a
    // mobile number otherwise. Nothing in the string can do better, which is why the app asks when
    // it matters.
    return isValidCpf(digits) ? "cpf" : "phone";
  }
  if (digits.length === 10) {
    return "phone";
  }
  return "unknown";
}

/**
 * What to tell the payer about the key they typed.
 *
 * @param {PixKeyKind} kind
 * @param {string} raw
 * @returns {string}
 */
export function describeKey(kind, raw) {
  switch (kind) {
    case "cpf":
      return "CPF";
    case "cnpj":
      return "CNPJ";
    case "email":
      return "E-mail";
    case "phone":
      return raw.trim().startsWith("+") ? "Telefone" : "Telefone (+55 será acrescentado)";
    case "random":
      return "Chave aleatória";
    default:
      return "Não reconhecemos essa chave";
  }
}

/**
 * @param {string} digits
 * @returns {boolean}
 */
export function isValidCpf(digits) {
  if (digits.length !== 11 || /^(\d)\1{10}$/.test(digits)) {
    return false;
  }
  for (const position of [9, 10]) {
    let sum = 0;
    let weight = position + 1;
    for (let i = 0; i < position; i++) {
      sum += Number(digits[i]) * weight--;
    }
    const remainder = sum % 11;
    const expected = remainder < 2 ? 0 : 11 - remainder;
    if (Number(digits[position]) !== expected) {
      return false;
    }
  }
  return true;
}

/**
 * @param {string} digits
 * @returns {boolean}
 */
export function isValidCnpj(digits) {
  if (digits.length !== 14 || /^(\d)\1{13}$/.test(digits)) {
    return false;
  }
  const weights = [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2];
  for (const position of [12, 13]) {
    let sum = 0;
    const offset = weights.length - position;
    for (let i = 0; i < position; i++) {
      sum += Number(digits[i]) * weights[i + offset];
    }
    const remainder = sum % 11;
    const expected = remainder < 2 ? 0 : 11 - remainder;
    if (Number(digits[position]) !== expected) {
      return false;
    }
  }
  return true;
}

/**
 * @param {string} value
 * @returns {boolean}
 */
function isEmailShaped(value) {
  const at = value.indexOf("@");
  if (at <= 0 || at !== value.lastIndexOf("@") || at === value.length - 1) {
    return false;
  }
  const domain = value.slice(at + 1);
  const dot = domain.indexOf(".");
  return dot > 0 && dot < domain.length - 1 && !/\s/.test(value);
}
