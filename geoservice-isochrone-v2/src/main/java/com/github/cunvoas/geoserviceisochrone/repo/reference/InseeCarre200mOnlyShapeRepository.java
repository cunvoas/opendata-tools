package com.github.cunvoas.geoserviceisochrone.repo.reference;

import java.util.List;

import org.locationtech.jts.geom.Geometry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.opendata.InseeCarre200mOnlyShape;

/**
 * Repository Spring Data JPA pour l'accès aux entités de carrés géographiques INSEE (200m).
 * Permet de rechercher par zone géographique.
 */
@Repository
public interface InseeCarre200mOnlyShapeRepository extends JpaRepository<InseeCarre200mOnlyShape, String>{
	
	
	/**
	 * findCarreInMapArea.
	 * @param geometry shape
	 * @return list InseeCarre200mOnlyShape
	 */
	@Query(nativeQuery = true, value =  "SELECT * FROM carre200onlyshape WHERE ST_Intersects(geo_shape, ?1)")
	List<InseeCarre200mOnlyShape> findCarreInMapArea(String geometry);
	
	/**
	 * findCarreInMapArea.
	 * @param codeInsee code INSEE de la commune
	 * @return list InseeCarre200mOnlyShape
	 */
	List<InseeCarre200mOnlyShape> findByCodeInsee(String codeInsee);

	/**
	 * findCarreInMapArea.
	 * @param geometry shape
	 * @return list InseeCarre200mOnlyShape
	 */
	@Query(nativeQuery = true, value =  "SELECT * FROM carre200onlyshape WHERE ST_Intersects(geo_shape, ?1)")
	List<InseeCarre200mOnlyShape> findCarreInMapArea(Geometry geometry);
	
	/**
	 * findCarreInMapArea.
	 * @param geometry shape
	 * @param withPop bool
	 * @return list InseeCarre200mOnlyShape
	 */
	@Query(nativeQuery = true, value =  "SELECT * FROM carre200onlyshape WHERE ST_Intersects(geo_shape, ?1) and avec_pop=?2")
	List<InseeCarre200mOnlyShape> findCarreInMapArea(String geometry, Boolean withPop);

	/**
	 * findCarreByInseeCode.
	 * @param codeInsee code
	 * @param withPop bool
	 * @return list InseeCarre200mOnlyShape
	 */
	@Query(nativeQuery = true, value =  "SELECT * FROM carre200onlyshape WHERE code_insee=?1 and avec_pop=?2")
	List<InseeCarre200mOnlyShape> findCarreByInseeCode(String codeInsee, Boolean withPop);
	
	/**
	 * findCarreInMapArea.
	 * @param geometry shape
	 * @param withPop bool
	 * @return list InseeCarre200mOnlyShape
	 */
	@Query(nativeQuery = true, value =  "SELECT * FROM carre200onlyshape WHERE ST_Intersects(geo_shape, ?1) and avec_pop=?2")
	List<InseeCarre200mOnlyShape> findCarreInMapArea(Geometry geometry, Boolean withPop);

	/**
	 * Compte le nombre de carré d'une commune.
	 * @param codeInsee code INSEE de la commune
	 * @return nombre de carreaux de la commune
	 */
	@Query(nativeQuery = true, value =  "SELECT count(*) FROM carre200onlyshape WHERE code_insee like ?1")
	Integer count(String codeInsee);
	
	/**
	 * getSurface.
	 * @param polygon shape
	 * @return surface of shape
	 */
	@Query(nativeQuery = true,  value = "SELECT ST_Area(?1, true)")
	Long getSurface(Geometry polygon);

	/**
	 * Carreau 200m couvrant le mieux une géométrie.
	 * @param geometry géométrie du parc
	 * @return identifiant Inspire, ou null
	 */
	@Query(nativeQuery = true,
			value = "SELECT id_inspire FROM carre200onlyshape WHERE ST_Intersects(geo_shape, ?1)"
					+ " ORDER BY ST_Area(ST_Intersection(geo_shape, ?1)) DESC LIMIT 1")
	String findBestIdInspire(String geometry);
	
}