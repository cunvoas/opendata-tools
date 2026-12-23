package com.github.cunvoas.geoserviceisochrone.controller.mvc.vegetation;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.controller.form.FormParkNew;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController;
import com.github.cunvoas.geoserviceisochrone.controller.geojson.VegetationController.VegetationSummaries;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.model.opendata.Region;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Liste des restitutions de végétation par EPCI ou commune.
 */
@Controller
@RequestMapping("/mvc/vegetation")
public class MvcVegetationControler {

	/** Synthèse de végétation d'un territoire (EPCI ou commune). */
	public record VegetationTerritorySummary(Long id, String name, String regionName, long total, long withNdvi,
			String latestAcquisitionDate, String publicUrl, boolean city) {
	}

	private final VegetationController vegetationController;
	private final ApplicationBusinessProperties applicationBusinessProperties;
	private final ServiceReadReferences serviceReadReferences;

	/**
	 * Constructeur d'injection du contrôleur de restitution de végétation par territoire.
	 * @param vegetationController contrôleur REST des mesures de végétation
	 * @param applicationBusinessProperties propriétés métier (site public)
	 * @param serviceReadReferences service des référentiels
	 */
	public MvcVegetationControler(VegetationController vegetationController,
			ApplicationBusinessProperties applicationBusinessProperties,
			ServiceReadReferences serviceReadReferences) {
		this.vegetationController = vegetationController;
		this.applicationBusinessProperties = applicationBusinessProperties;
		this.serviceReadReferences = serviceReadReferences;
	}

	/**
	 * Affiche les cartes de végétation du territoire sélectionné.
	 * @param idRegion région sélectionnée, facultative
	 * @param idCommunauteDeCommunes EPCI sélectionné, facultatif
	 * @param idCommune commune sélectionnée, facultative
	 * @param request requête HTTP, pour distinguer premier affichage et choix explicite
	 * @param model modèle de la vue
	 * @return page des synthèses de végétation
	 */
	@GetMapping
	public String list(@RequestParam(name = "idRegion", required = false) Long idRegion,
			@RequestParam(name = "idCommunauteDeCommunes", required = false) Long idCommunauteDeCommunes,
			@RequestParam(name = "idCommune", required = false) Long idCommune,
			HttpServletRequest request,
			Model model) {
		// Premier affichage : reprendre la localisation du contributeur comme newPark.
		if (idRegion == null && idCommunauteDeCommunes == null && idCommune == null
				&& !request.getParameterMap().containsKey("idRegion")
				&& !request.getParameterMap().containsKey("idCommunauteDeCommunes")
				&& !request.getParameterMap().containsKey("idCommune")) {
			FormParkNew userLocation = new FormParkNew();
			userLocation.autoLocate();
			idRegion = userLocation.getIdRegion();
			idCommunauteDeCommunes = userLocation.getIdCommunauteDeCommunes();
			idCommune = userLocation.getIdCommune();
		}
		final Long regionId = idRegion;
		final Long com2coId = idCommunauteDeCommunes;
		final Long communeId = idCommune;
		String publicBase = publicBase();

		List<Region> regions = serviceReadReferences.getRegion();
		List<CommunauteCommune> communautes = regionId == null
				? List.of()
				: serviceReadReferences.getCommunauteByRegionId(regionId);
		// Un EPCI ou une commune d'une autre branche du sélecteur est ignoré.
		Long selectedCom2co = com2coId != null && communautes.stream()
				.anyMatch(com2co -> com2co.getId().equals(com2coId))
						? com2coId
						: null;
		List<City> communes;
		if (selectedCom2co == null) {
			communes = regionId == null ? List.of() : serviceReadReferences.getCityByRegionId(regionId);
		} else {
			communes = serviceReadReferences.getCityByCommunauteCommuneId(selectedCom2co);
		}
		Long selectedCity = communeId != null && communes.stream()
				.anyMatch(city -> city.getId().equals(communeId)) ? communeId : null;

		List<VegetationTerritorySummary> territories;
		if (selectedCity != null) {
			territories = List.of(toTerritoryOfCity(serviceReadReferences.getCityById(selectedCity), publicBase));
		} else if (selectedCom2co != null) {
			territories = List.of(toTerritoryOfEpci(serviceReadReferences.getCommunauteCommuneById(selectedCom2co),
					publicBase));
		} else {
			// La région ne déclenche aucun calcul : elle filtre seulement les EPCI et les villes.
			territories = List.of();
		}

		City city = selectedCity == null ? null : serviceReadReferences.getCityById(selectedCity);
		model.addAttribute("territories", territories);
		model.addAttribute("regions", regions);
		model.addAttribute("communautesDeCommunes", communautes);
		model.addAttribute("communes", communes);
		model.addAttribute("selectedRegionId", regionId);
		model.addAttribute("selectedCommunauteDeCommunesId", selectedCom2co);
		model.addAttribute("selectedCommuneId", selectedCity);
		model.addAttribute("selectedCommuneName", city == null ? "" : city.getName());
		return "listVegetationTerritories";
	}

	/**
	 * Construit la synthèse de végétation d'un EPCI avec son lien vers la page publique.
	 * @param com2co communauté de communes
	 * @param publicBase adresse du site public, sans slash final
	 * @return synthèse de végétation de l'EPCI
	 */
	private VegetationTerritorySummary toTerritoryOfEpci(CommunauteCommune com2co, String publicBase) {
		VegetationSummaries summaries = vegetationController.summaries(com2co.getId());
		Region region = com2co.getRegion();
		// La région permet au sélecteur de localisation de la page publique d'afficher l'EPCI.
		String regionParam = region == null ? "" : "region=" + region.getId() + "&";
		String publicUrl = publicBase + "/vegetation?" + regionParam + "com2co=" + com2co.getId();
		String regionName = region == null ? null : region.getName();
		return new VegetationTerritorySummary(com2co.getId(), com2co.getName(), regionName,
				summaries.total(), summaries.withNdvi(), summaries.latestAcquisitionDate(), publicUrl, false);
	}

	/**
	 * Construit la synthèse de végétation d'une commune avec son lien vers la page publique.
	 * @param city commune
	 * @param publicBase adresse du site public, sans slash final
	 * @return synthèse de végétation de la commune
	 */
	private VegetationTerritorySummary toTerritoryOfCity(City city, String publicBase) {
		VegetationSummaries summaries = vegetationController.summaries(null, city.getInseeCode());
		CommunauteCommune com2co = city.getCommunauteCommune();
		Region region = city.getRegion() != null ? city.getRegion() : (com2co == null ? null : com2co.getRegion());
		StringBuilder url = new StringBuilder(publicBase).append("/vegetation?");
		if (region != null) {
			url.append("region=").append(region.getId()).append("&");
		}
		if (com2co != null) {
			url.append("com2co=").append(com2co.getId()).append("&");
		}
		url.append("city=").append(city.getInseeCode());
		return new VegetationTerritorySummary(com2co == null ? null : com2co.getId(), city.getName(),
				region == null ? null : region.getName(), summaries.total(), summaries.withNdvi(),
				summaries.latestAcquisitionDate(), url.toString(), true);
	}

	/**
	 * Adresse du site public, sans slash final.
	 * @return adresse du site public, chaîne vide si non configurée
	 */
	private String publicBase() {
		String base = applicationBusinessProperties.getSitePublique();
		if (base == null) {
			return "";
		}
		return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
	}
}
