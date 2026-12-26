package com.github.cunvoas.geoserviceisochrone.repo.vegetation;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResults;

/**
 * Mesures de végétation Copernicus.
 */
@Repository
public interface VegetationResultsRepository extends JpaRepository<VegetationResults, Long> {

	/**
	 * Projection des mesures d'un parc.
	 */
	interface VegetationSummaryProjection {
		/** @return identifiant du parc */
		Long getParkId();
		/** @return nom du parc */
		String getName();
		/** @return surface du parc */
		BigDecimal getSurface();
		/** @return moyenne du NDVI */
		BigDecimal getNdviMean();
		/** @return minimum du NDVI */
		BigDecimal getNdviMin();
		/** @return maximum du NDVI */
		BigDecimal getNdviMax();
		/** @return écart-type du NDVI */
		BigDecimal getNdviStddev();
		/** @return moyenne du NDRE */
		BigDecimal getNdreMean();
		/** @return minimum du NDRE */
		BigDecimal getNdreMin();
		/** @return maximum du NDRE */
		BigDecimal getNdreMax();
		/** @return écart-type du NDRE */
		BigDecimal getNdreStddev();
		/** @return moyenne du GNDVI */
		BigDecimal getGndviMean();
		/** @return minimum du GNDVI */
		BigDecimal getGndviMin();
		/** @return maximum du GNDVI */
		BigDecimal getGndviMax();
		/** @return écart-type du GNDVI */
		BigDecimal getGndviStddev();
		/** @return moyenne du SAVI */
		BigDecimal getSaviMean();
		/** @return minimum du SAVI */
		BigDecimal getSaviMin();
		/** @return maximum du SAVI */
		BigDecimal getSaviMax();
		/** @return écart-type du SAVI */
		BigDecimal getSaviStddev();
		/** @return date d'acquisition de la mesure */
		Date getAcquisitionDate();
	}

	/**
	 * Mesure d'un parc.
	 * @param typeObjet type d'objet
	 * @param parcEtJardinId identifiant du parc
	 * @return mesure existante
	 */
	Optional<VegetationResults> findByTypeObjetAndParcEtJardinId(VegetationResultObjectType typeObjet,
			Long parcEtJardinId);

	/**
	 * Mesure d'un IRIS.
	 * @param typeObjet type d'objet
	 * @param irisFid identifiant IRIS
	 * @return mesure existante
	 */
	Optional<VegetationResults> findByTypeObjetAndIrisFid(VegetationResultObjectType typeObjet, Integer irisFid);

	/**
	 * Mesure d'un cadastre.
	 * @param typeObjet type d'objet
	 * @param cadastreId code INSEE du cadastre
	 * @return mesure existante
	 */
	Optional<VegetationResults> findByTypeObjetAndCadastreId(VegetationResultObjectType typeObjet, String cadastreId);

	/**
	 * Indique si une mesure existe déjà pour un parc.
	 * @param typeObjet type d'objet
	 * @param parcEtJardinId identifiant du parc
	 * @return vrai si une mesure est présente
	 */
	boolean existsByTypeObjetAndParcEtJardinId(VegetationResultObjectType typeObjet, Long parcEtJardinId);

	/**
	 * Indique si une mesure existe déjà pour un IRIS.
	 * @param typeObjet type d'objet
	 * @param irisFid identifiant IRIS
	 * @return vrai si une mesure est présente
	 */
	boolean existsByTypeObjetAndIrisFid(VegetationResultObjectType typeObjet, Integer irisFid);

	/**
	 * Indique si une mesure existe déjà pour un cadastre.
	 * @param typeObjet type d'objet
	 * @param cadastreId code INSEE
	 * @return vrai si une mesure est présente
	 */
	boolean existsByTypeObjetAndCadastreId(VegetationResultObjectType typeObjet, String cadastreId);

	/**
	 * Enregistre une mesure : mise à jour de la ligne existante ou insertion.
	 * @param result mesure à enregistrer
	 */
	@Transactional
	default void saveMeasurement(VegetationResults result) {
		Optional<VegetationResults> existing = switch (result.getTypeObjet()) {
			case PARC_ET_JARDIN -> findByTypeObjetAndParcEtJardinId(result.getTypeObjet(), result.getParcEtJardinId());
			case IRIS -> findByTypeObjetAndIrisFid(result.getTypeObjet(), result.getIrisFid());
			case CADASTRE -> findByTypeObjetAndCadastreId(result.getTypeObjet(), result.getCadastreId());
		};
		if (existing.isPresent()) {
			VegetationResults target = existing.get();
			target.copyMeasurementFrom(result);
			save(target);
		} else {
			save(result);
		}
	}

	/**
	 * Nombre de parcs ayant une mesure de végétation pour un EPCI.
	 * @param com2coId identifiant de la communauté de communes
	 * @return nombre de parcs
	 */
	@Query(nativeQuery = true,
			value = "SELECT count(1) FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND ci.id_comm2co = :com2coId")
	long countParksByCom2co(@Param("com2coId") Long com2coId);

	/**
	 * Nombre de parcs ayant une mesure de végétation pour une commune.
	 * @param inseeCode code INSEE de la commune
	 * @return nombre de parcs
	 */
	@Query(nativeQuery = true,
			value = "SELECT count(1) FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND ci.insee_code = :inseeCode")
	long countParksByCity(@Param("inseeCode") String inseeCode);

	/**
	 * Nombre total de parcs ayant une mesure de végétation.
	 * @return nombre de parcs
	 */
	@Query(nativeQuery = true,
			value = "SELECT count(1) FROM vegetation_results m WHERE m.type_objet = 'PARC_ET_JARDIN'")
	long countParks();

	/**
	 * Identifiants des EPCI disposant de mesures de végétation par parc.
	 * @return identifiants des communautés de communes
	 */
	@Query(nativeQuery = true,
			value = "SELECT DISTINCT ci.id_comm2co FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND ci.id_comm2co IS NOT NULL")
	List<Long> findCom2coIdsWithParks();

	/**
	 * Mesures de végétation des parcs, dernière mesure par parc.
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT pj.identifiant AS \"parkId\", pj.nom_parc AS \"name\","
					+ " pj.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.ndvi_acquisition_date AS \"acquisitionDate\""
					+ " FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY m.ndvi_mean DESC")
	List<VegetationSummaryProjection> findSummaries();

	/**
	 * Mesures de végétation des parcs d'un EPCI, dernière mesure par parc.
	 * @param com2coId identifiant de la communauté de communes
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT pj.identifiant AS \"parkId\", pj.nom_parc AS \"name\","
					+ " pj.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.ndvi_acquisition_date AS \"acquisitionDate\""
					+ " FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND ci.id_comm2co = :com2coId"
					+ "   AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY m.ndvi_mean DESC")
	List<VegetationSummaryProjection> findSummariesByCom2co(@Param("com2coId") Long com2coId);

	/**
	 * Mesures de végétation des parcs d'une commune, dernière mesure par parc.
	 * @param inseeCode code INSEE de la commune
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT pj.identifiant AS \"parkId\", pj.nom_parc AS \"name\","
					+ " pj.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.ndvi_acquisition_date AS \"acquisitionDate\""
					+ " FROM vegetation_results m"
					+ " JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.type_objet = 'PARC_ET_JARDIN' AND ci.insee_code = :inseeCode"
					+ "   AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY m.ndvi_mean DESC")
	List<VegetationSummaryProjection> findSummariesByCity(@Param("inseeCode") String inseeCode);
}
