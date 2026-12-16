package com.github.cunvoas.geoservicebati.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.http.ResponseEntity;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.config.security.TokenManagement;
import com.github.cunvoas.geoservicebati.controller.rest.BatiBatchRestControler;
import com.github.cunvoas.geoservicebati.controller.rest.BatiBatchRestControler.BatchRequest;
import com.github.cunvoas.geoservicebati.controller.rest.BatiBatchRestControler.BatchResponse;
import com.github.cunvoas.geoservicebati.controller.rest.BatiReadController;
import com.github.cunvoas.geoservicebati.controller.rest.BatiReadController.ReadResponse;
import com.github.cunvoas.geoservicebati.model.BatiJob;
import com.github.cunvoas.geoservicebati.model.BatiJobStatusEnum;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.repo.BatiJobRepository;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService;
import com.github.cunvoas.geoservicebati.service.BatiImportService;
import com.github.cunvoas.geoservicebati.service.BdnbImportService;
import com.github.cunvoas.geoservicebati.service.HeightArbitrator;
import com.github.cunvoas.geoservicebati.service.HeightArbitrator.ArbitratedHeight;
import com.github.cunvoas.geoservicebati.service.OsmAcquisitionService;

import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * Définitions de steps Gherkin pour les hauteurs de bâtiments (BDNB + OSM),
 * branchées sur les services et contrôleurs réels avec des repositories mockés.
 */
public class BatiSteps {

    private BatiProperties properties;
    private BatiJobRepository jobRepository;
    private TerritoireRepository territoireRepository;
    private TokenManagement tokenManagement;
    private BatiBatchJobService batchService;
    private BdnbImportService bdnbImportService;
    private OsmAcquisitionService osmAcquisitionService;
    private BatiBatchRestControler restController;
    private BatiReadController readController;
    private BatiImportService importService;

    private BatchResponse response;
    private int status;
    private ResponseEntity<ReadResponse> readResponse;
    private HeightArbitrator arbitrator;
    private ArbitratedHeight arbitrated;
    private BatiJob job;
    private boolean queued;

    /**
     * Initialise un contexte isolé par scénario (mocks et services réels).
     */
    @Before
    public void setUp() {
        properties = new BatiProperties();
        jobRepository = mock(BatiJobRepository.class);
        territoireRepository = mock(TerritoireRepository.class);
        tokenManagement = mock(TokenManagement.class);
        bdnbImportService = mock(BdnbImportService.class);
        osmAcquisitionService = mock(OsmAcquisitionService.class);
        importService = mock(BatiImportService.class);
        batchService = new BatiBatchJobService(jobRepository, properties,
                bdnbImportService, osmAcquisitionService);
        restController = new BatiBatchRestControler(properties, tokenManagement, batchService,
                territoireRepository);
        readController = new BatiReadController(importService, territoireRepository);
        arbitrator = new HeightArbitrator("BDNB", 3.0);
    }

    @Given("le batch bâti est désactivé")
    public void batchDisabled() {
        properties.getBatch().setEnabled(false);
    }

    @Given("le batch bâti est activé")
    public void batchEnabled() {
        properties.getBatch().setEnabled(true);
    }

    @Given("un jeton valide pour le batch bâti")
    public void validToken() {
        when(tokenManagement.isTokenValid("valid-token")).thenReturn(true);
    }

    @Given("un jeton invalide pour le batch bâti")
    public void invalidToken() {
        when(tokenManagement.isTokenValid("valid-token")).thenReturn(false);
    }

    @Given("le territoire bati {string} existe")
    public void territoryExists(String lot) {
        when(territoireRepository.existsLot(lot)).thenReturn(true);
    }

    @Given("le territoire bati {string} n'existe pas")
    public void territoryMissing(String lot) {
        when(territoireRepository.existsLot(lot)).thenReturn(false);
    }

