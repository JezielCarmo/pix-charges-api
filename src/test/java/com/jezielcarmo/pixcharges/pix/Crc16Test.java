package com.jezielcarmo.pixcharges.pix;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Crc16Test {

    @Test
    void matchesStandardCheckValueForCcittFalse() {
        // Valor de verificação oficial do CRC-16/CCITT-FALSE para "123456789"
        assertThat(Crc16.compute("123456789")).isEqualTo(0x29B1);
    }

    @Test
    void formatsAsFourUppercaseHexDigits() {
        assertThat(Crc16.hex("123456789")).isEqualTo("29B1");
        assertThat(Crc16.hex("")).isEqualTo("FFFF");
    }
}
