package com.github.cunvoas.geoservicelidar.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Date;
import java.util.Optional;

import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.config.security.TokenManagement;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarBatchRestControler;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarBatchRestControler.BatchRequest;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarBatchRestControler.BatchResponse;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarReadController;
import com.github.cunvoas.geoservicelidar.controller.rest.LidarReadController.ParkLidarResponse;
import com.github.cunvoas.geoservicelidar.extern.ClientIgnLidar;
import com.github.cunvoas.geoservicelidar.extern.LidarFetchOutcome;
import com.github.cunvoas.geoservicelidar.extern.LidarMnhStatistics;
import com.github.cunvoas.geoservicelidar.model.LidarJob;
import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;
import com.github.cunvoas.geoservicelidar.repo.LidarJobRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository.ResultRow;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository.ParkGeometry;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService;

import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * Définitions de steps Gherkin pour le batch LiDAR MNH, branchées sur les services et
 * contrôleurs réels avec des dépendances mockées (aucune base requise).
 */
public class LidarSteps {

    private static final String POLYGON = "POLYGON((0 0, 1 0, 1 1, 0 1, 0 0))";

    private LidarProperties properties;
    private LidarJobRepository jobRepository;
    private LidarResultRepository resultRepository;
    private ReferentielRepository referentielRepository;
    private ClientIgnLidar clientIgnLidar;
    private TokenManagement tokenManagement;
    private LidarBatchJobService batchService;
    private LidarBatchRestControler batchController;
    private LidarReadController readController;

    private int status;
    private BatchResponse response;
    private boolean queued;
    private LidarJob job;
    private ResponseEntity<ParkLidarResponse> readResponse;

    /**
     * Initialise un contexte isolé par scénario (mocks et services réels).
     */
    @Before
    public void setUp() {
        properties = new LidarProperties();
        jobRepository = mock(LidarJobRepository.class);
        resultRepository = mock(LidarResultRepository.class);
        referentielRepository = mock(ReferentielRepository.class);
        clientIgnLidar = mock(ClientIgnLidar.class);
        tokenManagement = mock(TokenManagement.class);
        batchService = new LidarBatchJobService(jobRepository, resultRepository,
                referentielRepository, clientIgnLidar, properties);
        batchController = new LidarBatchRestControler(properties, tokenManagement, batchService,
                referentielRepository);
        readController = new LidarReadController(resultRepository, jobRepository, referentielRepository);
    }

    @Given("le batch lidar est désactivé")
    public void disabled() {
        properties.getBatch().setEnabled(false);
    }

    @Given("le batch lidar est activé")
    public void enabled() {
        properties.getBatch().setEnabled(true);
    }

    @Given("un jeton valide pour le batch lidar")
    public void validToken() {
        when(tokenManagement.isTokenValid("valid-token")).thenReturn(true);
    }

    @Given("un jeton invalide pour le batch lidar")
    public void invalidToken() {
        when(tokenManagement.isTokenValid("valid-token")).thenReturn(false);
    }

