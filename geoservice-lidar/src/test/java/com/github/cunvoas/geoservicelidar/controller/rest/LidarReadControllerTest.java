package com.github.cunvoas.geoservicelidar.controller.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Date;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicelidar.controller.rest.LidarReadController.ParkLidarResponse;
import com.github.cunvoas.geoservicelidar.model.LidarJob;
import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;
import com.github.cunvoas.geoservicelidar.repo.LidarJobRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository.ResultRow;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;

/**
 * Tests de l'API de lecture LiDAR v1 et des états COVERED / NOT_COVERED / NOT_COMPUTED.
 */
class LidarReadControllerTest {

    private LidarResultRepository resultRepository;
    private LidarJobRepository jobRepository;
    private ReferentielRepository referentielRepository;
    private LidarReadController controller;

    /**
     * Prépare le contrôleur avec des repositories mockés.
     */
    @BeforeEach
    void setUp() {
        resultRepository = mock(LidarResultRepository.class);
        jobRepository = mock(LidarJobRepository.class);
        referentielRepository = mock(ReferentielRepository.class);
        controller = new LidarReadController(resultRepository, jobRepository, referentielRepository);
    }

    /**
     * Un identifiant de parc invalide retourne 400.
     */
    @Test
    void invalidParkIdReturns400() {
        assertEquals(HttpStatus.BAD_REQUEST, controller.park(0L).getStatusCode());
    }

    /**
     * Un parc inexistant retourne 404.
     */
    @Test
    void unknownParkReturns404() {
        when(referentielRepository.parkExists(99L)).thenReturn(false);
        assertEquals(HttpStatus.NOT_FOUND, controller.park(99L).getStatusCode());
    }

    /**
     * Un parc avec mesure retourne COVERED et les statistiques.
     */
    @Test
    void parkWithResultReturnsCovered() {
        when(referentielRepository.parkExists(1L)).thenReturn(true);
        ResultRow row = new ResultRow(1L, 10L, "75056", new Date(), "M1", null, null, "CAP",
                new BigDecimal("0.50"), 100, new BigDecimal("4.00"), BigDecimal.ZERO,
                new BigDecimal("12.00"), new BigDecimal("1.50"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), new BigDecimal("20.00"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), false);
        when(resultRepository.findLatestByParkAreaId(1L)).thenReturn(row);
        ResponseEntity<ParkLidarResponse> r = controller.park(1L);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertTrue(r.getBody().covered());
        assertEquals("COVERED", r.getBody().coverage());
        assertEquals(new BigDecimal("4.00"), r.getBody().result().mnhMean());
    }

    /**
     * Un parc dont le dernier job est NOT_COVERED retourne cet état sans mesure.
     */
    @Test
    void parkNotCoveredJobReturnsNotCovered() {
        when(referentielRepository.parkExists(2L)).thenReturn(true);
        when(resultRepository.findLatestByParkAreaId(2L)).thenReturn(null);
        LidarJob job = new LidarJob();
        job.setParkAreaId(2L);
        job.setStatus(LidarJobStatusEnum.NOT_COVERED);
        when(jobRepository.findByParkAreaId(2L)).thenReturn(Optional.of(job));
        ResponseEntity<ParkLidarResponse> r = controller.park(2L);
        assertFalse(r.getBody().covered());
        assertEquals("NOT_COVERED", r.getBody().coverage());
        assertNull(r.getBody().result());
    }

    /**
     * Un parc sans mesure ni job retourne NOT_COMPUTED.
     */
    @Test
    void parkNeverComputedReturnsNotComputed() {
        when(referentielRepository.parkExists(3L)).thenReturn(true);
        when(resultRepository.findLatestByParkAreaId(3L)).thenReturn(null);
        when(jobRepository.findByParkAreaId(3L)).thenReturn(Optional.empty());
        ResponseEntity<ParkLidarResponse> r = controller.park(3L);
        assertEquals("NOT_COMPUTED", r.getBody().coverage());
        assertFalse(r.getBody().covered());
    }
}
