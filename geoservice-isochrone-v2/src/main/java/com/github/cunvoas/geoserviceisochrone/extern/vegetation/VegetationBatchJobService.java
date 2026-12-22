package com.github.cunvoas.geoserviceisochrone.extern.vegetation;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.locationtech.jts.geom.Geometry;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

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

import lombok.extern.slf4j.Slf4j;

/**
 * Traitement par lots des rafraîchissements de végétation (NDVI, NDRE, GNDVI, SAVI).
 *
 * <p>Une demande est déposée dans {@code vegetation_job}, puis cette tâche planifiée la
 * consomme par paquets. La géométrie est lue sur l'objet ciblé : contour du parc
 * ({@code parc_jardin.contour}), contour de l'IRIS ({@code iris_shape.contour}) ou
 * emprise cadastrale ({@code cadastre.geo_shape}).</p>
 *
 * <p>La mesure est stockée dans {@code vegetation_results}, une ligne par objet
 * ({@code type_objet} + identifiant). Si une mesure existe déjà, aucun appel n'est fait,
 * sauf relance forcée par un administrateur.</p>
 */
@Service
@Slf4j
public class VegetationBatchJobService {

	private static final int PAGE_SIZE = 10;

	private final VegetationJobRepository vegetationJobRepository;
	private final VegetationResultsRepository vegetationResultsRepository;
	private final ParkJardinRepository parkJardinRepository;
	private final IrisShapeRepository irisShapeRepository;
	private final CadastreRepository cadastreRepository;
	private final CityRepository cityRepository;
	private final VegetationClientCopernicus clientCopernicus;

	private final AtomicBoolean running = new AtomicBoolean(false);

	/**
	 * Construit le service avec ses repositories et le client Copernicus.
	 */
	public VegetationBatchJobService(VegetationJobRepository vegetationJobRepository,
			VegetationResultsRepository vegetationResultsRepository,
			ParkJardinRepository parkJardinRepository,
			IrisShapeRepository irisShapeRepository,
			CadastreRepository cadastreRepository,
			CityRepository cityRepository,
			VegetationClientCopernicus clientCopernicus) {
		this.vegetationJobRepository = vegetationJobRepository;
		this.vegetationResultsRepository = vegetationResultsRepository;
		this.parkJardinRepository = parkJardinRepository;
		this.irisShapeRepository = irisShapeRepository;
		this.cadastreRepository = cadastreRepository;
		this.cityRepository = cityRepository;
		this.clientCopernicus = clientCopernicus;
	}

	/**
	 * @return vrai si le fournisseur est configuré et actif
	 */
	public boolean isEnabled() {
		return clientCopernicus.isEnabled();
	}

	/**
	 * Indique si une mesure existe déjà pour un parc.
	 * @param parcEtJardinId identifiant du parc
	 * @return vrai si une mesure est stockée
	 */
	public boolean hasResult(Long parcEtJardinId) {
		return vegetationResultsRepository.existsByTypeObjetAndParcEtJardinId(
				VegetationResultObjectType.PARC_ET_JARDIN, parcEtJardinId);
	}

	/**
	 * Dernière date de traitement connue pour un parc.
	 * @param parcEtJardinId identifiant du parc
	 * @return date du dernier traitement, ou null
	 */
	public Date lastRequestDate(Long parcEtJardinId) {
		return vegetationJobRepository
				.findFirstByTypeObjetAndParcEtJardinIdAndProcessedIsNotNullOrderByProcessedDesc(
						VegetationResultObjectType.PARC_ET_JARDIN, parcEtJardinId)
				.map(VegetationJob::getProcessed)
				.orElse(null);
	}

	/**
	 * Statistiques d'avancement au niveau ville.
	 * @param idCommune filtre commune, facultatif
	 * @param idEpci filtre EPCI, facultatif
	 * @param idRegion filtre région, facultatif
	 * @param type filtre type, facultatif
	 * @return statistiques agrégées
	 */
	public List<ComputeJobProgressStat> getProgressStatsCityLevel(Long idCommune, Long idEpci,
			Long idRegion, String type) {
		return mapProgressStats(
				vegetationJobRepository.getProgressStatsCityLevel(idCommune, idEpci, idRegion, type), true);
	}

