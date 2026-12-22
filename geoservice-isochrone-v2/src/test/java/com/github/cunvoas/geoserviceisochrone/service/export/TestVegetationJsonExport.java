package com.github.cunvoas.geoserviceisochrone.service.export;

import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.repo.vegetation.VegetationResultsRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CommunauteCommuneRepository;

/**
 * Classe de test « détournée » pour produire les JSON statiques NDVI consommés par le front public :
 * data/ndvi/&lt;com2coId&gt;/ndvi_&lt;com2coId&gt;.json (EPCI) et
 * data/ndvi/&lt;com2coId&gt;/&lt;inseeCode&gt;/ndvi_&lt;inseeCode&gt;.json (communes ayant des mesures).
 *
 * <p>Export manuel : retirer {@link Disabled} puis lancer
 * {@code mvn -Dtest=TestVegetationJsonExport#exportNdviJson test}.
 * La sortie liste chaque répertoire et chaque ville écrits.</p>
 */
@SpringBootTest
@ActiveProfiles({"dev"})
@Disabled("Export manuel : retirer @Disabled pour générer les JSON statiques NDVI")
class TestVegetationJsonExport {

	@Autowired
	private ServicePublicationExporter servicePublicationExporter;

	@Autowired
	private VegetationResultsRepository vegetationResultsRepository;

	@Autowired
	private CommunauteCommuneRepository communauteCommuneRepository;

	@Test
	void exportNdviJson() {
		try {
			for (CommunauteCommune com2co : communauteCommuneRepository
					.findAllById(vegetationResultsRepository.findCom2coIdsWithParks())) {
				Map<String, String> cityLabels = new HashMap<>();
				for (City city : com2co.getCities()) {
					cityLabels.put(city.getInseeCode(), city.getName() + " (" + city.getInseeCode() + ")");
				}
				for (File file : servicePublicationExporter.writeVegetationJson(com2co)) {
					// un fichier de commune est dans <com2coId>/<inseeCode>/, celui de l'EPCI dans <com2coId>/
					boolean isCity = file.getParentFile().getParentFile().getName().equals(String.valueOf(com2co.getId()));
					String where = isCity
							? "ville " + cityLabels.get(file.getParentFile().getName())
							: "EPCI " + com2co.getName();
					System.out.println("NDVI " + where + " -> " + file);
				}
			}
		} catch (Exception e) {
			fail("Export des JSON NDVI impossible", e);
		}
	}
}
