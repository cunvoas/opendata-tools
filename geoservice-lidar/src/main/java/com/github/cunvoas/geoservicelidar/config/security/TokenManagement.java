package com.github.cunvoas.geoservicelidar.config.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * Jeton anti-rejeu HMAC-SHA256 (même mécanisme que l'application isochrone).
 */
@Slf4j
@Component
public class TokenManagement {

    @Value("${application.lidar.security.token.expiration-ms:900000}")
    private long tokenExpirationMillis;

    @Value("${application.lidar.security.token.secret}")
    private String tokenSecret;

    /**
     * Génère un jeton signé HMAC-SHA256 valide pour la durée configurée.
     *
     * @return jeton base64 horodaté
     */
    public String getValidToken() {
        String now = String.valueOf(System.currentTimeMillis());
        try {
            return Base64.getEncoder().encodeToString((now + "." + hmac(now)).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("HMAC error", e);
            return now;
        }
    }

    /**
     * Valide un jeton : signature HMAC et expiration.
     *
     * @param token jeton à contrôler
     * @return vrai si le jeton est valide et non expiré
     */
    public boolean isTokenValid(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
            String[] parts = decoded.split("\\.", 2);
            if (parts.length != 2) {
                return false;
            }
            String expected = hmac(parts[0]);
            if (!MessageDigest.isEqual(parts[1].getBytes(StandardCharsets.UTF_8),
                    expected.getBytes(StandardCharsets.UTF_8))) {
                return false;
            }
            long tokenTime = Long.parseLong(parts[0]);
            return System.currentTimeMillis() < Math.addExact(tokenTime, tokenExpirationMillis);
        } catch (Exception e) {
            log.warn("Token validation error: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Calcule le HMAC-SHA256 des données avec le secret configuré.
     *
     * @param data données à signer
     * @return signature base64
     * @throws Exception en cas d'erreur cryptographique
     */
    private String hmac(String data) throws Exception {
        byte[] keyBytes = Base64.getDecoder().decode(tokenSecret);
        SecretKeySpec key = new SecretKeySpec(keyBytes, "HmacSHA256");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }
}