	/**
	 * Statistiques d'avancement au niveau EPCI.
	 * @param idEpci filtre EPCI, facultatif
	 * @param idRegion filtre région, facultatif
	 * @param type filtre type, facultatif
	 * @return statistiques agrégées
	 */
	public List<ComputeJobProgressStat> getProgressStatsEpciLevel(Long idEpci, Long idRegion,
			String type) {
		return mapProgressStats(
				vegetationJobRepository.getProgressStatsEpciLevel(idEpci, idRegion, type), false);
	}

	/**
	 * Convertit les lignes brutes de statistiques d'avancement en objets métier.
	 * @param rawStats lignes brutes de la requête
	 * @param hasCityName vrai si la colonne ville est présente
	 * @return statistiques d'avancement
	 */
	private List<ComputeJobProgressStat> mapProgressStats(List<Object[]> rawStats, boolean hasCityName) {
		List<ComputeJobProgressStat> stats = new ArrayList<>();
		for (Object[] row : rawStats) {
			ComputeJobProgressStat stat = new ComputeJobProgressStat();
			stat.setEpciName((String) row[0]);
			stat.setCityName(hasCityName ? (String) row[1] : null);
			stat.setType((String) row[2]);
			stat.setToProcess(((Number) row[3]).longValue());
			stat.setInProcess(((Number) row[4]).longValue());
			stat.setProcessed(((Number) row[5]).longValue());
			stat.setInError(((Number) row[6]).longValue());
			stats.add(stat);
		}
		return stats;
	}

	/**
	 * Demande la végétation pour un parc, si la donnée n'existe pas déjà.
	 * Le contour provient de {@code parc_jardin.contour}.
	 *
	 * @param parcEtJardinId identifiant du parc
	 * @return vrai si une demande a été déposée
	 */
	public boolean requestForParc(Long parcEtJardinId) {
		if (!isEnabled() || parcEtJardinId == null) {
			return false;
		}
		ParcEtJardin parc = parkJardinRepository.findById(parcEtJardinId).orElse(null);
		if (parc == null || parc.getContour() == null) {
			return false;
		}
		if (hasResult(parcEtJardinId)) {
			return false;
		}
		return enqueue(VegetationResultObjectType.PARC_ET_JARDIN, parcEtJardinId, null, null, false);
	}

	/**
	 * Dépose un job par parc d'une ville.
	 * @param cityId identifiant de la ville
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestParksForCity(Long cityId, boolean force) {
		if (!isEnabled() || cityId == null) {
			return 0;
		}
		return requestParksForCity(cityRepository.findById(cityId).orElse(null), force);
	}

	/**
	 * Dépose un job par parc des villes d'un EPCI.
	 * @param com2coId identifiant de la communauté de communes
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestParksForCom2Co(Long com2coId, boolean force) {
		if (!isEnabled() || com2coId == null) {
			return 0;
		}
		int count = 0;
		for (City city : cityRepository.findByCommunauteCommuneId(com2coId)) {
			count += requestParksForCity(city, force);
		}
		return count;
	}

	private int requestParksForCity(City city, boolean force) {
		if (city == null) {
			return 0;
		}
		int count = 0;
		for (ParcEtJardin parc : parkJardinRepository.findByCityId(city.getId())) {
			if (parc.getContour() == null) {
				continue;
			}
			if (!force && hasResult(parc.getId())) {
				continue;
			}
			if (enqueue(VegetationResultObjectType.PARC_ET_JARDIN, parc.getId(), null, null, force)) {
				count++;
			}
		}
		return count;
	}

	/**
	 * Dépose un job par IRIS d'une ville.
	 * @param cityId identifiant de la ville
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestIrisForCity(Long cityId, boolean force) {
		if (!isEnabled() || cityId == null) {
			return 0;
		}
		return requestIrisForCity(cityRepository.findById(cityId).orElse(null), force);
	}

	/**
	 * Dépose un job par IRIS des villes d'un EPCI.
	 * @param com2coId identifiant de la communauté de communes
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestIrisForCom2Co(Long com2coId, boolean force) {
		if (!isEnabled() || com2coId == null) {
			return 0;
		}
		int count = 0;
		for (City city : cityRepository.findByCommunauteCommuneId(com2coId)) {
			count += requestIrisForCity(city, force);
		}
		return count;
	}

	private int requestIrisForCity(City city, boolean force) {
		if (city == null || city.getInseeCode() == null) {
			return 0;
		}
		int count = 0;
		for (IrisShape iris : irisShapeRepository.findByCodeInsee(city.getInseeCode())) {
			if (iris.getFid() == null || iris.getContour() == null) {
				continue;
			}
			if (!force && vegetationResultsRepository.existsByTypeObjetAndIrisFid(
					VegetationResultObjectType.IRIS, iris.getFid())) {
				continue;
			}
			if (enqueue(VegetationResultObjectType.IRIS, null, iris.getFid(), null, force)) {
				count++;
			}
		}
		return count;
	}

	/**
	 * Dépose un job pour le cadastre d'une ville.
	 * @param cityId identifiant de la ville
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestCadastreForCity(Long cityId, boolean force) {
		if (!isEnabled() || cityId == null) {
			return 0;
		}
		return requestCadastreForCity(cityRepository.findById(cityId).orElse(null), force);
	}

	/**
	 * Dépose un job pour le cadastre de chaque ville d'un EPCI.
	 * @param com2coId identifiant de la communauté de communes
	 * @param force vrai pour relancer même si une mesure existe
	 * @return nombre de jobs déposés
	 */
	public int requestCadastreForCom2Co(Long com2coId, boolean force) {
		if (!isEnabled() || com2coId == null) {
			return 0;
		}
		int count = 0;
		for (City city : cityRepository.findByCommunauteCommuneId(com2coId)) {
			count += requestCadastreForCity(city, force);
		}
		return count;
	}

