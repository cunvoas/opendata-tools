package com.github.cunvoas.geoserviceisochrone.controller.mvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ExtendedModelMap;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController.VegetationSummaries;
import com.github.cunvoas.geoserviceisochrone.controller.mvc.vegetation.MvcVegetationControler;
import com.github.cunvoas.geoserviceisochrone.controller.mvc.vegetation.MvcVegetationControler.VegetationTerritorySummary;
import com.github.cunvoas.geoserviceisochrone.model.admin.Contributeur;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Region;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;

class TestMvcVegetationControler {

	private static final long REGION_ID = 9L;
	private static final long COM2CO_ID = 1L;
	private static final long CITY_ID = 2878L;

	private MvcVegetationControler tested;
	private ExtendedModelMap model;
	private City city;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		VegetationController vegetationController = mock(VegetationController.class);
		ApplicationBusinessProperties properties = mock(ApplicationBusinessProperties.class);
		ServiceReadReferences references = mock(ServiceReadReferences.class);

		Region region = new Region();
		region.setId(REGION_ID);
		region.setName("Hauts-de-France");
		CommunauteCommune com2co = new CommunauteCommune();
		com2co.setId(COM2CO_ID);
		com2co.setName("MEL");
		com2co.setRegion(region);
		city = new City();
		city.setId(CITY_ID);
		city.setName("Lille");
		city.setInseeCode("59350");
		city.setCommunauteCommune(com2co);
		city.setRegion(region);

		when(properties.getSitePublique()).thenReturn("https://public/");
		when(references.getRegion()).thenReturn(List.of(region));
		when(references.getCommunauteByRegionId(REGION_ID)).thenReturn(List.of(com2co));
		when(references.getCityByCommunauteCommuneId(COM2CO_ID)).thenReturn(List.of(city));
		when(references.getCityByRegionId(REGION_ID)).thenReturn(List.of(city));
		when(references.getCityById(CITY_ID)).thenReturn(city);
		when(references.getCommunauteCommuneById(COM2CO_ID)).thenReturn(com2co);
		when(vegetationController.summaries(COM2CO_ID))
				.thenReturn(new VegetationSummaries(10, 4, "2025-06-10", List.of()));
		when(vegetationController.summaries(null, "59350"))
				.thenReturn(new VegetationSummaries(3, 2, "2025-06-10", List.of()));

		tested = new MvcVegetationControler(vegetationController, properties, references);
		model = new ExtendedModelMap();
	}

	@Test
	void preselectsUserLocationOnFirstVisit() {
		Contributeur contributor = new Contributeur();
		contributor.setIdRegion(REGION_ID);
		contributor.setIdCommunauteCommune(COM2CO_ID);
		contributor.setIdCommune(CITY_ID);
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(contributor, null));
		try {
			tested.list(null, null, null, new MockHttpServletRequest(), model);

			assertEquals(REGION_ID, model.get("selectedRegionId"));
			assertEquals(COM2CO_ID, model.get("selectedCommunauteDeCommunesId"));
			assertEquals(CITY_ID, model.get("selectedCommuneId"));
			assertTrue(territories().get(0).city());
		} finally {
			SecurityContextHolder.clearContext();
		}
	}

	@Test
	void keepsAllRegionsWhenExplicitlySelected() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setParameter("idRegion", "");

		tested.list(null, null, null, request, model);

		assertNull(model.get("selectedRegionId"));
		assertNull(model.get("selectedCommunauteDeCommunesId"));
	}

	@Test
	void doesNotListTerritoriesWhenOnlyARegionIsSelected() {
		tested.list(REGION_ID, null, null, new MockHttpServletRequest(), model);
		assertTrue(territories().isEmpty());
	}

	@Test
	void listsTheSelectedEpci() {
		tested.list(REGION_ID, COM2CO_ID, null, new MockHttpServletRequest(), model);
		assertEquals(1, territories().size());
		assertEquals("MEL", territories().get(0).name());
		assertEquals("https://public/vegetation?region=9&com2co=1", territories().get(0).publicUrl());
	}

	@Test
	void showsTheCityWhenACityIsSelected() {
		tested.list(REGION_ID, COM2CO_ID, CITY_ID, new MockHttpServletRequest(), model);

		VegetationTerritorySummary territory = territories().get(0);
		assertTrue(territory.city());
		assertEquals("Lille", territory.name());
		assertEquals(3, territory.total());
		assertEquals("https://public/vegetation?region=9&com2co=1&city=59350", territory.publicUrl());
	}

	@SuppressWarnings("unchecked")
	private List<VegetationTerritorySummary> territories() {
		return (List<VegetationTerritorySummary>) model.get("territories");
	}
}