    @Given("le parc lidar {long} existe")
    public void parkExists(Long parkId) {
        when(referentielRepository.parkExists(parkId)).thenReturn(true);
        when(jobRepository.findByParkAreaId(parkId)).thenReturn(Optional.empty());
        when(jobRepository.save(any(LidarJob.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Given("le parc lidar {long} n'existe pas")
    public void parkMissing(Long parkId) {
        when(referentielRepository.parkExists(parkId)).thenReturn(false);
    }

    @Given("un job lidar existe déjà en attente pour le parc {long}")
    public void jobPending(Long parkId) {
        LidarJob existing = new LidarJob();
        existing.setParkAreaId(parkId);
        existing.setStatus(LidarJobStatusEnum.TO_PROCESS);
        when(jobRepository.findByParkAreaId(parkId)).thenReturn(Optional.of(existing));
    }

    @Given("un job lidar existe déjà non couvert pour le parc {long}")
    public void jobNotCovered(Long parkId) {
        LidarJob existing = new LidarJob();
        existing.setParkAreaId(parkId);
        existing.setStatus(LidarJobStatusEnum.NOT_COVERED);
        when(jobRepository.findByParkAreaId(parkId)).thenReturn(Optional.of(existing));
    }

    @Given("le parc lidar {long} est absent du référentiel")
    public void parkGeometryMissing(Long parkId) {
        when(referentielRepository.findParkGeometry(parkId)).thenReturn(null);
    }

    @Given("le parc lidar {long} a un contour polygonal")
    public void parkHasPolygon(Long parkId) {
        when(referentielRepository.findParkGeometry(parkId))
                .thenReturn(new ParkGeometry(parkId, parkId + 100, POLYGON, "75056"));
    }

    @Given("IGN renvoie une mesure MNH couverte pour le parc {long}")
    public void ignCovered(Long parkId) {
        LidarMnhStatistics stats = new LidarMnhStatistics(
                new BigDecimal("4.00"), BigDecimal.ZERO, new BigDecimal("12.00"),
                new BigDecimal("1.50"), 100, new BigDecimal("20.00"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), new BigDecimal("20.00"), new BigDecimal("20.00"),
                "M1", null, null, "CAP", new BigDecimal("0.50"), false);
        when(clientIgnLidar.fetchMnhForPark(eq(parkId), any()))
                .thenReturn(LidarFetchOutcome.covered(stats));
        when(jobRepository.save(any(LidarJob.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Given("IGN renvoie une absence de couverture pour le parc {long}")
    public void ignNotCovered(Long parkId) {
        when(clientIgnLidar.fetchMnhForPark(eq(parkId), any()))
                .thenReturn(LidarFetchOutcome.notCovered());
        when(jobRepository.save(any(LidarJob.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Given("une mesure lidar existe pour le parc {long}")
    public void resultExists(Long parkId) {
        ResultRow row = new ResultRow(parkId, 10L, "75056", new Date(), "M1", null, null, "CAP",
                new BigDecimal("0.50"), 100, new BigDecimal("4.00"), BigDecimal.ZERO,
                new BigDecimal("12.00"), new BigDecimal("1.50"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), new BigDecimal("20.00"), new BigDecimal("20.00"),
                new BigDecimal("20.00"), false);
        when(resultRepository.findLatestByParkAreaId(parkId)).thenReturn(row);
    }

    @Given("le job lidar du parc {long} est non couvert")
    public void jobStatusNotCovered(Long parkId) {
        when(resultRepository.findLatestByParkAreaId(parkId)).thenReturn(null);
        LidarJob existing = new LidarJob();
        existing.setParkAreaId(parkId);
        existing.setStatus(LidarJobStatusEnum.NOT_COVERED);
        when(jobRepository.findByParkAreaId(parkId)).thenReturn(Optional.of(existing));
    }

    @Given("aucun job lidar ni mesure pour le parc {long}")
    public void nothingForPark(Long parkId) {
        when(resultRepository.findLatestByParkAreaId(parkId)).thenReturn(null);
        when(jobRepository.findByParkAreaId(parkId)).thenReturn(Optional.empty());
    }

    @When("je demande un calcul lidar pour le parc {long}")
    public void requestPark(Long parkId) {
        ResponseEntity<BatchResponse> r = batchController.request(
                new BatchRequest("valid-token", parkId, null, null, null, false));
        status = r.getStatusCode().value();
        response = r.getBody();
    }

    @When("je demande un calcul lidar pour le parc {long} sans forcer")
    public void requestParkNoForce(Long parkId) {
        queued = batchService.requestForParc(parkId, false);
    }

    @When("je demande un calcul lidar pour le parc {long} et la ville {long}")
    public void requestParkAndCity(Long parkId, Long cityId) {
        ResponseEntity<BatchResponse> r = batchController.request(
                new BatchRequest("valid-token", parkId, cityId, null, null, false));
        status = r.getStatusCode().value();
    }

    @When("le job lidar du parc {long} est traité")
    public void processPark(Long parkId) {
        job = new LidarJob();
        job.setParkAreaId(parkId);
        job.setStatus(LidarJobStatusEnum.TO_PROCESS);
        batchService.processOne(job);
    }

    @When("je lis l'API lidar v1 pour le parc {long}")
    public void readPark(Long parkId) {
        readResponse = readController.park(parkId);
    }

    @Then("l'API batch lidar répond {int}")
    public void apiStatus(int expected) {
        assertEquals(expected, status);
    }

    @Then("l'API batch lidar répond 202 avec {int} parc")
    public void apiStatus202(int expected) {
        assertEquals(202, status);
        assertEquals(expected, response.parksQueued());
    }

    @Then("aucun nouveau job lidar n'est créé")
    public void noNewJob() {
        assertFalse(queued);
        verify(jobRepository, org.mockito.Mockito.never()).save(any(LidarJob.class));
    }

    @Then("le job lidar passe au statut {string}")
    public void jobStatus(String expected) {
        assertEquals(expected, job.getStatus().name());
    }

    @Then("une mesure lidar est enregistrée pour le parc {long}")
    public void resultSaved(Long parkId) {
        verify(resultRepository).save(eq(parkId), any(), any(), any(), any());
    }

    @Then("aucune mesure lidar n'est enregistrée pour le parc {long}")
    public void noResultSaved(Long parkId) {
        verify(resultRepository, org.mockito.Mockito.never()).save(eq(parkId), any(), any(), any(), any());
    }

    @Then("l'API lidar v1 répond 200 avec couverture {string}")
    public void readCoverage(String expected) {
        assertEquals(200, readResponse.getStatusCode().value());
        assertEquals(expected, readResponse.getBody().coverage());
    }

    @Then("l'API lidar v1 répond {int}")
    public void readStatus(int expected) {
        assertEquals(expected, readResponse.getStatusCode().value());
    }
}
