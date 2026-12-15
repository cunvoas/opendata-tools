package com.github.cunvoas.geoservicelidar.config.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class LanRestrictionFilterTest {

    private final List<String> cidrs = List.of("127.0.0.0/8", "10.0.0.0/8", "192.168.0.0/16");

    @Test
    void privateLanAddressAllowed() {
        assertTrue(LanRestrictionFilter.isAllowed("192.168.1.42", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("10.20.30.40", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("127.0.0.1", cidrs));
        assertTrue(LanRestrictionFilter.isAllowed("::1", cidrs));
    }

    @Test
    void publicAddressRejected() {
        assertFalse(LanRestrictionFilter.isAllowed("8.8.8.8", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed("172.16.0.1", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed("bad-ip", cidrs));
        assertFalse(LanRestrictionFilter.isAllowed(null, cidrs));
    }
}