	private int requestCadastreForCity(City city, boolean force) {
		if (city == null || city.getInseeCode() == null) {
			return 0;
		}
		Cadastre cadastre = cadastreRepository.findById(city.getInseeCode()).orElse(null);
		if (cadastre == null || cadastre.getGeoShape() == null) {
			return 0;
		}
		if (!force && vegetationResultsRepository.existsByTypeObjetAndCadastreId(
				VegetationResultObjectType.CADASTRE, cadastre.getIdInsee())) {
			return 0;
		}
		return enqueue(VegetationResultObjectType.CADASTRE, null, null, cadastre.getIdInsee(), force) ? 1 : 0;
	}

	/**
	 * Dépose ou redépose un job pour un objet, idempotent sur sa clé.
	 */
	private boolean enqueue(VegetationResultObjectType type, Long parcEtJardinId, Integer irisFid,
			String cadastreId, boolean force) {
		Optional<VegetationJob> existing = findJob(type, parcEtJardinId, irisFid, cadastreId);
		VegetationJob job;
		if (existing.isPresent()) {
			job = existing.get();
			if (ComputeJobStatusEnum.IN_PROCESS.equals(job.getStatus())) {
				return false;
			}
			if (!force && ComputeJobStatusEnum.TO_PROCESS.equals(job.getStatus())) {
				return true;
			}
			job.setStatus(ComputeJobStatusEnum.TO_PROCESS);
			job.setDemand(new Date());
			job.setProcessed(null);
			job.setForce(force);
		} else {
			job = new VegetationJob();
			job.setTypeObjet(type);
			job.setParcEtJardinId(parcEtJardinId);
			job.setIrisFid(irisFid);
			job.setCadastreId(cadastreId);
			job.setForce(force);
		}
		vegetationJobRepository.save(job);
		return true;
	}

	private Optional<VegetationJob> findJob(VegetationResultObjectType type, Long parcEtJardinId,
			Integer irisFid, String cadastreId) {
		return switch (type) {
			case PARC_ET_JARDIN -> vegetationJobRepository
					.findByTypeObjetAndParcEtJardinId(type, parcEtJardinId);
			case IRIS -> vegetationJobRepository.findByTypeObjetAndIrisFid(type, irisFid);
			case CADASTRE -> vegetationJobRepository.findByTypeObjetAndCadastreId(type, cadastreId);
		};
	}

