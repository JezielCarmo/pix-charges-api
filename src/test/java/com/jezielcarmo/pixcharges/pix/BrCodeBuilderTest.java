package com.jezielcarmo.pixcharges.pix;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BrCodeBuilderTest {

    @Test
    void reproducesTheStaticExampleFromTheCentralBankManual() {
        // Exemplo do Manual de Padrões para Iniciação do Pix (Banco Central)
        String expected = "00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-426655440000"
                + "5204000053039865802BR5913Fulano de Tal6008BRASILIA62070503***63041D3D";

        String brCode = BrCodeBuilder.builder()
                .pixKey("123e4567-e12b-12d1-a456-426655440000")
                .merchantName("Fulano de Tal")
                .merchantCity("BRASILIA")
                .build();

        assertThat(brCode).isEqualTo(expected);
    }

    @Test
    void includesAmountWithTwoDecimalsAndTxid() {
        String brCode = BrCodeBuilder.builder()
                .pixKey("chave@exemplo.com")
                .merchantName("Loja Exemplo")
                .merchantCity("Goiania")
                .amount(new BigDecimal("10.5"))
                .txid("ABC123")
                .build();

        assertThat(brCode).contains("540510.50").contains("0506ABC123");
        assertCrcIsValid(brCode);
    }

    @Test
    void removesAccentsAndTruncatesNameAndCity() {
        String brCode = BrCodeBuilder.builder()
                .pixKey("chave")
                .merchantName("Mercadinho e Padaria São João do Araguaia")
                .merchantCity("São José dos Campos")
                .build();

        assertThat(brCode)
                .contains("5924Mercadinho e Padaria Sao6015")
                .contains("6015Sao Jose dos Ca62");
        assertCrcIsValid(brCode);
    }

    @Test
    void rejectsMissingKey() {
        assertThatThrownBy(() -> BrCodeBuilder.builder().merchantName("A").merchantCity("B").build())
                .isInstanceOf(NullPointerException.class);
    }

    private static void assertCrcIsValid(String brCode) {
        String withoutCrc = brCode.substring(0, brCode.length() - 4);
        assertThat(brCode.substring(brCode.length() - 4)).isEqualTo(Crc16.hex(withoutCrc));
    }
}
