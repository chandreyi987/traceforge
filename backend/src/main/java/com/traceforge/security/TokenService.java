package com.traceforge.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TokenService {
    private final byte[] secret;
    public TokenService(@Value("${traceforge.auth.secret}") String secret) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length < 32) throw new IllegalArgumentException("TRACEFORGE_AUTH_SECRET must be at least 32 characters");
    }
    public String issue(UUID userId, String email) {
        String body = userId + "|" + email + "|" + (System.currentTimeMillis() + 86_400_000L);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(body.getBytes(StandardCharsets.UTF_8)) + "." + sign(body);
    }
    public Optional<Principal> verify(String token) {
        try {
            String[] parts = token.split("\\.");
            String body = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            if (!java.security.MessageDigest.isEqual(sign(body).getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))) return Optional.empty();
            String[] values = body.split("\\|");
            if (Long.parseLong(values[2]) < System.currentTimeMillis()) return Optional.empty();
            return Optional.of(new Principal(UUID.fromString(values[0]), values[1]));
        } catch (Exception ignored) { return Optional.empty(); }
    }
    private String sign(String body) {
        try { Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret, "HmacSHA256")); return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    public record Principal(UUID userId, String email) {}
}
