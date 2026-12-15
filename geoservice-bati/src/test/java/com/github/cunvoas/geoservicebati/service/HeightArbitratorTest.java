package com.github.cunvoas.geoservicebati.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.github.cunvoas.geoservicebati.model.HeightSourceEnum;
import com.github.cunvoas.geoservicebati.service.HeightArbitrator.ArbitratedHeight;

class HeightArbitratorTest {

    private final HeightArbitrator bdnbFirst = new HeightArbitrator("BDNB", 3.0);

    @Test
    void bdnbPrecedenceWinsWhenBothPresent() {
        ArbitratedHeight r = bdnbFirst.arbitrate(15.0, 4, 12.0, 3);
        assertEquals(new BigDecimal("15.00"), r.heightM());
        assertEquals(4, r.levels());
        assertEquals(HeightSourceEnum.BDNB, r.source());
    }

    @Test
    void osmUsedWhenBdnbHasNoHeight() {
        ArbitratedHeight r = bdnbFirst.arbitrate(null, 4, 12.0, 3);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(HeightSourceEnum.OSM, r.source());
    }

    @Test
    void heuristicAppliedWhenOnlyLevelsPresent() {
        ArbitratedHeight r = bdnbFirst.arbitrate(0.0, 4, null, null);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(4, r.levels());
        assertEquals(HeightSourceEnum.HEURISTIQUE, r.source());
    }

    @Test
    void absentNeverZero() {
        ArbitratedHeight r = bdnbFirst.arbitrate(null, null, 0.0, 0);
        assertNull(r.heightM());
        assertNull(r.levels());
        assertEquals(HeightSourceEnum.ABSENT, r.source());
    }

    @Test
    void osmPrecedenceCanBeConfigured() {
        HeightArbitrator osmFirst = new HeightArbitrator("OSM", 3.0);
        ArbitratedHeight r = osmFirst.arbitrate(15.0, 4, 12.0, 3);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(HeightSourceEnum.OSM, r.source());
    }
}
