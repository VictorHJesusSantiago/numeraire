package com.numeraire.pix;

import java.nio.charset.StandardCharsets;

/**
 * CRC-16/CCITT-FALSE, the checksum the EMV QR specification puts at the end of a BR Code.
 *
 * <p>Four parameters define a CRC and getting any one of them wrong produces a checksum that is
 * plausible, stable, and rejected by every other implementation. This one is polynomial 0x1021,
 * initial value 0xFFFF, no reflection of input or output, and no final xor. The name
 * "CCITT-FALSE" exists precisely because an earlier, widely copied description of "CCITT" used an
 * initial value of zero, and the two disagree on every input.
 *
 * <p>It is not a security measure and is not meant to be one. It catches the QR code being
 * misread -- a smudge, a partial scan, a character dropped in transcription -- before the payer is
 * shown an amount and a name that were never in the original.
 */
public final class Crc16 {

    private static final int POLYNOMIAL = 0x1021;
    private static final int INITIAL = 0xFFFF;

    private Crc16() {
    }

    /** The checksum of the given bytes. */
    public static int compute(byte[] data) {
        int crc = INITIAL;
        for (byte datum : data) {
            crc ^= (datum & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                if ((crc & 0x8000) != 0) {
                    crc = (crc << 1) ^ POLYNOMIAL;
                } else {
                    crc <<= 1;
                }
                crc &= 0xFFFF;
            }
        }
        return crc;
    }

    /**
     * The checksum of the text, which for a BR Code is always ASCII.
     *
     * <p>The payload is restricted to ASCII by the specification, and a name carrying an accent is
     * meant to be transliterated before it gets here. Encoding as UTF-8 rather than a platform
     * default means a payload that does slip through produces the same checksum everywhere rather
     * than one that depends on the machine that generated it.
     */
    public static int compute(String text) {
        return compute(text.getBytes(StandardCharsets.UTF_8));
    }

    /** The four upper-case hexadecimal digits that go into the payload. */
    public static String hex(String text) {
        return String.format("%04X", compute(text));
    }
}
