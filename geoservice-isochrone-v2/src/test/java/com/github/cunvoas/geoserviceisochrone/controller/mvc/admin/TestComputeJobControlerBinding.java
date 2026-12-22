package com.github.cunvoas.geoserviceisochrone.controller.mvc.admin;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationBatchJobService;
import com.github.cunvoas.geoserviceisochrone.service.compute.BatchJobService;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;

class TestComputeJobControlerBinding {

	@Test
	void bindsEpciAndCityQueryParams() throws Exception {
		BatchJobService batchJobService = mock(BatchJobService.class);
		VegetationBatchJobService vegetationBatchJobService = mock(VegetationBatchJobService.class);
		ServiceReadReferences references = mock(ServiceReadReferences.class);
		ApplicationBusinessProperties properties = mock(ApplicationBusinessProperties.class);
		when(properties.getInseeAnnees()).thenReturn(new Integer[] { 2025 });
		when(references.getRegion()).thenReturn(List.of());
		when(references.getCommunauteByRegionId(eq(9L))).thenReturn(List.of());
		when(references.getCityByCommunauteCommuneId(eq(1L))).thenReturn(List.of());
		when(vegetationBatchJobService.getProgressStatsEpciLevel(any(), any(), any())).thenReturn(List.of());
		when(vegetationBatchJobService.getProgressStatsCityLevel(any(), any(), any(), any())).thenReturn(List.of());

		ComputeJobControler controller = new ComputeJobControler(batchJobService,
				vegetationBatchJobService, references, properties);
		MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

		mvc.perform(get("/mvc/management/jobs/vegetation/progress")
				.param("idRegion", "9")
				.param("idCommunauteDeCommunes", "1")
				.param("type", "PARC"))
				.andExpect(status().isOk());

		verify(vegetationBatchJobService).getProgressStatsEpciLevel(eq(1L), isNull(), eq("PARC"));

		// Le formulaire envoie type="" quand le filtre Type est vide : ne doit pas exclure toutes les lignes.
		mvc.perform(get("/mvc/management/jobs/vegetation/progress")
				.param("idRegion", "9")
				.param("idCommunauteDeCommunes", "1")
				.param("type", ""))
				.andExpect(status().isOk());

		verify(vegetationBatchJobService).getProgressStatsEpciLevel(eq(1L), isNull(), isNull());

		mvc.perform(get("/mvc/management/jobs/vegetation/progress")
				.param("idRegion", "9")
				.param("idCommunauteDeCommunes", "1")
				.param("idCommune", "2878")
				.param("type", ""))
				.andExpect(status().isOk());

		verify(vegetationBatchJobService).getProgressStatsCityLevel(eq(2878L), isNull(), isNull(), isNull());
	}
}
