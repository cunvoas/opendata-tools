package com.github.cunvoas.geoserviceisochrone.repo.admin;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobStatusEnum;
import com.github.cunvoas.geoserviceisochrone.model.admin.VegetationJob;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;

/**
 * File d'attente persistante des rafraîchissements de végétation.
 */
@Repository
public interface VegetationJobRepository extends JpaRepository<VegetationJob, Long> {

	/**
	 * Jobs à traiter pour un type d'objet, dans l'ordre de demande.
	 * @param status statut recherché
	 * @param typeObjet type d'objet consommé
	 * @param page pagination
	 * @return liste de jobs
	 */
	List<VegetationJob> findByStatusAndTypeObjetOrderByDemandAsc(ComputeJobStatusEnum status,
			VegetationResultObjectType typeObjet, Pageable page);

	/**
	 * Job d'un parc.
	 * @param typeObjet type d'objet
	 * @param parcEtJardinId identifiant du parc
	 * @return job existant
	 */
	Optional<VegetationJob> findByTypeObjetAndParcEtJardinId(VegetationResultObjectType typeObjet,
			Long parcEtJardinId);

	/**
	 * Job d'un IRIS.
	 * @param typeObjet type d'objet
	 * @param irisFid identifiant IRIS
	 * @return job existant
	 */
	Optional<VegetationJob> findByTypeObjetAndIrisFid(VegetationResultObjectType typeObjet, Integer irisFid);

	/**
	 * Job d'un cadastre.
	 * @param typeObjet type d'objet
	 * @param cadastreId code INSEE du cadastre
	 * @return job existant
	 */
	Optional<VegetationJob> findByTypeObjetAndCadastreId(VegetationResultObjectType typeObjet, String cadastreId);

	/**
	 * Jobs restés {@code IN_PROCESS} avant un crash ou redémarrage.
	 * @param processed date limite
	 * @return liste de jobs à rejouer
	 */
	@Query(nativeQuery = true,
			value = "select * from public.vegetation_job where status=1 and processed <= :processed")
	List<VegetationJob> findOnStartUnfinishedProcessed(@Param("processed") Date processed);

	/**
	 * Jobs en erreur depuis un moment.
	 * @param processed date limite
	 * @return liste de jobs à rejouer
	 */
	@Query(nativeQuery = true,
			value = "select * from public.vegetation_job where status=3 and processed <= :processed")
	List<VegetationJob> findOnErrorAndProcessed(@Param("processed") Date processed);

	/**
	 * Compte les jobs de végétation dans un statut donné.
	 * @param status statut recherché
	 * @return nombre de jobs
	 */
	Long countByStatus(ComputeJobStatusEnum status);

	/**
	 * Dernier traitement connu pour un parc.
	 * @param typeObjet type d'objet
	 * @param parcEtJardinId identifiant du parc
	 * @return dernier job traité
	 */
	Optional<VegetationJob> findFirstByTypeObjetAndParcEtJardinIdAndProcessedIsNotNullOrderByProcessedDesc(
			VegetationResultObjectType typeObjet, Long parcEtJardinId);

