package com.github.cunvoas.geoserviceisochrone.controller.mvc.admin;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.github.cunvoas.geoserviceisochrone.config.property.ApplicationBusinessProperties;
import com.github.cunvoas.geoserviceisochrone.controller.form.FormComputeProgress;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationBatchJobService;
import com.github.cunvoas.geoserviceisochrone.model.admin.Association;
import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobProgressStat;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.service.compute.BatchJobService;
import com.github.cunvoas.geoserviceisochrone.service.entrance.ServiceReadReferences;

import lombok.extern.slf4j.Slf4j;

/**
 * Contrôleur de gestion des tâches de calcul (ComputeJob).
 * Permet d'afficher la page de gestion des jobs de calcul.
 */
@Controller
@RequestMapping("/mvc/management/jobs")
@Slf4j
public class ComputeJobControler {

	private static final String VIEW_PROGRESS = "computeProgress";
	private static final String VIEW_VEGETATION_PROGRESS = "vegetationProgress";
	private static final String FORM_KEY = "progressForm";

	private String formName = "manageJobs";

	private final BatchJobService batchJobService;
	private final VegetationBatchJobService vegetationBatchJobService;
	private final ServiceReadReferences serviceReadReferences;
	private final ApplicationBusinessProperties applicationBusinessProperties;

	/**
	 * Constructeur d'injection du contrôleur de gestion des calculs.
	 * @param batchJobService service des calculs de parcs
	 * @param vegetationBatchJobService service des calculs de végétation
	 * @param serviceReadReferences service des référentiels
	 * @param applicationBusinessProperties propriétés métier (millésimes)
	 */
	@Autowired
	public ComputeJobControler(BatchJobService batchJobService,
	                           VegetationBatchJobService vegetationBatchJobService,
	                           ServiceReadReferences serviceReadReferences,
	                           ApplicationBusinessProperties applicationBusinessProperties) {
		this.batchJobService = batchJobService;
		this.vegetationBatchJobService = vegetationBatchJobService;
		this.serviceReadReferences = serviceReadReferences;
		this.applicationBusinessProperties = applicationBusinessProperties;
	}

	// -------------------------------------------------------------------------
	// GET : affichage initial de la page de progression
	// -------------------------------------------------------------------------

	@GetMapping("/progress")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String getProgress(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		populate(form);
		model.addAttribute(FORM_KEY, form);
		return VIEW_PROGRESS;
	}

	/**
	 * Synthèse de l'avancement des calculs de végétation.
	 * @param form filtres région / EPCI / commune / année
	 * @param model modèle de la vue
	 * @return page de progression de la végétation
	 */
	@GetMapping("/vegetation/progress")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String getVegetationProgress(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		populateVegetation(form);
		model.addAttribute(FORM_KEY, form);
		return VIEW_VEGETATION_PROGRESS;
	}

	// -------------------------------------------------------------------------
	// POST : changement de région
	// -------------------------------------------------------------------------

	@PostMapping("/progress/region")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String changeRegion(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		form.setIdCommunauteDeCommunes(null);
		form.setIdCommune(null);
		return getProgress(form, model);
	}

	// -------------------------------------------------------------------------
	// POST : changement d'EPCI
	// -------------------------------------------------------------------------

	@PostMapping("/progress/epci")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String changeEpci(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		form.setIdCommune(null);
		return getProgress(form, model);
	}

	// -------------------------------------------------------------------------
	// POST : changement de ville
	// -------------------------------------------------------------------------

	@PostMapping("/progress/city")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String changeCity(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		return getProgress(form, model);
	}

	// -------------------------------------------------------------------------
	// POST : changement d'année
	// -------------------------------------------------------------------------

	@PostMapping("/progress/year")
	@PreAuthorize("hasAuthority('ADMINISTRATOR')")
	public String changeYear(@ModelAttribute(FORM_KEY) FormComputeProgress form, Model model) {
		return getProgress(form, model);
	}

	// -------------------------------------------------------------------------
	// Méthode privée de peuplement du modèle
	// -------------------------------------------------------------------------

