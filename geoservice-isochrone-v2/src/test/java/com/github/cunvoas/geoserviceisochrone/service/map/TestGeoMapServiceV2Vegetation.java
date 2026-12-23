package com.github.cunvoas.geoserviceisochrone.service.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.github.cunvoas.geoserviceisochrone.controller.geojson.view.CadastreView;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.view.IrisView;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.view.ParkGardenView;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.view.ParkView;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResults;
import com.github.cunvoas.geoserviceisochrone.repo.vegetation.VegetationResultsRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TestGeoMapServiceV2Vegetation {

	@Mock
	private VegetationResultsRepository vegetationResultsRepository;

	private GeoMapServiceV2 tested;

	@BeforeEach
	void setUp() {
		tested = new GeoMapServiceV2();
		ReflectionTestUtils.setField(tested, "vegetationResultsRepository", vegetationResultsRepository);
	}

	private static VegetationResults result() {
		VegetationResults r = new VegetationResults();
		r.setTypeObjet(VegetationResultObjectType.PARC_ET_JARDIN);
		r.setParcEtJardinId(7L);
		r.setNdviAcquisitionDate(new Date(3000L));
		r.setNdviMean(new BigDecimal("0.50"));
		r.setNdviMin(new BigDecimal("0.20"));
		r.setNdviMax(new BigDecimal("0.80"));
		r.setNdviStddev(new BigDecimal("0.02"));
		r.setNdreMean(new BigDecimal("0.30"));
		r.setNdreMin(new BigDecimal("0.10"));
		r.setNdreMax(new BigDecimal("0.50"));
		r.setNdreStddev(new BigDecimal("0.01"));
		r.setGndviMean(new BigDecimal("0.45"));
		r.setGndviMin(new BigDecimal("0.20"));
		r.setGndviMax(new BigDecimal("0.70"));
		r.setGndviStddev(new BigDecimal("0.01"));
		r.setSaviMean(new BigDecimal("0.30"));
		r.setSaviMin(new BigDecimal("0.10"));
		r.setSaviMax(new BigDecimal("0.50"));
		r.setSaviStddev(new BigDecimal("0.02"));
		return r;
	}

	@Test
	void la_vue_de_parc_expose_les_quatre_indices_et_l_evaluation() {
		when(vegetationResultsRepository.findByTypeObjetAndParcEtJardinId(
				VegetationResultObjectType.PARC_ET_JARDIN, 7L)).thenReturn(Optional.of(result()));
		ParkGardenView pv = new ParkGardenView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", pv, 7L);

		assertEquals(new BigDecimal("0.50"), pv.getNdviMean());
		assertEquals(new BigDecimal("0.30"), pv.getSaviMean());
		assertEquals(new BigDecimal("0.02"), pv.getSaviStddev());
		assertEquals(new BigDecimal("0.45"), pv.getGndviMean());
		assertEquals(new BigDecimal("0.30"), pv.getNdreMean());
		assertNotNull(pv.getNdviAcquisitionDate());
		assertEquals("Couvert faible / Pelouse ouverte ou arbustif jeune", pv.getVegetationRecouvrement());
		assertEquals(28.8, pv.getVegetationScore());
		assertEquals("Élevée", pv.getVegetationConfiance());
		assertEquals("Normal", pv.getVegetationDiagnostic());
		assertEquals("Homogène", pv.getVegetationHomogeneite());
	}

	@Test
	void la_vue_parc_expose_la_mesure() {
		VegetationResults result = result();
		result.setSaviMean(new BigDecimal("0.60"));
		when(vegetationResultsRepository.findByTypeObjetAndParcEtJardinId(
				VegetationResultObjectType.PARC_ET_JARDIN, 7L)).thenReturn(Optional.of(result));
		ParkView pv = new ParkView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", pv, 7L);

		assertEquals(new BigDecimal("0.60"), pv.getSaviMean());
		assertEquals("Couvert dense / Strate arborée ou parc mature", pv.getVegetationRecouvrement());
	}

	@Test
	void sans_mesure_la_vue_reste_vide() {
		when(vegetationResultsRepository.findByTypeObjetAndParcEtJardinId(
				VegetationResultObjectType.PARC_ET_JARDIN, 7L)).thenReturn(Optional.empty());
		ParkGardenView pv = new ParkGardenView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", pv, 7L);

		assertNull(pv.getSaviMean());
		assertNull(pv.getVegetationScore());
	}

	@Test
	void identifiant_nul_ne_declenche_aucune_requete() {
		ParkGardenView pv = new ParkGardenView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", pv, (Long) null);

		assertNull(pv.getVegetationScore());
	}

	@Test
	void la_vue_iris_expose_les_quatre_indices() {
		VegetationResults result = result();
		result.setTypeObjet(VegetationResultObjectType.IRIS);
		result.setParcEtJardinId(null);
		result.setIrisFid(42);
		when(vegetationResultsRepository.findByTypeObjetAndIrisFid(
				VegetationResultObjectType.IRIS, 42)).thenReturn(Optional.of(result));
		IrisView view = new IrisView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", view, 42);

		assertEquals(new BigDecimal("0.50"), view.getNdviMean());
		assertEquals(new BigDecimal("0.45"), view.getGndviMean());
		assertEquals(new BigDecimal("0.30"), view.getNdreMean());
		assertEquals(new BigDecimal("0.30"), view.getSaviMean());
		assertEquals("Couvert faible / Pelouse ouverte ou arbustif jeune", view.getVegetationRecouvrement());
	}

	@Test
	void la_vue_cadastre_expose_les_quatre_indices() {
		VegetationResults result = result();
		result.setTypeObjet(VegetationResultObjectType.CADASTRE);
		result.setParcEtJardinId(null);
		result.setCadastreId("59350");
		when(vegetationResultsRepository.findByTypeObjetAndCadastreId(
				VegetationResultObjectType.CADASTRE, "59350")).thenReturn(Optional.of(result));
		CadastreView view = new CadastreView();

		ReflectionTestUtils.invokeMethod(tested, "applyVegetation", view, "59350");

		assertEquals(new BigDecimal("0.50"), view.getNdviMean());
		assertEquals(new BigDecimal("0.30"), view.getSaviMean());
		assertEquals("Élevée", view.getVegetationConfiance());
	}
}
