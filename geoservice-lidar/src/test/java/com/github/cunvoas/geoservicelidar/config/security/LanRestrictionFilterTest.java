package com.github.cunvoas.geoservicelidar.config.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Vérifie le filtrage réseau LAN par plages CIDR.
 */
class LanRestrictionFilterTest {

    /** Plages autorisées de test. */
    private final List<String> cidrs = List.of("127.0.0.0/8", "10.0.0.0/8", "192.168.0.0/16");

    /**
     * Les adresses privées et loopback sont acceptées.
     */
    @Test
    void privateLanAddressAllowed() {
        assertTrue(LanRestrictionFilter.isAllowed("192.168.1.42", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("10.20.30.40", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("127.0.0.1", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("::1", cidrs));
    }

    /**
     * Les adresses publiques, hors plage ou invalides sont refusées.
     */
    @Test
    void publicAddressRejected() {
        assertFalse(LanRestrictionFilter.isAllowed("8.8.8.8", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed("172.16.0.1", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed("bad-ip", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed(null, cidrs));
    }
}