	private void populate(FormComputeProgress form) {
		populateLists(form);

		// calcul des stats uniquement si un EPCI est sélectionné
		List<ComputeJobProgressStat> stats;
		if (form.getIdCommunauteDeCommunes() == null) {
			// pas d'EPCI → aucun résultat affiché
			stats = new ArrayList<>();
		} else if (form.getIdCommune() != null) {
			// ville sélectionnée → détail par ville
			stats = batchJobService.getProgressStatsCityLevel(
				form.getIdCommune(), null, null, form.getAnnee());
		} else {
			// EPCI sélectionné sans ville → agrégation EPCI (1 ligne par EPCI+année)
			stats = batchJobService.getProgressStatsEpciLevel(
				form.getIdCommunauteDeCommunes(), null, form.getAnnee());
		}
		form.setStats(stats);
	}

	/**
	 * Synthèse végétation : mêmes filtres territoriaux, statistiques issues de vegetation_job.
	 * @param form formulaire à peupler
	 */
	private void populateVegetation(FormComputeProgress form) {
		populateLists(form);

		// Le formulaire envoie type="" quand aucun type n'est choisi : le convertir en null sinon le filtre SQL exclut tout.
		String type = form.getType();
		if (type != null && type.isBlank()) {
			type = null;
			form.setType(null);
		}

		List<ComputeJobProgressStat> stats;
		if (form.getIdCommunauteDeCommunes() == null) {
			stats = new ArrayList<>();
		} else if (form.getIdCommune() != null) {
			stats = vegetationBatchJobService.getProgressStatsCityLevel(
				form.getIdCommune(), null, null, type);
		} else {
			stats = vegetationBatchJobService.getProgressStatsEpciLevel(
				form.getIdCommunauteDeCommunes(), null, type);
		}
		form.setStats(stats);
	}

	/**
	 * Renseigne les listes territoriales et les années disponibles du formulaire.
	 * @param form formulaire à compléter
	 */
	private void populateLists(FormComputeProgress form) {
		// Auto-preset par contexte utilisateur si aucune région n'est encore sélectionnée
		if (form.getIdRegion() == null) {
			form.autoLocate();
			form.setIdCommune(null);
		}

		log.debug("populate() - idRegion={}, idEpci={}, idCommune={}, annee={}",
			form.getIdRegion(), form.getIdCommunauteDeCommunes(), form.getIdCommune(), form.getAnnee());

		// listes (régions toujours chargées)
		form.setRegions(serviceReadReferences.getRegion());

		if (form.getIdRegion() != null) {
			form.setCommunautesDeCommunes(serviceReadReferences.getCommunauteByRegionId(form.getIdRegion()));

			if (form.getIdCommunauteDeCommunes() != null) {
				form.setCommunes(serviceReadReferences.getCityByCommunauteCommuneId(form.getIdCommunauteDeCommunes()));
			} else {
				form.setCommunes(new ArrayList<>());
			}
		} else {
			form.setCommunautesDeCommunes(new ArrayList<>());
			form.setCommunes(new ArrayList<>());
		}

		if (form.getIdCommune() != null) {
			City city = serviceReadReferences.getCityById(form.getIdCommune());
			form.setNameCommune(city != null ? city.getName() : null);
		} else {
			form.setNameCommune(null);
		}

		// années disponibles
		form.setAnnees(List.of(applicationBusinessProperties.getInseeAnnees()));
	}

	// -------------------------------------------------------------------------
	// Page de gestion des jobs (existante)
	// -------------------------------------------------------------------------

	/**
	 * Affiche la page de gestion des jobs de calcul pour l'utilisateur connecté.
	 */
	@GetMapping
	@PreAuthorize("hasAuthority('ADMINISTRATOR') OR hasAuthority('ASSO_MANAGER')")
	public String getMyForm(Model model) {
		List<Association> assos = new ArrayList<>(1);
		model.addAttribute("assos", assos);
		return formName;
	}
}