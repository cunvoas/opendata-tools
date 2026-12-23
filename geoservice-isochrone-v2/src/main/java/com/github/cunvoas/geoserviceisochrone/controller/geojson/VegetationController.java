package com.github.cunvoas.geoserviceisochrone.controller.geojson;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationStatistics;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationEvaluator;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationEvaluator.VegetationEvaluation;
import com.github.cunvoas.geoserviceisochrone.repo.vegetation.VegetationResultsRepository;
import com.github.cunvoas.geoserviceisochrone.repo.vegetation.VegetationResultsRepository.VegetationSummaryProjection;

/**
 * Restitution des mesures de végétation par parc.
 */
@RestController
@RequestMapping("/map/vegetation")
public class VegetationController {

	/**
	 * Résumé de végétation d'un parc : les quatre indices avec leur moyenne, min, max et écart-type,
	 * et l'évaluation de végétation qui en découle.
	 *
	 * @param parkId          identifiant du parc
	 * @param name            nom du parc
	 * @param surface         surface de la zone
	 * @param ndviMean        NDVI moyen
	 * @param ndviMin         NDVI minimal
	 * @param ndviMax         NDVI maximal
	 * @param ndviStddev      écart-type du NDVI
	 * @param ndreMean        NDRE moyen
	 * @param ndreMin         NDRE minimal
	 * @param ndreMax         NDRE maximal
	 * @param ndreStddev      écart-type du NDRE
	 * @param gndviMean       GNDVI moyen
	 * @param gndviMin        GNDVI minimal
	 * @param gndviMax        GNDVI maximal
	 * @param gndviStddev     écart-type du GNDVI
	 * @param saviMean        SAVI moyen
	 * @param saviMin         SAVI minimal
	 * @param saviMax         SAVI maximal
	 * @param saviStddev      écart-type du SAVI
	 * @param evaluation      évaluation de végétation (recouvrement, score, confiance, ...)
	 * @param acquisitionDate date d'acquisition de la mesure
	 */
	public record VegetationSummary(String parkId, String name, BigDecimal surface,
			BigDecimal ndviMean, BigDecimal ndviMin, BigDecimal ndviMax, BigDecimal ndviStddev,
			BigDecimal ndreMean, BigDecimal ndreMin, BigDecimal ndreMax, BigDecimal ndreStddev,
			BigDecimal gndviMean, BigDecimal gndviMin, BigDecimal gndviMax, BigDecimal gndviStddev,
			BigDecimal saviMean, BigDecimal saviMin, BigDecimal saviMax, BigDecimal saviStddev,
			VegetationEvaluation evaluation,
			String acquisitionDate) {
	}

	/** Réponse de l'écran récapitulatif. */
	public record VegetationSummaries(long total, long withNdvi, String latestAcquisitionDate,
			List<VegetationSummary> parks) {
	}

	private final VegetationResultsRepository vegetationResultsRepository;

	/**
	 * Constructeur d'injection du contrôleur de végétation.
	 * @param vegetationResultsRepository dépôt des mesures de végétation
	 */
	@Autowired
	public VegetationController(VegetationResultsRepository vegetationResultsRepository) {
		this.vegetationResultsRepository = vegetationResultsRepository;
	}

	/**
	 * Mesures de végétation des parcs et, facultativement, d'un EPCI.
	 * @param com2co identifiant de la communauté de communes, facultatif
	 * @return summaries
	 */
	public VegetationSummaries summaries(Long com2co) {
		return summaries(com2co, null);
	}

