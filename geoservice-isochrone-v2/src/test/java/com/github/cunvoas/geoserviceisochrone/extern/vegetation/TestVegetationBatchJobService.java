package com.github.cunvoas.geoserviceisochrone.extern.vegetation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import com.github.cunvoas.geoserviceisochrone.TestBaseUnit;
import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobProgressStat;
import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobStatusEnum;
import com.github.cunvoas.geoserviceisochrone.model.admin.VegetationJob;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Cadastre;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.IrisShape;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcEtJardin;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResults;
import com.github.cunvoas.geoserviceisochrone.repo.admin.VegetationJobRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CadastreRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.IrisShapeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkJardinRepository;
import com.github.cunvoas.geoserviceisochrone.repo.vegetation.VegetationResultsRepository;

@DisplayName("VegetationBatchJobService")
class TestVegetationBatchJobService extends TestBaseUnit {

    private static final long PARC_ID = 12L;
    private static final long CITY_ID = 2878L;
    private static final long COM2CO_ID = 1L;
    private static final long REGION_ID = 9L;

    @Mock private VegetationJobRepository vegetationJobRepository;
    @Mock private VegetationResultsRepository vegetationResultsRepository;
    @Mock private ParkJardinRepository parkJardinRepository;
    @Mock private IrisShapeRepository irisShapeRepository;
    @Mock private CadastreRepository cadastreRepository;
    @Mock private CityRepository cityRepository;
    @Mock private VegetationClientCopernicus clientCopernicusVegetation;

    @InjectMocks private VegetationBatchJobService service;

    private VegetationJob job;
    private ParcEtJardin parc;
    private Polygon polygon;
    private City city;

    @BeforeEach
    void setUp() {
        GeometryFactory factory = new GeometryFactory(new PrecisionModel(), 4326);
        polygon = factory.createPolygon(new Coordinate[] {
                new Coordinate(2.0, 50.0), new Coordinate(2.1, 50.0),
                new Coordinate(2.1, 50.1), new Coordinate(2.0, 50.0) });

        parc = new ParcEtJardin();
        parc.setId(PARC_ID);
        parc.setContour(polygon);

        city = new City();
        city.setId(CITY_ID);
        city.setInseeCode("59350");

        job = new VegetationJob();
        job.setJobId(99L);
        job.setTypeObjet(VegetationResultObjectType.PARC_ET_JARDIN);
        job.setParcEtJardinId(PARC_ID);

        when(clientCopernicusVegetation.isEnabled()).thenReturn(true);
        when(vegetationJobRepository.findByStatusAndTypeObjetOrderByDemandAsc(
                eq(ComputeJobStatusEnum.TO_PROCESS), eq(VegetationResultObjectType.PARC_ET_JARDIN), any()))
                .thenReturn(List.of(job));
        when(parkJardinRepository.findById(PARC_ID)).thenReturn(Optional.of(parc));
    }

    private static VegetationStatistics.IndexStatistics index(String mean, String min, String max, String stdDev) {
        return new VegetationStatistics.IndexStatistics(
                new BigDecimal(mean), new BigDecimal(min), new BigDecimal(max), new BigDecimal(stdDev));
    }

    private static VegetationStatistics stats() {
        return new VegetationStatistics(
                index("0.42", "0.10", "0.80", "0.05"),
                index("0.31", "0.08", "0.60", "0.04"),
                index("0.55", "0.20", "0.90", "0.06"),
                index("0.63", "0.15", "1.20", "0.07"),
                new Date(3000L), new Date(2000L), 150);
    }

    @Test
    @DisplayName("un job parc traité enregistre la mesure de végétation")
    void processJobEnregistreVegetationResult() {
        when(clientCopernicusVegetation.fetchVegetation(eq(PARC_ID), any())).thenReturn(Optional.of(stats()));

        service.processJobs();

        assertEquals(ComputeJobStatusEnum.PROCESSED, job.getStatus());
        ArgumentCaptor<VegetationResults> captor = ArgumentCaptor.forClass(VegetationResults.class);
        verify(vegetationResultsRepository).saveMeasurement(captor.capture());
        VegetationResults result = captor.getValue();
        assertEquals(VegetationResultObjectType.PARC_ET_JARDIN, result.getTypeObjet());
        assertEquals(PARC_ID, result.getParcEtJardinId());
        assertNull(result.getIrisFid());
        assertNull(result.getCadastreId());
        assertNotNull(result.getNdviRequestDate());
        assertEquals(3000L, result.getNdviAcquisitionDate().getTime());
        assertEquals(new BigDecimal("0.42"), result.getNdviMean());
        assertEquals(new BigDecimal("0.31"), result.getNdreMean());
        assertEquals(new BigDecimal("0.55"), result.getGndviMean());
        assertEquals(new BigDecimal("0.63"), result.getSaviMean());
        assertEquals(new BigDecimal("0.15"), result.getSaviMin());
        assertEquals(new BigDecimal("1.20"), result.getSaviMax());
        assertEquals(new BigDecimal("0.07"), result.getSaviStddev());
    }

