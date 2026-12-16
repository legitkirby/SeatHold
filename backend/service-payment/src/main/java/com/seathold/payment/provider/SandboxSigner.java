package com.seathold.payment.provider;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * HMAC-SHA256 helper backing the SANDBOX callback scheme.
 *
 * <p>A real provider signs its webhook with its own key/certificate. In sandbox there is no such
 * key, so the caller signs the raw request body with {@code payment.secret} and sends the Base64
 * result in the {@code X-Sandbox-Signature} header.</p>
 */
public final class SandboxSigner {
    private SandboxSigner() {}

    public static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot sign sandbox body", e);
        }
    }

    /** Constant-time comparison so a wrong signature leaks no timing information. */
    public static boolean verify(String secret, String body, String signature) {
        if (signature == null || body == null) {
            return false;
        }
        return MessageDigest.isEqual(
                sign(secret, body).getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }
}