	/**
	 * Mesures de végétation des parcs et, facultativement, d'un EPCI ou d'une commune
	 * (la commune prime sur l'EPCI).
	 * @param com2co identifiant de la communauté de communes, facultatif
	 * @param city code INSEE de la commune, facultatif
	 * @return summaries
	 */
	@CrossOrigin(origins = "${web.cors.allowed-origins}")
	@GetMapping("/summaries")
	public VegetationSummaries summaries(
			@RequestParam(required = false) Long com2co,
			@RequestParam(required = false) String city) {
		List<VegetationSummaryProjection> projections;
		long total;
		if (city != null) {
			projections = vegetationResultsRepository.findSummariesByCity(city);
			total = vegetationResultsRepository.countParksByCity(city);
		} else if (com2co != null) {
			projections = vegetationResultsRepository.findSummariesByCom2co(com2co);
			total = vegetationResultsRepository.countParksByCom2co(com2co);
		} else {
			projections = vegetationResultsRepository.findSummaries();
			total = vegetationResultsRepository.countParks();
		}
		List<VegetationSummary> parks = projections.stream()
				.map(VegetationController::toSummary)
				.toList();
		String latest = parks.stream()
				.map(VegetationSummary::acquisitionDate)
				.filter(Objects::nonNull)
				.max(String::compareTo)
				.orElse(null);
		return new VegetationSummaries(total, parks.size(), latest, parks);
	}

	/**
	 * Construit la synthèse d'une ligne de végétation à partir de la projection de la base.
	 * @param projection résultat agrégé du parc
	 * @return synthèse avec son évaluation de végétation
	 */
	static VegetationSummary toSummary(VegetationSummaryProjection projection) {
		return new VegetationSummary(
				String.valueOf(projection.getParkId()),
				projection.getName(),
				projection.getSurface(),
				projection.getNdviMean(),
				projection.getNdviMin(),
				projection.getNdviMax(),
				projection.getNdviStddev(),
				projection.getNdreMean(),
				projection.getNdreMin(),
				projection.getNdreMax(),
				projection.getNdreStddev(),
				projection.getGndviMean(),
				projection.getGndviMin(),
				projection.getGndviMax(),
				projection.getGndviStddev(),
				projection.getSaviMean(),
				projection.getSaviMin(),
				projection.getSaviMax(),
				projection.getSaviStddev(),
				VegetationEvaluator.evaluate(toStatistics(projection)),
				formatDate(projection.getAcquisitionDate()));
	}

	/**
	 * Convertit la projection en statistiques NDVI, NDRE, GNDVI et SAVI.
	 * @param projection résultat agrégé du parc
	 * @return statistiques pour l'évaluation de végétation
	 */
	private static VegetationStatistics toStatistics(VegetationSummaryProjection projection) {
		return new VegetationStatistics(
				index(projection.getNdviMean(), projection.getNdviMin(), projection.getNdviMax(), projection.getNdviStddev()),
				index(projection.getNdreMean(), projection.getNdreMin(), projection.getNdreMax(), projection.getNdreStddev()),
				index(projection.getGndviMean(), projection.getGndviMin(), projection.getGndviMax(), projection.getGndviStddev()),
				index(projection.getSaviMean(), projection.getSaviMin(), projection.getSaviMax(), projection.getSaviStddev()),
				projection.getAcquisitionDate(),
				null,
				null);
	}

	/**
	 * Construit un indice statistique, ou null si toutes les valeurs sont absentes.
	 * @param mean moyenne
	 * @param min minimum
	 * @param max maximum
	 * @param stdDev écart-type
	 * @return indice statistique, null si aucune valeur
	 */
	private static VegetationStatistics.IndexStatistics index(BigDecimal mean, BigDecimal min, BigDecimal max, BigDecimal stdDev) {
		if (mean == null && min == null && max == null && stdDev == null) {
			return null;
		}
		return new VegetationStatistics.IndexStatistics(mean, min, max, stdDev);
	}

	/**
	 * Formate une date d'acquisition au format ISO (yyyy-MM-dd).
	 * @param date date à formater, peut être null
	 * @return date au format ISO, null si absente
	 */
	private static String formatDate(Date date) {
		if (date == null) {
			return null;
		}
		LocalDate localDate = date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
		return localDate.toString();
	}
}
