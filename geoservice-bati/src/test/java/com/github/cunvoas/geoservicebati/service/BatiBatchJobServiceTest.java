package com.github.cunvoas.geoservicebati.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.model.BatiJob;
import com.github.cunvoas.geoservicebati.model.BatiJobStatusEnum;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.repo.BatiJobRepository;

@ExtendWith(MockitoExtension.class)
class BatiBatchJobServiceTest {

    @Mock
    private BatiJobRepository jobRepository;
    @Mock
    private BdnbImportService bdnbImportService;
    @Mock
    private OsmAcquisitionService osmAcquisitionService;

    private BatiProperties properties;
    private BatiBatchJobService service;

    @BeforeEach
    void setUp() {
        properties = new BatiProperties();
        properties.getBatch().setEnabled(true);
        service = new BatiBatchJobService(jobRepository, properties, bdnbImportService, osmAcquisitionService);
    }

    @Test
    void disabledBatchRefusesRequest() {
        properties.getBatch().setEnabled(false);
        assertFalse(service.requestLot("FR", BatiSourceEnum.BDNB, "2026", false));
        verify(jobRepository, never()).save(any());
    }

    @Test
    void duplicateToProcessIsIdempotent() {
        BatiJob existing = new BatiJob();
        existing.setLot("FR");
        existing.setSource("BDNB");
        existing.setStatus(BatiJobStatusEnum.TO_PROCESS);
        when(jobRepository.findByLotAndSource("FR", "BDNB")).thenReturn(Optional.of(existing));
        assertFalse(service.requestLot("FR", BatiSourceEnum.BDNB, "2026", false));
        verify(jobRepository, never()).save(any());
    }

    @Test
    void forceRequeuesExistingJob() {
        BatiJob existing = new BatiJob();
        existing.setLot("FR");
        existing.setSource("BDNB");
        existing.setStatus(BatiJobStatusEnum.TO_PROCESS);
        when(jobRepository.findByLotAndSource("FR", "BDNB")).thenReturn(Optional.of(existing));
        assertTrue(service.requestLot("FR", BatiSourceEnum.BDNB, "2026", true));
        assertEquals(BatiJobStatusEnum.TO_PROCESS, existing.getStatus());
        assertTrue(existing.isForce());
        verify(jobRepository).save(existing);
    }

    @Test
    void successfulJobBecomesProcessed() {
        BatiJob job = new BatiJob();
        job.setJobId(1L);
        job.setLot("75");
        job.setSource("BDNB");
        job.setMillesime("2026");
        service.processOne(job);
        assertEquals(BatiJobStatusEnum.PROCESSED, job.getStatus());
        verify(bdnbImportService).importLot("75", "2026");
    }

    @Test
    void failingJobBecomesInErrorWithMessage() {
        BatiJob job = new BatiJob();
        job.setJobId(2L);
        job.setLot("75");
        job.setSource("BDNB");
        job.setMillesime("2026");
        org.mockito.Mockito.doThrow(new IllegalStateException("fichier absent"))
                .when(bdnbImportService).importLot("75", "2026");
        service.processOne(job);
        assertEquals(BatiJobStatusEnum.IN_ERROR, job.getStatus());
        assertEquals("fichier absent", job.getLastError());
    }
}