    @Given("le dépôt de file bâti accepte le lot {string} source {string}")
    public void jobAccepted(String lot, String source) {
        when(jobRepository.findByLotAndSource(lot, source)).thenReturn(Optional.empty());
        when(jobRepository.save(any(BatiJob.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Given("un job bati existe déjà en attente pour {string} source {string}")
    public void jobAlreadyPending(String lot, String source) {
        BatiJob existing = new BatiJob();
        existing.setLot(lot);
        existing.setSource(source);
        existing.setStatus(BatiJobStatusEnum.TO_PROCESS);
        when(jobRepository.findByLotAndSource(lot, source)).thenReturn(Optional.of(existing));
    }

    @Given("un job bati existe déjà en attente pour {string} source {string} avec status {string}")
    public void jobWithStatus(String lot, String source, String statusValue) {
        BatiJob existing = new BatiJob();
        existing.setLot(lot);
        existing.setSource(source);
        existing.setStatus(BatiJobStatusEnum.valueOf(statusValue));
        when(jobRepository.findByLotAndSource(lot, source)).thenReturn(Optional.of(existing));
    }

    @Given("un bâtiment sans hauteur ni niveau pour le bâti")
    public void buildingNoData() {
        // arbitrated directly in When
    }

    @Given("un bâtiment avec {int} niveaux sans hauteur pour le bâti")
    public void buildingWithLevels(int levels) {
        // levels used in When via stored value
        this.levels = levels;
    }

    private int levels;

    @Given("aucun bâtiment chargé pour le lot {string}")
    public void noBuildingLoaded(String lot) {
        when(importService.hasAny(lot)).thenReturn(false);
    }

    @Given("le fichier BDNB du lot {string} est absent")
    public void bdnbFileMissing(String lot) {
        org.mockito.Mockito.doThrow(new IllegalStateException("Fichier BDNB introuvable"))
                .when(bdnbImportService).importLot(org.mockito.ArgumentMatchers.eq(lot), any());
    }

    @When("je demande un lot bati {string} source {string} millesime {string}")
    public void requestLot(String lot, String source, String millesime) {
        ResponseEntity<BatchResponse> r = restController.request(
                new BatchRequest("valid-token", lot, source, millesime, false));
        status = r.getStatusCode().value();
        response = r.getBody();
    }

    @When("je demande le lot bati {string} source {string} sans forcer")
    public void requestWithoutForce(String lot, String source) {
        queued = batchService.requestLot(lot, BatiSourceEnum.valueOf(source), "2026", false);
    }

    @When("la hauteur du bâtiment est arbitrée")
    public void arbitrateHeight() {
        if (levels > 0) {
            arbitrated = arbitrator.arbitrate(null, levels, null, null);
        } else {
            arbitrated = arbitrator.arbitrate(null, null, null, null);
        }
    }

    @When("je lis l'API bati v1 pour le lot {string}")
    public void readLot(String lot) {
        readResponse = readController.buildings(lot, null);
    }

    @When("le job bati {string} source {string} millesime {string} est traité")
    public void processJob(String lot, String source, String millesime) {
        job = new BatiJob();
        job.setLot(lot);
        job.setSource(source);
        job.setMillesime(millesime);
        job.setStatus(BatiJobStatusEnum.TO_PROCESS);
        batchService.processOne(job);
    }

    @Then("l'API batch bâti répond {int}")
    public void apiStatus(int expected) {
        assertEquals(expected, status);
    }

    @Then("l'API batch bâti répond 202 avec {int} job")
    public void apiStatus202WithJob(int expected) {
        assertEquals(202, status);
        assertEquals(expected, response.jobsQueued());
    }

    @Then("le job bati {string} source {string} est demandé")
    public void jobRequested(String lot, String source) {
        verify(jobRepository).save(any(BatiJob.class));
    }

    @Then("aucun job bâti n'est créé")
    public void noJobCreated() {
        verify(jobRepository, org.mockito.Mockito.never()).save(any(BatiJob.class));
    }

    @Then("aucun nouveau job bati n'est créé")
    public void noNewJob() {
        assertFalse(queued);
        verify(jobRepository, org.mockito.Mockito.never()).save(any(BatiJob.class));
    }

    @Then("la hauteur du bâtiment est absente")
    public void heightAbsent() {
        assertNull(arbitrated.heightM());
    }

    @Then("la provenance de hauteur vaut {string}")
    public void heightSource(String expected) {
        assertEquals(expected, arbitrated.source().name());
    }

    @Then("la hauteur du bâtiment vaut {double} m")
    public void heightValue(double expected) {
        assertEquals(BigDecimal.valueOf(expected).setScale(2), arbitrated.heightM());
    }

    @Then("l'API bati v1 répond 200 avec loaded à false")
    public void readLoadedFalse() {
        assertEquals(200, readResponse.getStatusCode().value());
        assertFalse(readResponse.getBody().loaded());
    }

    @Then("la liste de bâtiments est vide")
    public void buildingsEmpty() {
        assertEquals(List.of(), readResponse.getBody().buildings());
    }

    @Then("l'API bati v1 répond {int}")
    public void readStatus(int expected) {
        assertEquals(expected, readResponse.getStatusCode().value());
    }

    @Then("le job bati passe au statut {string}")
    public void jobStatus(String expected) {
        assertEquals(expected, job.getStatus().name());
    }
}
