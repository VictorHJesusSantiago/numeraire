# numeraire — web

Internet banking in plain JavaScript. No framework, no build step, no dependencies: the page is
`<script type="module">` and the files in `src/`, and it opens straight from the filesystem.

```bash
node --test "tests/*.test.js"   # 32 tests
open index.html                  # or double-click it
```

The modules are pure functions over plain data, so they are tested in Node without a browser or a
DOM implementation. The only part that touches the DOM is `attachMoneyInput`, and it is deliberately
thin.

## The currency field

Every Brazilian internet banking screen has one and most get it wrong.

The behaviour people expect is not "a text box that accepts numbers". It is a field that **fills
from the right**: typing 1, then 2, then 3 gives `R$ 0,01`, `R$ 0,12`, `R$ 1,23`. The decimal
separator is never typed, because there is nowhere for the cursor to go.

That framing is what makes it correct. **The state is an integer number of centavos**; the string
is a rendering of it; every keystroke transforms the integer. The usual implementation keeps the
string as state and patches it up after each edit, which is where the familiar bugs come from:

- a cursor that jumps to the end unpredictably
- a comma that can be deleted, leaving `R$ 12345`
- a paste that produces `R$ 1,2,3`
- backspace over the separator doing nothing, or deleting it, or moving the caret somewhere strange

None of those are reachable here, because there is no string to corrupt. Pasting `R$ 1.234,56`,
`1234.56`, `1234,56` or `123456` gives the same value: the digits in order are the amount in
centavos, which is the same answer for every form.

The cursor is forced to the end after every change. That would be wrong almost anywhere else and is
right here, because the field fills from the right and there is no other meaningful position.

Grouping is built by hand rather than through `Intl.NumberFormat`, so the field looks the same on
every machine rather than following whatever ICU data the browser shipped with.

## The statement

The running balance is computed **backwards** from the closing figure, which is the number already
on the screen. A statement is shown newest first and each line carries the balance *after* its
movement, so working forwards from an opening balance means reversing the list twice.

The arithmetic is the mirror of the forward pass, and getting the sign backwards produces a
statement whose lines are individually plausible and whose oldest balance is wrong by twice the
total movement — which nobody notices until a customer adds it up. There is a property test that
each line follows from the one before it.

Descriptions are escaped. A Pix payer chooses what the remittance line says, so it is
attacker-controlled text arriving in a page, and there is a test that `<img src=x onerror=...>`
comes out inert. The ampersand is replaced first, or the ampersand of an escaped bracket is escaped
again and the markup reappears.

## The Pix key field

The same rules as the Java core, duplicated deliberately: a payer typing a key wants to be told
immediately what kind it is and whether it looks wrong. Waiting for a round trip to discover a
missing digit makes the field feel broken and people abandon the transfer.

The server checks again and the server's answer is the one that counts. This is a courtesy, not a
control — and the CPF and CNPJ check digits are tested against the same vectors the Java tests use,
so the two cannot drift apart.

Eleven digits that fail the CPF checksum are read as a phone number. That is the one genuinely
ambiguous case in the scheme, and nothing in the string can do better.

## Layout

```
src/
  money-input.js   the currency field: an integer wearing a mask
  pix-key.js       key classification and the CPF and CNPJ check digits
  statement.js     the backwards running balance, formatting, escaping
tests/
index.html         the page
```
