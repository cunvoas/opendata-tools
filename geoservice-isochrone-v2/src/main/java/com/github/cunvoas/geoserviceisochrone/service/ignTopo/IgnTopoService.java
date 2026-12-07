package com.github.cunvoas.geoserviceisochrone.service.ignTopo;

import java.util.List;

import org.locationtech.jts.geom.Polygon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.model.ignTopo.IgnTopoVegetal;
import com.github.cunvoas.geoserviceisochrone.repo.GeometryQueryHelper;
import com.github.cunvoas.geoserviceisochrone.repo.ignTopo.IgnTopoVegetalRepository;

/**
 * Service d'accès à la végétation IGN Topo par commune et par zone.
 */
@Service
public class IgnTopoService {
	@Autowired
	private IgnTopoVegetalRepository ignTopoVegetalRepository;

    
	/**
	 * Végétation IGN Topo de la commune.
	 * @param inseeCode code INSEE de la commune
	 * @return végétation de la commune
	 */
	public List<IgnTopoVegetal> getVegetal(String inseeCode) {
		return ignTopoVegetalRepository.findByInseeId(inseeCode);
	}	
	

    /**
     * Végétation IGN Topo intersectant une zone.
     * @param polygon zone de recherche
     * @return végétation dans la zone
     */
    public List<IgnTopoVegetal> findAllCarreByArea(Polygon polygon) {
    	return ignTopoVegetalRepository.findTopoVegetalByMapArea(GeometryQueryHelper.toText(polygon));
    }
    
    /**
     * Végétation IGN Topo d'une commune proche d'une zone.
     * @param insee code INSEE de la commune
     * @param polygon zone de recherche
     * @return végétation dans la zone
     */
    public List<IgnTopoVegetal> findAllCarreByInseeAndArea(String insee, Polygon polygon) {
    	return ignTopoVegetalRepository.findTopoVegetalByVilleProcheMapArea(insee, GeometryQueryHelper.toText(polygon));
    }

    /**
     * Végétation IGN Topo d'une communauté de communes intersectant une zone.
     * @param com2coId identifiant de la communauté de communes
     * @param polygon zone de recherche
     * @return végétation dans la zone
     */
    public List<IgnTopoVegetal> findAllCarreByCom2coIdAndArea(Long com2coId, Polygon polygon) {
    	return ignTopoVegetalRepository.findTopoVegetalByCom2CoAndMapArea(com2coId, GeometryQueryHelper.toText(polygon));
    }
}	
