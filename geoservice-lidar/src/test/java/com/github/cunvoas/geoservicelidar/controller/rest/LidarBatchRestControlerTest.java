package com.github.cunvoas.geoservicelidar.controller.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.config.security.TokenManagement;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarBatchRestControler.BatchRequest;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarBatchRestControler.BatchResponse;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService;

/**
 * Tests de garde de l'API batch LiDAR : flipping, jeton, périmètre, référentiel et acceptation.
 */
class LidarBatchRestControlerTest {

    private LidarProperties properties;
    private TokenManagement tokenManagement;
    private LidarBatchJobService batchJobService;
    private ReferentielRepository referentielRepository;
    private LidarBatchRestControler controller;

    /**
     * Prépare le contrôleur avec des collaborateurs mockés et le batch activé.
     */
    @BeforeEach
    void setUp() {
        properties = new LidarProperties();
        properties.getBatch().setEnabled(true);
        tokenManagement = mock(TokenManagement.class);
        batchJobService = mock(LidarBatchJobService.class);
        referentielRepository = mock(ReferentielRepository.class);
        controller = new LidarBatchRestControler(properties, tokenManagement, batchJobService,
                referentielRepository);
    }

    /**
     * Le flipping désactivé refuse la demande avec 403.
     */
    @Test
    void disabledFlippingReturns403() {
        properties.getBatch().setEnabled(false);
        assertEquals(HttpStatus.FORBIDDEN,
                controller.request(new BatchRequest("t", 1L, null, null, null, false)).getStatusCode());
    }

    /**
     * Un jeton invalide retourne 401.
     */
    @Test
    void invalidTokenReturns401() {
        when(tokenManagement.isTokenValid("bad")).thenReturn(false);
        assertEquals(HttpStatus.UNAUTHORIZED,
                controller.request(new BatchRequest("bad", 1L, null, null, null, false)).getStatusCode());
    }

    /**
     * Absence ou multiplicité de périmètre retourne 400.
     */
    @Test
    void missingOrMultipleScopesReturn400() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.request(new BatchRequest("t", null, null, null, null, false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.request(new BatchRequest("t", 1L, 2L, null, null, false)).getStatusCode());
    }

    /**
     * Un parc, une ville ou un EPCI absent retourne 404.
     */
    @Test
    void unknownParkCityOrEpciReturns404() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        when(referentielRepository.parkExists(1L)).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND,
                controller.request(new BatchRequest("t", 1L, null, null, null, false)).getStatusCode());
        when(referentielRepository.cityExists(2L)).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND,
                controller.request(new BatchRequest("t", null, 2L, null, null, false)).getStatusCode());
        when(referentielRepository.epciExists(3L)).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND,
                controller.request(new BatchRequest("t", null, null, 3L, null, false)).getStatusCode());
    }

    /**
     * Une demande valide pour un parc retourne 202 avec un parc en file.
     */
    @Test
    void validParkRequestReturns202() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        when(referentielRepository.parkExists(1L)).thenReturn(true);
        when(batchJobService.requestForParc(1L, false)).thenReturn(true);
        ResponseEntity<BatchResponse> r = controller.request(
                new BatchRequest("t", 1L, null, null, null, false));
        assertEquals(HttpStatus.ACCEPTED, r.getStatusCode());
        assertEquals(1, r.getBody().parksQueued());
        verify(batchJobService).requestForParc(1L, false);
    }

    /**
     * Une demande valide pour une ville met en file tous les parcs calculés.
     */
    @Test
    void validCityRequestQueuesMultipleParks() {
        when(tokenManagement.isTokenValid("t")).thenReturn(true);
        when(referentielRepository.cityExists(2L)).thenReturn(true);
        when(batchJobService.requestForCity(2L, 2026, false)).thenReturn(5);
        ResponseEntity<BatchResponse> r = controller.request(
                new BatchRequest("t", null, 2L, null, 2026, false));
        assertEquals(HttpStatus.ACCEPTED, r.getStatusCode());
        assertEquals(5, r.getBody().parksQueued());
        verify(batchJobService, never()).requestForParc(2L, false);
    }
}