    @Test
    @DisplayName("végétation déjà présente : aucun appel fournisseur")
    void resultatDejaPresentSansAppel() {
        when(vegetationResultsRepository.existsByTypeObjetAndParcEtJardinId(
                VegetationResultObjectType.PARC_ET_JARDIN, PARC_ID)).thenReturn(true);

        service.processJobs();

        assertEquals(ComputeJobStatusEnum.PROCESSED, job.getStatus());
        verify(clientCopernicusVegetation, never()).fetchVegetation(any(), any());
        verify(vegetationResultsRepository, never()).saveMeasurement(any());
    }

    @Test
    @DisplayName("demande de végétation pour un parc : utilise l'identifiant du parc")
    void requestForParcEnqueue() {
        assertTrue(service.requestForParc(PARC_ID));

        ArgumentCaptor<VegetationJob> captor = ArgumentCaptor.forClass(VegetationJob.class);
        verify(vegetationJobRepository).save(captor.capture());
        VegetationJob saved = captor.getValue();
        assertEquals(PARC_ID, saved.getParcEtJardinId());
        assertEquals(VegetationResultObjectType.PARC_ET_JARDIN, saved.getTypeObjet());
        assertFalse(saved.isForce());
    }

    @Test
    @DisplayName("demande de végétation pour un parc : aucun job si la mesure existe déjà")
    void requestForParcDejaResultat() {
        when(vegetationResultsRepository.existsByTypeObjetAndParcEtJardinId(
                VegetationResultObjectType.PARC_ET_JARDIN, PARC_ID)).thenReturn(true);

        assertFalse(service.requestForParc(PARC_ID));

        verify(vegetationJobRepository, never()).save(any());
    }

    @Test
    @DisplayName("fenêtre vide : aucune mesure, mais le job est traité")
    void fenetreVideSansResultat() {
        when(clientCopernicusVegetation.fetchVegetation(eq(PARC_ID), any())).thenReturn(Optional.empty());

        service.processJobs();

        assertEquals(ComputeJobStatusEnum.PROCESSED, job.getStatus());
        verify(vegetationResultsRepository, never()).saveMeasurement(any());
    }

    @Test
    @DisplayName("une erreur fournisseur laisse le job IN_ERROR et aucune mesure")
    void erreurFournisseurLaisseJobEnErreur() {
        when(clientCopernicusVegetation.fetchVegetation(eq(PARC_ID), any()))
                .thenThrow(new VegetationQuotaExceededException(10_000));

        service.processJobs();

        assertEquals(ComputeJobStatusEnum.IN_ERROR, job.getStatus());
        verify(vegetationResultsRepository, never()).saveMeasurement(any());
    }

    @Test
    @DisplayName("relance forcée : appelle Copernicus même si une mesure existe déjà")
    void relanceForceeIgnoreResultatExistant() {
        when(vegetationResultsRepository.existsByTypeObjetAndParcEtJardinId(
                VegetationResultObjectType.PARC_ET_JARDIN, PARC_ID)).thenReturn(true);
        job.setForce(true);
        when(clientCopernicusVegetation.fetchVegetation(eq(PARC_ID), any())).thenReturn(Optional.of(stats()));

        service.processJobs();

        assertEquals(ComputeJobStatusEnum.PROCESSED, job.getStatus());
        assertFalse(job.isForce());
        verify(clientCopernicusVegetation).fetchVegetation(eq(PARC_ID), any());
        verify(vegetationResultsRepository).saveMeasurement(any(VegetationResults.class));
    }

    @Test
    @DisplayName("relance forcée d'un EPCI : un job forcé par parc")
    void relanceForceeEpci() {
        when(cityRepository.findByCommunauteCommuneId(COM2CO_ID)).thenReturn(List.of(city));
        when(parkJardinRepository.findByCityId(CITY_ID)).thenReturn(List.of(parc));

        int count = service.requestParksForCom2Co(COM2CO_ID, true);

        assertEquals(1, count);
        ArgumentCaptor<VegetationJob> captor = ArgumentCaptor.forClass(VegetationJob.class);
        verify(vegetationJobRepository).save(captor.capture());
        assertTrue(captor.getValue().isForce());
        assertEquals(VegetationResultObjectType.PARC_ET_JARDIN, captor.getValue().getTypeObjet());
    }

