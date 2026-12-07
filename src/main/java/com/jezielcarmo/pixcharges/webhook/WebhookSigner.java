package com.jezielcarmo.pixcharges.webhook;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Assina o corpo do webhook com HMAC-SHA256 sobre "timestamp.corpo".
 * Incluir o timestamp na assinatura impede que um webhook capturado seja
 * reenviado depois (replay): quem recebe recusa timestamps antigos.
 */
public final class WebhookSigner {

    private final byte[] secret;

    public WebhookSigner(String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(long timestampSeconds, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] digest = mac.doFinal((timestampSeconds + "." + body).getBytes(StandardCharsets.UTF_8));
            return "sha256=" + HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Verificação em tempo constante, como o lado que recebe o webhook deve fazer. */
    public boolean verify(long timestampSeconds, String body, String signature) {
        byte[] expected = sign(timestampSeconds, body).getBytes(StandardCharsets.UTF_8);
        byte[] received = signature.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, received);
    }
}