	/**
	 * Consomme la file par lot de {@value #PAGE_SIZE}, pour les trois types d'objets.
	 */
	@Scheduled(fixedDelayString = "${application.ndvi.batch.delay-seconds:300}",
			initialDelayString = "${application.ndvi.batch.initial-delay-seconds:60}",
			timeUnit = TimeUnit.SECONDS)
	public void processJobs() {
		if (!isEnabled() || !running.compareAndSet(false, true)) {
			return;
		}
		try {
			// shortcut: un seul lot par cycle car le scheduler est mono-thread,
			// augmenter si un TaskScheduler dédié est ajouté.
			for (VegetationResultObjectType type : VegetationResultObjectType.values()) {
				List<VegetationJob> jobs = vegetationJobRepository
						.findByStatusAndTypeObjetOrderByDemandAsc(ComputeJobStatusEnum.TO_PROCESS,
								type, Pageable.ofSize(PAGE_SIZE));
				for (VegetationJob job : jobs) {
					processOne(job);
				}
			}
		} finally {
			running.set(false);
		}
	}

	/**
	 * Traite un job : marque {@code IN_PROCESS}, récupère la géométrie de l'objet,
	 * ignore l'appel si une mesure existe (sauf relance forcée), puis enregistre la
	 * mesure dans {@code vegetation_results}.
	 */
	void processOne(VegetationJob job) {
		job.setStatus(ComputeJobStatusEnum.IN_PROCESS);
		job.setProcessed(new Date());
		vegetationJobRepository.save(job);

		try {
			Target target = resolveTarget(job);
			if (target == null || target.geometry == null) {
				log.warn("Végétation impossible pour {}-{} : objet ou géométrie absents",
						job.getTypeObjet(), targetId(job));
				job.setStatus(ComputeJobStatusEnum.IN_ERROR);
				return;
			}

			if (!job.isForce() && target.hasResult) {
				job.setStatus(ComputeJobStatusEnum.PROCESSED);
				return;
			}

			Optional<VegetationStatistics> stats = clientCopernicus
					.fetchVegetation(targetId(job), target.geometry);
			Date requestDate = new Date();
			if (stats.isPresent()) {
				vegetationResultsRepository.saveMeasurement(toResult(job, requestDate, stats.get()));
			}
			job.setStatus(ComputeJobStatusEnum.PROCESSED);
		} catch (Exception e) {
			log.warn("Végétation non récupérée pour {}-{} : {}",
					job.getTypeObjet(), targetId(job), errorMessage(e));
			job.setStatus(ComputeJobStatusEnum.IN_ERROR);
		} finally {
			job.setProcessed(new Date());
			job.setForce(false);
			vegetationJobRepository.save(job);
		}
	}

	/**
	 * Objet ciblé résolu : géométrie à interroger et présence d'une mesure existante.
	 */
	private record Target(Geometry geometry, boolean hasResult) {
	}

	private Target resolveTarget(VegetationJob job) {
		return switch (job.getTypeObjet()) {
			case PARC_ET_JARDIN -> {
				ParcEtJardin parc = parkJardinRepository.findById(job.getParcEtJardinId()).orElse(null);
				yield parc == null ? null : new Target(parc.getContour(),
						vegetationResultsRepository.existsByTypeObjetAndParcEtJardinId(
								VegetationResultObjectType.PARC_ET_JARDIN, job.getParcEtJardinId()));
			}
			case IRIS -> {
				IrisShape iris = irisShapeRepository.findByFid(job.getIrisFid()).orElse(null);
				yield iris == null ? null : new Target(iris.getContour(),
						vegetationResultsRepository.existsByTypeObjetAndIrisFid(
								VegetationResultObjectType.IRIS, job.getIrisFid()));
			}
			case CADASTRE -> {
				Cadastre cadastre = cadastreRepository.findById(job.getCadastreId()).orElse(null);
				yield cadastre == null ? null : new Target(cadastre.getGeoShape(),
						vegetationResultsRepository.existsByTypeObjetAndCadastreId(
								VegetationResultObjectType.CADASTRE, job.getCadastreId()));
			}
		};
	}

	private static Object targetId(VegetationJob job) {
		return switch (job.getTypeObjet()) {
			case PARC_ET_JARDIN -> job.getParcEtJardinId();
			case IRIS -> job.getIrisFid();
			case CADASTRE -> job.getCadastreId();
		};
	}

