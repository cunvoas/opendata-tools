package com.github.cunvoas.geoservicebati.controller.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicebati.controller.rest.BatiReadController.ReadResponse;
import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository.BuildingRow;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiImportService;

/**
 * Tests de l'API de lecture v1 des hauteurs de bâtiments.
 */
class BatiReadControllerTest {

    private BatiImportService importService;
    private TerritoireRepository territoireRepository;
    private BatiReadController controller;

    /**
     * Prépare le contrôleur avec des collaborations mockées.
     */
    @BeforeEach
    void setUp() {
        importService = mock(BatiImportService.class);
        territoireRepository = mock(TerritoireRepository.class);
        controller = new BatiReadController(importService, territoireRepository);
    }

    /**
     * Lot absent, mal formé ou millésime invalide retourne 400.
     */
    @Test
    void invalidLotOrMillesimeReturns400() {
        assertEquals(HttpStatus.BAD_REQUEST, controller.buildings(null, null).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, controller.buildings("XX", null).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, controller.buildings("75", "26").getStatusCode());
    }

    /**
     * Un lot inconnu du référentiel retourne 404.
     */
    @Test
    void unknownLotReturns404() {
        when(territoireRepository.existsLot("99")).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND, controller.buildings("99", null).getStatusCode());
    }

    /**
     * Un lot connu sans donnée retourne 200 avec loaded=false et liste vide.
     */
    @Test
    void knownLotWithoutDataReturns200LoadedFalse() {
        when(territoireRepository.existsLot("75")).thenReturn(true);
        when(importService.hasAny("75")).thenReturn(false);
        ResponseEntity<ReadResponse> r = controller.buildings("75", null);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertFalse(r.getBody().loaded());
        assertTrue(r.getBody().buildings().isEmpty());
    }

    /**
     * Un lot chargé retourne les bâtiments avec leur provenance de hauteur.
     */
    @Test
    void loadedLotReturnsBuildingsWithProvenance() {
        when(territoireRepository.existsLot("75")).thenReturn(true);
        when(importService.hasAny("75")).thenReturn(true);
        when(importService.findByLot("75", "2026")).thenReturn(List.of(new BuildingRow(
                1L, "BDNB", "bg-1", "75", "2026", new BigDecimal("12.00"), 4, "BDNB",
                Timestamp.valueOf("2026-01-01 10:00:00"))));
        ResponseEntity<ReadResponse> r = controller.buildings("75", "2026");
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertTrue(r.getBody().loaded());
        assertEquals(1, r.getBody().count());
        assertEquals("BDNB", r.getBody().buildings().get(0).heightSource());
    }
}
