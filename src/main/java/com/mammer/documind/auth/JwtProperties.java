package com.mammer.documind.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * @param secret base64-encoded HMAC key, at least 32 bytes. Left empty, a random key is generated at startup,
 *               which is fine for local runs (tokens just stop working after a restart) and wrong for production.
 */
@ConfigurationProperties("documind.jwt")
public record JwtProperties(String secret, String issuer, Duration ttl) {

    public JwtProperties {
        if (issuer == null || issuer.isBlank()) {
            issuer = "documind";
        }
        if (ttl == null) {
            ttl = Duration.ofHours(1);
        }
    }
}
