package com.github.cunvoas.geoservicebati.controller.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.config.security.TokenManagement;
import com.github.cunvoas.geoservicebati.controller.rest.BatiBatchRestControler.BatchRequest;
import com.github.cunvoas.geoservicebati.controller.rest.BatiBatchRestControler.BatchResponse;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService;

/**
 * Tests de garde de l'API batch bâti : flipping, jeton, validation, territoire et acceptation.
 */
class BatiBatchRestControlerTest {

    private BatiProperties properties;
    private TokenManagement tokenManagement;
    private BatiBatchJobService batchJobService;
    private TerritoireRepository territoireRepository;
    private BatiBatchRestControler controller;

    /**
     * Prépare le contrôleur avec des collaborateurs mockés et le batch activé.
     */
    @BeforeEach
    void setUp() {
        properties = new BatiProperties();
        properties.getBatch().setEnabled(true);
        tokenManagement = mock(TokenManagement.class);
        batchJobService = mock(BatiBatchJobService.class);
        territoireRepository = mock(TerritoireRepository.class);
        controller = new BatiBatchRestControler(properties, tokenManagement, batchJobService,
                territoireRepository);
    }

    /**
     * Le flipping désactivé refuse la demande avec 403.
     */
    @Test
    void disabledFlippingReturns403() {
        properties.getBatch().setEnabled(false);
        ResponseEntity<BatchResponse> r = controller.request(new BatchRequest("t", "FR", "BDNB", "2026", false));
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
    }

    /**
     * Un jeton invalide retourne 401.
     */
    @Test
    void invalidTokenReturns401() {
        when(tokenManagement.isTokenValid("bad")).thenReturn(false);
        ResponseEntity<BatchResponse> r = controller.request(new BatchRequest("bad", "FR", "BDNB", "2026", false));
        assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
    }

    /**
     * Lot, source ou millésime invalide retourne 400.
     */
    @Test
    void invalidLotSourceOrMillesimeReturns400() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.request(new BatchRequest("t", "XX", "BDNB", "2026", false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.request(new BatchRequest("t", "FR", "IGN", "2026", false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.request(new BatchRequest("t", "FR", "BDNB", "26", false)).getStatusCode());
    }

    /**
     * Un territoire absent du référentiel retourne 404 sans créer de job.
     */
    @Test
    void unknownTerritoryReturns404() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        when(territoireRepository.existsLot("99")).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND,
                controller.request(new BatchRequest("t", "99", "BDNB", "2026", false)).getStatusCode());
        verify(batchJobService, never()).requestLot("99", BatiSourceEnum.BDNB, "2026", false);
    }

    /**
     * Une demande valide retourne 202 et met un job en file.
     */
    @Test
    void validRequestReturns202AndQueuesJob() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        when(territoireRepository.existsLot("75")).thenReturn(true);
        when(batchJobService.requestLot("75", BatiSourceEnum.OSM, "2026", false)).thenReturn(true);
        ResponseEntity<BatchResponse> r = controller.request(
                new BatchRequest("t", "75", "OSM", "2026", false));
        assertEquals(HttpStatus.ACCEPTED, r.getStatusCode());
        assertEquals(1, r.getBody().jobsQueued());
    }
}
