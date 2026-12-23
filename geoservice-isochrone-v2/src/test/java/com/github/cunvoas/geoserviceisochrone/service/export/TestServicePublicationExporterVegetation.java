package com.github.cunvoas.geoserviceisochrone.service.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.GeoJsonCadastreController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController.VegetationSummaries;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController.VegetationSummary;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CadastreRepository;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;
import com.github.cunvoas.geoserviceisochrone.service.map.GeoMapServiceV2;

import tools.jackson.databind.ObjectMapper;

/**
 * Répertoires et villes écrits par l'export NDVI (même principe que les dossiers des carrés de
 * {@link TestPublishService}) : un dossier par EPCI, un sous-dossier par ville ayant des mesures.
 */
class TestServicePublicationExporterVegetation {

	private static final String LILLE = "59350";
	private static final String ROUBAIX = "59512";

	@TempDir
	Path tempDir;

	private final ObjectMapper objectMapper = new ObjectMapper();
	private VegetationController ndviController;
	private ServicePublicationExporter tested;
	private CommunauteCommune com2co;

	@BeforeEach
	void setUp() {
		ApplicationBusinessProperties properties = mock(ApplicationBusinessProperties.class);
		when(properties.getJsonFileFolder()).thenReturn(tempDir.toString());
		ndviController = mock(VegetationController.class);
		tested = new ServicePublicationExporter(objectMapper, properties, mock(ServiceReadReferences.class),
				mock(CadastreRepository.class), mock(GeoJsonCadastreController.class), mock(GeoMapServiceV2.class),
				ndviController);

		com2co = new CommunauteCommune();
		com2co.setId(1L);
		com2co.setCities(List.of(city(2878L, "LILLE", LILLE), city(27046L, "ROUBAIX", ROUBAIX)));
	}

	@Test
	void writesTheEpciFileAndTheFileOfEachCityWithMeasures() throws Exception {
		stubLilleWithMeasuresRoubaixWithout();

		List<File> written = tested.writeVegetationJson(com2co);

		assertEquals(List.of(
				tempDir.resolve("data/ndvi/1/ndvi_1.json").toFile(),
				tempDir.resolve("data/ndvi/1/59350/ndvi_59350.json").toFile()), written);
		assertTrue(Files.isRegularFile(tempDir.resolve("data/ndvi/1/ndvi_1.json")));
		assertTrue(Files.isRegularFile(tempDir.resolve("data/ndvi/1/59350/ndvi_59350.json")));
	}

	@Test
	void createsNoDirectoryForACityWithoutMeasures() throws Exception {
		stubLilleWithMeasuresRoubaixWithout();

		tested.writeVegetationJson(com2co);

		assertFalse(Files.exists(tempDir.resolve("data/ndvi/1/59512")));
	}

	@Test
	void cityFileHoldsOnlyTheParksOfThatCity() throws Exception {
		stubLilleWithMeasuresRoubaixWithout();

		tested.writeVegetationJson(com2co);

		VegetationSummaries lille = objectMapper.readValue(
				tempDir.resolve("data/ndvi/1/59350/ndvi_59350.json").toFile(), VegetationSummaries.class);
		assertEquals(230, lille.total());
		assertEquals(List.of("Citadelle"), lille.parks().stream().map(VegetationSummary::name).toList());
	}

	@Test
	void writesTheEpciFileEvenWhenNoCityHasMeasures() throws Exception {
		when(ndviController.summaries(1L)).thenReturn(summaries(5, 0));
		when(ndviController.summaries(null, LILLE)).thenReturn(summaries(3, 0));
		when(ndviController.summaries(null, ROUBAIX)).thenReturn(summaries(2, 0));

		List<File> written = tested.writeVegetationJson(com2co);

		assertEquals(1, written.size());
		try (Stream<Path> children = Files.list(tempDir.resolve("data/ndvi/1"))) {
			assertEquals(List.of("ndvi_1.json"), children.map(p -> p.getFileName().toString()).toList());
		}
	}

	private void stubLilleWithMeasuresRoubaixWithout() {
		when(ndviController.summaries(1L)).thenReturn(summaries(788, 230, "Citadelle", "Parc A"));
		when(ndviController.summaries(null, LILLE)).thenReturn(summaries(230, 230, "Citadelle"));
		when(ndviController.summaries(null, ROUBAIX)).thenReturn(summaries(5, 0));
	}

	private City city(long id, String name, String insee) {
		City city = new City();
		city.setId(id);
		city.setName(name);
		city.setInseeCode(insee);
		return city;
	}

	private VegetationSummaries summaries(long total, long withNdvi, String... parkNames) {
		List<VegetationSummary> parks = Arrays.stream(parkNames)
				.map(name -> new VegetationSummary("1", name, new BigDecimal("1200"), new BigDecimal("0.5"),
						new BigDecimal("0.1"), new BigDecimal("0.9"), new BigDecimal("0.2"),
						null, null, null, null, null, null, null, null,
						null, null, null, null,
						new com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationEvaluator.VegetationEvaluation(
								"Couvert dense / Strate arborée ou parc mature", 42.0, "Élevée",
								"Normal", "Homogène", false),
						"2025-06-16"))
				.toList();
		return new VegetationSummaries(total, withNdvi, withNdvi == 0 ? null : "2025-06-16", parks);
	}

	@Test
	void exportedFileCarriesTheFourIndicesAndTheirEvaluation() throws Exception {
		stubLilleWithMeasuresRoubaixWithout();

		tested.writeVegetationJson(com2co);

		String json = Files.readString(tempDir.resolve("data/ndvi/1/59350/ndvi_59350.json"));
		assertTrue(json.contains("\"saviMean\""), "le SAVI doit être exporté");
		assertTrue(json.contains("\"evaluation\""), "l'évaluation de végétation doit être exportée");
		assertTrue(json.contains("\"confiance\""), "le niveau de confiance doit être exporté");
	}
}