	/**
	 * Convertit une réponse Copernicus en mesure persistable pour l'objet du job.
	 */
	private VegetationResults toResult(VegetationJob job, Date requestedAt, VegetationStatistics stats) {
		VegetationResults result = new VegetationResults();
		result.setTypeObjet(job.getTypeObjet());
		result.setParcEtJardinId(job.getParcEtJardinId());
		result.setIrisFid(job.getIrisFid());
		result.setCadastreId(job.getCadastreId());
		result.setNdviRequestDate(requestedAt);
		result.setNdviAcquisitionDate(stats.acquisitionDate());
		applyStats(result, stats);
		return result;
	}

	/**
	 * Recopie les indices NDVI, NDRE, GNDVI et SAVI de la réponse dans le résultat.
	 * @param result mesure à compléter
	 * @param stats statistiques Copernicus
	 */
	private void applyStats(VegetationResults result, VegetationStatistics stats) {
		if (stats.ndvi() != null) {
			result.setNdviMean(stats.ndvi().mean());
			result.setNdviMin(stats.ndvi().min());
			result.setNdviMax(stats.ndvi().max());
			result.setNdviStddev(stats.ndvi().stdDev());
		}
		if (stats.ndre() != null) {
			result.setNdreMean(stats.ndre().mean());
			result.setNdreMin(stats.ndre().min());
			result.setNdreMax(stats.ndre().max());
			result.setNdreStddev(stats.ndre().stdDev());
		}
		if (stats.gndvi() != null) {
			result.setGndviMean(stats.gndvi().mean());
			result.setGndviMin(stats.gndvi().min());
			result.setGndviMax(stats.gndvi().max());
			result.setGndviStddev(stats.gndvi().stdDev());
		}
		if (stats.savi() != null) {
			result.setSaviMean(stats.savi().mean());
			result.setSaviMin(stats.savi().min());
			result.setSaviMax(stats.savi().max());
			result.setSaviStddev(stats.savi().stdDev());
		}
	}

	/**
	 * Message d'erreur avec sa cause racine pour le diagnostic.
	 * @param e exception
	 * @return message lisible
	 */
	private static String errorMessage(Throwable e) {
		Throwable root = e;
		while (root.getCause() != null && root.getCause() != root) {
			root = root.getCause();
		}
		if (root == e) {
			return String.valueOf(e.getMessage());
		}
		return e.getMessage() + " (cause : " + root.getClass().getSimpleName() + ": " + root.getMessage() + ")";
	}

	/**
	 * Recycle les jobs bloqués en {@code IN_PROCESS} depuis plus de 8h15.
	 */
	@Scheduled(cron = "0 25 */4 * * *")
	public void recycleUndoneJobs() {
		Date oldDate = hoursAgo(8, 15);
		List<VegetationJob> jobs = vegetationJobRepository.findOnStartUnfinishedProcessed(oldDate);
		for (VegetationJob job : jobs) {
			job.setDemand(new Date());
			job.setStatus(ComputeJobStatusEnum.TO_PROCESS);
			vegetationJobRepository.save(job);
		}
		if (!jobs.isEmpty()) {
			log.warn("{} jobs végétation bloqués remis en file", jobs.size());
		}
	}

	/**
	 * Rejoue quotidiennement les jobs en erreur depuis la veille.
	 */
	@Scheduled(cron = "0 20 0 * * *")
	public void recycleErrorJobs() {
		Date oldDate = hoursAgo(24, 0);
		List<VegetationJob> jobs = vegetationJobRepository.findOnErrorAndProcessed(oldDate);
		for (VegetationJob job : jobs) {
			job.setDemand(new Date());
			job.setStatus(ComputeJobStatusEnum.TO_PROCESS);
			vegetationJobRepository.save(job);
		}
		if (!jobs.isEmpty()) {
			log.warn("{} jobs végétation en erreur remis en file", jobs.size());
		}
	}

	/**
	 * Date située à la durée donnée avant maintenant.
	 * @param hours nombre d'heures à retrancher
	 * @param minutes nombre de minutes à retrancher
	 * @return date calculée
	 */
	private static Date hoursAgo(int hours, int minutes) {
		Calendar cal = Calendar.getInstance();
		cal.add(Calendar.HOUR, -hours);
		cal.add(Calendar.MINUTE, -minutes);
		return cal.getTime();
	}
}
