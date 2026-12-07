package com.jezielcarmo.pixcharges.pix;

import java.nio.charset.StandardCharsets;

/**
 * CRC16-CCITT-FALSE (polinômio 0x1021, valor inicial 0xFFFF), exigido pelo
 * Manual de Padrões para Iniciação do Pix para o campo 63 do BR Code.
 */
public final class Crc16 {

    private static final int POLYNOMIAL = 0x1021;
    private static final int INITIAL = 0xFFFF;

    private Crc16() {
    }

    public static int compute(String payload) {
        int crc = INITIAL;
        for (byte b : payload.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc & 0x8000) != 0 ? (crc << 1) ^ POLYNOMIAL : crc << 1;
                crc &= 0xFFFF;
            }
        }
        return crc;
    }

    /** CRC formatado como 4 dígitos hexadecimais maiúsculos, como no BR Code. */
    public static String hex(String payload) {
        return String.format("%04X", compute(payload));
    }
}
