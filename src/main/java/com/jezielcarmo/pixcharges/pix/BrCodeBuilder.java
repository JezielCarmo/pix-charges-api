package com.jezielcarmo.pixcharges.pix;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Objects;

/**
 * Monta o "Pix copia e cola" (BR Code) no formato EMV-MPM: uma sequência de
 * campos ID + tamanho (2 dígitos) + valor, finalizada pelo CRC16 do payload.
 *
 * <pre>
 * 00 Payload Format Indicator ("01")
 * 26 Merchant Account Information
 *    00 GUI ("br.gov.bcb.pix")
 *    01 chave Pix
 *    02 descrição (opcional)
 * 52 Merchant Category Code ("0000")
 * 53 moeda (986 = BRL)
 * 54 valor (opcional)
 * 58 país ("BR")
 * 59 nome do recebedor (até 25)
 * 60 cidade (até 15)
 * 62 dados adicionais
 *    05 txid
 * 63 CRC16
 * </pre>
 */
public final class BrCodeBuilder {

    private static final String GUI = "br.gov.bcb.pix";

    private String pixKey;
    private String merchantName;
    private String merchantCity;
    private String txid = "***";
    private BigDecimal amount;
    private String description;

    public static BrCodeBuilder builder() {
        return new BrCodeBuilder();
    }

    public BrCodeBuilder pixKey(String pixKey) {
        this.pixKey = pixKey;
        return this;
    }

    public BrCodeBuilder merchantName(String merchantName) {
        this.merchantName = merchantName;
        return this;
    }

    public BrCodeBuilder merchantCity(String merchantCity) {
        this.merchantCity = merchantCity;
        return this;
    }

    public BrCodeBuilder txid(String txid) {
        this.txid = txid;
        return this;
    }

    public BrCodeBuilder amount(BigDecimal amount) {
        this.amount = amount;
        return this;
    }

    public BrCodeBuilder description(String description) {
        this.description = description;
        return this;
    }

    public String build() {
        Objects.requireNonNull(pixKey, "pixKey é obrigatória");
        Objects.requireNonNull(merchantName, "merchantName é obrigatório");
        Objects.requireNonNull(merchantCity, "merchantCity é obrigatória");

        String accountInfo = field("00", GUI) + field("01", pixKey);
        if (description != null && !description.isBlank()) {
            accountInfo += field("02", sanitize(description, 72));
        }

        StringBuilder payload = new StringBuilder()
                .append(field("00", "01"))
                .append(field("26", accountInfo))
                .append(field("52", "0000"))
                .append(field("53", "986"));
        if (amount != null) {
            payload.append(field("54", amount.setScale(2, RoundingMode.HALF_UP).toPlainString()));
        }
        payload.append(field("58", "BR"))
                .append(field("59", sanitize(merchantName, 25)))
                .append(field("60", sanitize(merchantCity, 15)))
                .append(field("62", field("05", txid)))
                .append("6304");

        return payload + Crc16.hex(payload.toString());
    }

    private static String field(String id, String value) {
        if (value.length() > 99) {
            throw new IllegalArgumentException("Campo " + id + " excede 99 caracteres");
        }
        return id + String.format("%02d", value.length()) + value;
    }

    /** Remove acentos e caracteres fora do ASCII imprimível e corta no limite do campo. */
    static String sanitize(String value, int maxLength) {
        String ascii = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^\\x20-\\x7E]", "")
                .trim();
        return ascii.length() > maxLength ? ascii.substring(0, maxLength).trim() : ascii;
    }
}
