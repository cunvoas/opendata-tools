package com.github.cunvoas.geoserviceisochrone.repo.vegetation;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResult;
import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;

/**
 * Mesures de végétation Copernicus.
 */
@Repository
public interface NdviResultRepository extends JpaRepository<VegetationResult, Long> {

	/**
	 * Projection des mesures NDVI d'un parc pour une année de calcul.
	 */
	interface NdviSummaryProjection {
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
		/** @return nombre de pixels échantillonnés */
		Integer getSampleCount();
		/** @return date d'acquisition de la mesure */
		Date getAcquisitionDate();
		/** @return année de calcul */
		Integer getAnnee();
	}

	/**
	 * Indique si une mesure existe déjà pour une zone de parc.
	 * @param objectType type d'objet
	 * @param parkAreaComputedId identifiant de la zone
	 * @return vrai si au moins une mesure est présente
	 */
	boolean existsByObjectTypeAndParkAreaComputedId(VegetationResultObjectType objectType,
			Long parkAreaComputedId);

	/**
	 * Indique si une mesure existe déjà pour un IRIS.
	 * @param objectType type d'objet
	 * @param irisId code IRIS
	 * @return vrai si au moins une mesure est présente
	 */
	boolean existsByObjectTypeAndIrisId(VegetationResultObjectType objectType, String irisId);

	/**
	 * Dernière mesure d'un parc, pour l'historique ou les contrôles.
	 * @param objectType type d'objet
	 * @param parkAreaComputedId identifiant de la zone
	 * @return mesures triées de la plus ancienne à la plus récente
	 */
	List<VegetationResult> findByObjectTypeAndParkAreaComputedIdOrderByPeriodEndAsc(
			VegetationResultObjectType objectType, Long parkAreaComputedId);

	/**
	 * Mesures NDVI des parcs d'une année, dernière période connue par parc.
	 * @param annee année de référence
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT * FROM ("
					+ " SELECT DISTINCT ON (pac.id) pac.id AS \"parkId\", pa.name AS \"name\","
					+ " pac.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.sample_count AS \"sampleCount\","
					+ " m.period_end AS \"acquisitionDate\", pac.annee AS \"annee\""
					+ " FROM ndvi_result m"
					+ " JOIN park_area_computed pac ON pac.id = m.park_area_computed_id"
					+ " JOIN park_area pa ON pa.id = pac.id"
					+ " WHERE m.object_type = 'PARK_AREA_COMPUTED'"
					+ "   AND pac.annee = :annee AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY pac.id, m.period_end DESC NULLS LAST, m.id DESC"
					+ ") latest ORDER BY \"ndviMean\" DESC")
	List<NdviSummaryProjection> findNdviSummariesByAnnee(@Param("annee") Integer annee);

	/**
	 * Mesures NDVI des parcs d'une année pour un EPCI, dernière période connue par parc.
	 * @param annee année de référence
	 * @param com2coId identifiant de la communauté de communes
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT * FROM ("
					+ " SELECT DISTINCT ON (pac.id) pac.id AS \"parkId\", pa.name AS \"name\","
					+ " pac.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.sample_count AS \"sampleCount\","
					+ " m.period_end AS \"acquisitionDate\", pac.annee AS \"annee\""
					+ " FROM ndvi_result m"
					+ " JOIN park_area_computed pac ON pac.id = m.park_area_computed_id"
					+ " JOIN park_area pa ON pa.id = pac.id"
					+ " JOIN parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.object_type = 'PARK_AREA_COMPUTED'"
					+ "   AND pac.annee = :annee AND ci.id_comm2co = :com2coId"
					+ "   AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY pac.id, m.period_end DESC NULLS LAST, m.id DESC"
					+ ") latest ORDER BY \"ndviMean\" DESC")
	List<NdviSummaryProjection> findNdviSummariesByAnneeAndCom2co(@Param("annee") Integer annee,
			@Param("com2coId") Long com2coId);

	/**
	 * Mesures NDVI des parcs d'une année pour une commune, dernière période connue par parc.
	 * @param annee année de référence
	 * @param inseeCode code INSEE de la commune
	 * @return summaries
	 */
	@Query(nativeQuery = true,
			value = "SELECT * FROM ("
					+ " SELECT DISTINCT ON (pac.id) pac.id AS \"parkId\", pa.name AS \"name\","
					+ " pac.surface AS \"surface\","
					+ " m.ndvi_mean AS \"ndviMean\", m.ndvi_min AS \"ndviMin\","
					+ " m.ndvi_max AS \"ndviMax\", m.ndvi_stddev AS \"ndviStddev\","
					+ " m.ndre_mean AS \"ndreMean\", m.ndre_min AS \"ndreMin\","
					+ " m.ndre_max AS \"ndreMax\", m.ndre_stddev AS \"ndreStddev\","
					+ " m.gndvi_mean AS \"gndviMean\", m.gndvi_min AS \"gndviMin\","
					+ " m.gndvi_max AS \"gndviMax\", m.gndvi_stddev AS \"gndviStddev\","
					+ " m.savi_mean AS \"saviMean\", m.savi_min AS \"saviMin\","
					+ " m.savi_max AS \"saviMax\", m.savi_stddev AS \"saviStddev\","
					+ " m.sample_count AS \"sampleCount\","
					+ " m.period_end AS \"acquisitionDate\", pac.annee AS \"annee\""
					+ " FROM ndvi_result m"
					+ " JOIN park_area_computed pac ON pac.id = m.park_area_computed_id"
					+ " JOIN park_area pa ON pa.id = pac.id"
					+ " JOIN parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
					+ " JOIN city ci ON ci.id = pj.id_city"
					+ " WHERE m.object_type = 'PARK_AREA_COMPUTED'"
					+ "   AND pac.annee = :annee AND ci.insee_code = :inseeCode"
					+ "   AND m.ndvi_mean IS NOT NULL"
					+ " ORDER BY pac.id, m.period_end DESC NULLS LAST, m.id DESC"
					+ ") latest ORDER BY \"ndviMean\" DESC")
	List<NdviSummaryProjection> findNdviSummariesByAnneeAndCity(@Param("annee") Integer annee,
			@Param("inseeCode") String inseeCode);
}
