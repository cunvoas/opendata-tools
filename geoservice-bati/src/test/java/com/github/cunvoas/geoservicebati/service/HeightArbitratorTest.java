package com.github.cunvoas.geoservicebati.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.github.cunvoas.geoservicebati.model.HeightSourceEnum;
import com.github.cunvoas.geoservicebati.service.HeightArbitrator.ArbitratedHeight;

/**
 * Tests d'arbitrage des hauteurs : précédence, heuristique, absence et configuration OSM.
 */
class HeightArbitratorTest {

    /** Arbitre configuré avec BDNB prioritaire. */
    private final HeightArbitrator bdnbFirst = new HeightArbitrator("BDNB", 3.0);

    /**
     * BDNB gagne quand les deux sources fournissent une hauteur.
     */
    @Test
    void bdnbPrecedenceWinsWhenBothPresent() {
        ArbitratedHeight r = bdnbFirst.arbitrate(15.0, 4, 12.0, 3);
        assertEquals(new BigDecimal("15.00"), r.heightM());
        assertEquals(4, r.levels());
        assertEquals(HeightSourceEnum.BDNB, r.source());
    }

    /**
     * OSM est utilisé si BDNB n'a pas de hauteur.
     */
    @Test
    void osmUsedWhenBdnbHasNoHeight() {
        ArbitratedHeight r = bdnbFirst.arbitrate(null, 4, 12.0, 3);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(HeightSourceEnum.OSM, r.source());
    }

    /**
     * L'heuristique niveaux × 3 m s'applique quand seule la hauteur manque.
     */
    @Test
    void heuristicAppliedWhenOnlyLevelsPresent() {
        ArbitratedHeight r = bdnbFirst.arbitrate(0.0, 4, null, null);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(4, r.levels());
        assertEquals(HeightSourceEnum.HEURISTIQUE, r.source());
    }

    /**
     * Une donnée absente reste null avec la provenance ABSENT, jamais 0 m.
     */
    @Test
    void absentNeverZero() {
        ArbitratedHeight r = bdnbFirst.arbitrate(null, null, 0.0, 0);
        assertNull(r.heightM());
        assertNull(r.levels());
        assertEquals(HeightSourceEnum.ABSENT, r.source());
    }

    /**
     * La précédence OSM peut être configurée.
     */
    @Test
    void osmPrecedenceCanBeConfigured() {
        HeightArbitrator osmFirst = new HeightArbitrator("OSM", 3.0);
        ArbitratedHeight r = osmFirst.arbitrate(15.0, 4, 12.0, 3);
        assertEquals(new BigDecimal("12.00"), r.heightM());
        assertEquals(HeightSourceEnum.OSM, r.source());
    }
}