    @Test
    @DisplayName("lancement IRIS d'un EPCI : villes de l'EPCI puis IRIS mis en file")
    void requestIrisEpciEnqueue() {
        IrisShape iris = new IrisShape();
        iris.setFid(1101);
        iris.setContour(polygon);
        when(cityRepository.findByCommunauteCommuneId(COM2CO_ID)).thenReturn(List.of(city));
        when(irisShapeRepository.findByCodeInsee("59350")).thenReturn(List.of(iris));

        int count = service.requestIrisForCom2Co(COM2CO_ID, true);

        assertEquals(1, count);
        ArgumentCaptor<VegetationJob> captor = ArgumentCaptor.forClass(VegetationJob.class);
        verify(vegetationJobRepository).save(captor.capture());
        VegetationJob irisJob = captor.getValue();
        assertEquals(1101, irisJob.getIrisFid());
        assertEquals(VegetationResultObjectType.IRIS, irisJob.getTypeObjet());
        assertNull(irisJob.getParcEtJardinId());
        assertNull(irisJob.getCadastreId());
        assertTrue(irisJob.isForce());
    }

    @Test
    @DisplayName("lancement cadastre d'une ville : un job sur le code INSEE")
    void requestCadastreCityEnqueue() {
        Cadastre cadastre = new Cadastre();
        cadastre.setIdInsee("59350");
        cadastre.setGeoShape(polygon);
        when(cityRepository.findById(CITY_ID)).thenReturn(Optional.of(city));
        when(cadastreRepository.findById("59350")).thenReturn(Optional.of(cadastre));

        int count = service.requestCadastreForCity(CITY_ID, true);

        assertEquals(1, count);
        ArgumentCaptor<VegetationJob> captor = ArgumentCaptor.forClass(VegetationJob.class);
        verify(vegetationJobRepository).save(captor.capture());
        VegetationJob cadastreJob = captor.getValue();
        assertEquals("59350", cadastreJob.getCadastreId());
        assertEquals(VegetationResultObjectType.CADASTRE, cadastreJob.getTypeObjet());
        assertNull(cadastreJob.getParcEtJardinId());
        assertNull(cadastreJob.getIrisFid());
        assertTrue(cadastreJob.isForce());
    }

    @Test
    @DisplayName("dernière date de traitement de végétation d'un parc")
    void derniereDateTraitement() {
        job.setProcessed(new Date(6000L));
        when(vegetationJobRepository
                .findFirstByTypeObjetAndParcEtJardinIdAndProcessedIsNotNullOrderByProcessedDesc(
                        VegetationResultObjectType.PARC_ET_JARDIN, PARC_ID))
                .thenReturn(Optional.of(job));

        assertEquals(6000L, service.lastRequestDate(PARC_ID).getTime());
    }

    @Test
    @DisplayName("synthèse de végétation par ville et par EPCI")
    void syntheseVegetationParTerritoire() {
        when(vegetationJobRepository.getProgressStatsCityLevel(CITY_ID, COM2CO_ID, REGION_ID, "PARC"))
                .thenReturn(List.<Object[]>of(new Object[] {"MEL", "Lille", "PARC", 1L, 2L, 3L, 4L}));
        when(vegetationJobRepository.getProgressStatsEpciLevel(COM2CO_ID, REGION_ID, "PARC"))
                .thenReturn(List.<Object[]>of(new Object[] {"MEL", null, "PARC", 5L, 6L, 7L, 8L}));

        ComputeJobProgressStat cityStat = service
                .getProgressStatsCityLevel(CITY_ID, COM2CO_ID, REGION_ID, "PARC").get(0);
        ComputeJobProgressStat epci = service
                .getProgressStatsEpciLevel(COM2CO_ID, REGION_ID, "PARC").get(0);

        assertEquals("MEL", cityStat.getEpciName());
        assertEquals("Lille", cityStat.getCityName());
        assertEquals("PARC", cityStat.getType());
        assertNull(cityStat.getAnnee());
        assertEquals(1L, cityStat.getToProcess());
        assertEquals(4L, cityStat.getInError());
        assertNull(epci.getCityName());
        assertEquals(7L, epci.getProcessed());
    }

    @Test
    @DisplayName("un job bloqué IN_PROCESS est remis en file")
    void recycleJobBloque() {
        job.setStatus(ComputeJobStatusEnum.IN_PROCESS);
        when(vegetationJobRepository.findOnStartUnfinishedProcessed(any())).thenReturn(List.of(job));

        service.recycleUndoneJobs();

        assertEquals(ComputeJobStatusEnum.TO_PROCESS, job.getStatus());
    }
}
