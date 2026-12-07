package com.github.cunvoas.geoserviceisochrone.repo.ignTopo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoserviceisochrone.model.ignTopo.IgnTopoVegetal;

/**
 * Accès aux données de végétation IGN Topo.
 */
@Repository
public interface IgnTopoVegetalRepository  extends JpaRepository<IgnTopoVegetal, Long>{

	/**
	 * Retourne la végétation d'une commune.
	 *
	 * @param inseeId code INSEE de la commune
	 * @return liste des végétations de la commune
	 */
	List<IgnTopoVegetal> findByInseeId(String inseeId);

	/**
	 * Retourne la végétation intersectant une zone de carte.
	 *
	 * @param mapArea géométrie de la zone de carte
	 * @return liste des végétations intersectant la zone
	 */
	@Query(nativeQuery = true, 
		value="SELECT itv.* FROM public.ign_topo_vegetal itv "
				+ " WHERE ST_Intersects(itv.shape, :mapArea)" 
		)
	public List<IgnTopoVegetal> findTopoVegetalByMapArea(@Param("mapArea") String mapArea);

	
	/**
	 * Retourne la végétation des communes d'une communauté de communes intersectant une zone de carte.
	 *
	 * @param com2coId identifiant de la communauté de communes
	 * @param mapArea géométrie de la zone de carte
	 * @return liste des végétations trouvées
	 */
	@Query(nativeQuery = true, 
		value="SELECT itv.* FROM public.ign_topo_vegetal itv "
				+ " WHERE itv.insee_id in (SELECT insee_code FROM public.city where id_comm2co=:com2coId)"
				+ "   and ST_Intersects(itv.shape, :mapArea)" 
		)
	public List<IgnTopoVegetal> findTopoVegetalByCom2CoAndMapArea(@Param("com2coId") Long com2coId, @Param("mapArea") String mapArea);

	/**
	 * Retourne la végétation des communes voisines d'une commune intersectant une zone de carte.
	 *
	 * @param insee code INSEE de la commune de référence
	 * @param mapArea géométrie de la zone de carte
	 * @return liste des végétations trouvées
	 */
	@Query(nativeQuery = true, 
			value="SELECT itv.* FROM public.ign_topo_vegetal itv "
					+ " WHERE itv.insee_id in (SELECT insee_proche FROM public.cadastre_proche WHERE id_insee=:insee)"
					+ "   and ST_Intersects(itv.shape, :mapArea)" 
			)
	public List<IgnTopoVegetal> findTopoVegetalByVilleProcheMapArea(@Param("insee") String insee, @Param("mapArea") String mapArea);

	
}
