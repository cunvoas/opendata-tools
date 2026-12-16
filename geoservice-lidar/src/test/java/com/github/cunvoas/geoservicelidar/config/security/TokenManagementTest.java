package com.github.cunvoas.geoservicelidar.config.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Vérifie la génération, la validation et l'altération du jeton HMAC.
 */
class TokenManagementTest {

    private TokenManagement tokenManagement;

    /**
     * Prépare un gestionnaire de jetons avec un secret et une durée de test.
     */
    @BeforeEach
    void setUp() {
        tokenManagement = new TokenManagement();
        ReflectionTestUtils.setField(tokenManagement, "tokenSecret",
                "Y2hhbmdlci1jZWNpLXNlY3JldC1saWRhci1hcHAtMTIzNDU=");
        ReflectionTestUtils.setField(tokenManagement, "tokenExpirationMillis", 60_000L);
    }

    /**
     * Un jeton fraîchement généré est valide ; toute altération est rejetée.
     */
    @Test
    void generatedTokenIsValidAndTamperingFails() {
        String token = tokenManagement.getValidToken();
        assertTrue(tokenManagement.isTokenValid(token));
        assertFalse(tokenManagement.isTokenValid(token + "AA"));
        assertFalse(tokenManagement.isTokenValid("not-a-token"));
        assertFalse(tokenManagement.isTokenValid(null));
    }
}
