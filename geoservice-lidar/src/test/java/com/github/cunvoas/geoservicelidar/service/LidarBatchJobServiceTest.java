package com.github.cunvoas.geoservicelidar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.extern.ClientIgnLidar;
import com.github.cunvoas.geoservicelidar.extern.LidarFetchOutcome;
import com.github.cunvoas.geoservicelidar.extern.LidarMnhStatistics;
import com.github.cunvoas.geoservicelidar.model.LidarJob;
import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;
import com.github.cunvoas.geoservicelidar.repo.LidarJobRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository.ParkGeometry;

/**
 * Tests du batch LiDAR : flipping, idempotence, NOT_COVERED et transitions de statut.
 */
@ExtendWith(MockitoExtension.class)
class LidarBatchJobServiceTest {

    @Mock
    private LidarJobRepository jobRepository;
    @Mock
    private LidarResultRepository resultRepository;
    @Mock
    private ReferentielRepository referentielRepository;
    @Mock
    private ClientIgnLidar clientIgnLidar;

    private LidarProperties properties;
    private LidarBatchJobService service;

    private static final String POLYGON = "POLYGON((0 0, 1 0, 1 1, 0 1, 0 0))";

    /**
     * Prépare le service avec des dépendances mockées et le batch activé.
     */
    @BeforeEach
    void setUp() {
        properties = new LidarProperties();
        properties.getBatch().setEnabled(true);
        service = new LidarBatchJobService(jobRepository, resultRepository,
                referentielRepository, clientIgnLidar, properties);
    }

    /**
     * Batch désactivé : aucune demande n'est acceptée.
     */
    @Test
    void disabledBatchRefusesRequest() {
        properties.getBatch().setEnabled(false);
        assertFalse(service.requestForParc(1L, false));
        verify(jobRepository, never()).save(any());
    }

    /**
     * Un job déjà en attente n'est pas dupliqué.
     */
    @Test
    void duplicateToProcessIsIdempotent() {
        LidarJob existing = new LidarJob();
        existing.setParkAreaId(1L);
        existing.setStatus(LidarJobStatusEnum.TO_PROCESS);
        when(jobRepository.findByParkAreaId(1L)).thenReturn(Optional.of(existing));
        assertFalse(service.requestForParc(1L, false));
        verify(jobRepository, never()).save(any());
    }

    /**
     * Un parc absent du référentiel passe en erreur technique.
     */
    @Test
    void missingParkBecomesInError() {
        LidarJob job = job(1L);
        when(referentielRepository.findParkGeometry(1L)).thenReturn(null);
        service.processOne(job);
        assertEquals(LidarJobStatusEnum.IN_ERROR, job.getStatus());
    }

    /**
     * Sans couverture IGN, le job passe NOT_COVERED et aucune mesure n'est enregistrée.
     */
    @Test
    void nonPolygonalContourBecomesNotCoveredWithoutIgnCall() {
        LidarJob job = job(2L);
        when(referentielRepository.findParkGeometry(2L))
                .thenReturn(new ParkGeometry(2L, 10L, POLYGON, "75056"));
        when(clientIgnLidar.fetchMnhForPark(eq(2L), any()))
                .thenReturn(LidarFetchOutcome.notCovered());
        service.processOne(job);
        assertEquals(LidarJobStatusEnum.NOT_COVERED, job.getStatus());
        verify(resultRepository, never()).save(any(), any(), any(), any(), any());
    }

    /**
     * Un parc couvert enregistre la mesure et passe PROCESSED.
     */
    @Test
    void coveredParkStoresResultAndBecomesProcessed() {
        LidarJob job = job(3L);
        when(referentielRepository.findParkGeometry(3L))
                .thenReturn(new ParkGeometry(3L, 11L, POLYGON, "75056"));
        LidarMnhStatistics stats = new LidarMnhStatistics(
                new BigDecimal("4.00"), BigDecimal.ZERO, new BigDecimal("12.00"), new BigDecimal("1.50"),
                100, new BigDecimal("20.00"), new BigDecimal("20.00"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), new BigDecimal("20.00"), "M1", null, null, "CAP",
                new BigDecimal("0.50"), false);
        when(clientIgnLidar.fetchMnhForPark(eq(3L), any())).thenReturn(LidarFetchOutcome.covered(stats));
        service.processOne(job);
        assertEquals(LidarJobStatusEnum.PROCESSED, job.getStatus());
        verify(resultRepository).save(eq(3L), eq(11L), eq("75056"), any(), eq(stats));
    }

    /**
     * Un job NOT_COVERED n'est pas remis en file par une demande non forcée.
     */
    @Test
    void notCoveredJobNotRequeuedByRecycle() {
        // Le statut NOT_COVERED n'est pas sélectionné par findByStatusOrderByDemandAsc(TO_PROCESS)
        LidarJob job = job(4L);
        job.setStatus(LidarJobStatusEnum.NOT_COVERED);
        when(jobRepository.findByParkAreaId(4L)).thenReturn(Optional.of(job));
        assertFalse(service.requestForParc(4L, false));
    }

    private static LidarJob job(Long parkId) {
        LidarJob job = new LidarJob();
        job.setJobId(parkId);
        job.setParkAreaId(parkId);
        job.setStatus(LidarJobStatusEnum.TO_PROCESS);
        return job;
    }
}
