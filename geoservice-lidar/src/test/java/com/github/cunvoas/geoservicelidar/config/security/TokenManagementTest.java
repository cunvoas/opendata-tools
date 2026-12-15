package com.github.cunvoas.geoservicelidar.config.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class TokenManagementTest {

    private TokenManagement tokenManagement;

    @BeforeEach
    void setUp() {
        tokenManagement = new TokenManagement();
        ReflectionTestUtils.setField(tokenManagement, "tokenSecret",
                "Y2hhbmdlci1jZWNpLXNlY3JldC1saWRhci1hcHAtMTIzNDU=");
        ReflectionTestUtils.setField(tokenManagement, "tokenExpirationMillis", 60_000L);
    }

    @Test
    void generatedTokenIsValidAndTamperingFails() {
        String token = tokenManagement.getValidToken();
        assertTrue(tokenManagement.isTokenValid(token));
        assertFalse(tokenManagement.isTokenValid(token + "AA"));
        assertFalse(tokenManagement.isTokenValid("not-a-token"));
        assertFalse(tokenManagement.isTokenValid(null));
    }
}