	/**
	 * Statistiques d'avancement agrégées au niveau ville.
	 * @param idCommune filtre commune, facultatif
	 * @param idEpci filtre EPCI, facultatif
	 * @param idRegion filtre région, facultatif
	 * @param type filtre type (PARC, IRIS, CADASTRE), facultatif
	 * @return lignes brutes epciName, cityName, type, toProcess, inProcess, processed, inError
	 */
	@Query(nativeQuery = true,
			value = "SELECT epci.name AS epciName, c.name AS cityName,"
					+ " CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END AS objectType,"
					+ " COUNT(CASE WHEN j.status = 0 THEN 1 END) AS toProcess,"
					+ " COUNT(CASE WHEN j.status = 1 THEN 1 END) AS inProcess,"
					+ " COUNT(CASE WHEN j.status = 2 THEN 1 END) AS processed,"
					+ " COUNT(CASE WHEN j.status = 3 THEN 1 END) AS inError"
					+ " FROM public.vegetation_job j"
					+ " LEFT JOIN public.parc_jardin pj ON j.type_objet = 'PARC_ET_JARDIN'"
					+ "   AND pj.identifiant = j.parc_et_jardin_id"
					+ " LEFT JOIN public.iris_shape iris ON j.type_objet = 'IRIS' AND iris.fid = j.iris_fid"
					+ " LEFT JOIN public.cadastre ca ON j.type_objet = 'CADASTRE' AND ca.id_insee = j.cadastre_id"
					+ " LEFT JOIN public.city c ON c.id = pj.id_city"
					+ "   OR (j.type_objet = 'IRIS' AND c.insee_code = iris.code_insee)"
					+ "   OR (j.type_objet = 'CADASTRE' AND c.insee_code = ca.id_insee)"
					+ " LEFT JOIN public.adm_com2commune epci ON c.id_comm2co = epci.id"
					+ " WHERE (:idCommune IS NULL OR c.id = :idCommune)"
					+ "   AND (:idEpci IS NULL OR c.id_comm2co = :idEpci)"
					+ "   AND (:idRegion IS NULL OR epci.id_region = :idRegion)"
					+ "   AND (:type IS NULL OR CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END = :type)"
					+ " GROUP BY epci.name, c.name, CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END"
					+ " ORDER BY epci.name, c.name, CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END")
	List<Object[]> getProgressStatsCityLevel(@Param("idCommune") Long idCommune,
			@Param("idEpci") Long idEpci,
			@Param("idRegion") Long idRegion,
			@Param("type") String type);

	/**
	 * Statistiques d'avancement agrégées au niveau EPCI.
	 * @param idEpci filtre EPCI, facultatif
	 * @param idRegion filtre région, facultatif
	 * @param type filtre type (PARC, IRIS, CADASTRE), facultatif
	 * @return lignes brutes epciName, cityName null, type, toProcess, inProcess, processed, inError
	 */
	@Query(nativeQuery = true,
			value = "SELECT epci.name AS epciName, NULL AS cityName,"
					+ " CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END AS objectType,"
					+ " COUNT(CASE WHEN j.status = 0 THEN 1 END) AS toProcess,"
					+ " COUNT(CASE WHEN j.status = 1 THEN 1 END) AS inProcess,"
					+ " COUNT(CASE WHEN j.status = 2 THEN 1 END) AS processed,"
					+ " COUNT(CASE WHEN j.status = 3 THEN 1 END) AS inError"
					+ " FROM public.vegetation_job j"
					+ " LEFT JOIN public.parc_jardin pj ON j.type_objet = 'PARC_ET_JARDIN'"
					+ "   AND pj.identifiant = j.parc_et_jardin_id"
					+ " LEFT JOIN public.iris_shape iris ON j.type_objet = 'IRIS' AND iris.fid = j.iris_fid"
					+ " LEFT JOIN public.cadastre ca ON j.type_objet = 'CADASTRE' AND ca.id_insee = j.cadastre_id"
					+ " LEFT JOIN public.city c ON c.id = pj.id_city"
					+ "   OR (j.type_objet = 'IRIS' AND c.insee_code = iris.code_insee)"
					+ "   OR (j.type_objet = 'CADASTRE' AND c.insee_code = ca.id_insee)"
					+ " LEFT JOIN public.adm_com2commune epci ON c.id_comm2co = epci.id"
					+ " WHERE (:idEpci IS NULL OR epci.id = :idEpci)"
					+ "   AND (:idRegion IS NULL OR epci.id_region = :idRegion)"
					+ "   AND (:type IS NULL OR CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END = :type)"
					+ " GROUP BY epci.name, CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END"
					+ " ORDER BY epci.name, CASE j.type_objet WHEN 'PARC_ET_JARDIN' THEN 'PARC' ELSE j.type_objet END")
	List<Object[]> getProgressStatsEpciLevel(@Param("idEpci") Long idEpci,
			@Param("idRegion") Long idRegion,
			@Param("type") String type);
}
