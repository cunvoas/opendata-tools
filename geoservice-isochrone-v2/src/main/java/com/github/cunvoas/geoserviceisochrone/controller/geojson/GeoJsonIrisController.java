package com.github.cunvoas.geoserviceisochrone.controller.geojson;

import org.locationtech.jts.geom.Polygon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoserviceisochrone.model.geojson.GeoJsonRoot;
import com.github.cunvoas.geoserviceisochrone.service.map.GeoMapServiceV2;

/**
 * REsT Controler for Insee.
 */
@RestController
@RequestMapping("/map/insee/iris")
public class GeoJsonIrisController {

    private final GeoMapServiceV2 geomapService;

    /**
     * Constructeur d'injection du contrôleur des IRIS.
     * @param geomapService service de cartographie
     */
    @Autowired
    public GeoJsonIrisController(GeoMapServiceV2 geomapService) {
        this.geomapService = geomapService;
    }


    /**
     * get insee by area.
     * @param swLat south-west latitude
     * @param swLng south-west longitude
     * @param neLat north-est latitude
     * @param neLng north-est longitude
     * @param annee year of data
     * @return list of carre insee
     */
    @CrossOrigin(origins = "${web.cors.allowed-origins}")
    @GetMapping("/area")
    public GeoJsonRoot getCarreByArea(
			@RequestParam("swLat") Double swLat,
			@RequestParam("swLng") Double swLng,
			@RequestParam("neLat") Double neLat,
			@RequestParam("neLng") Double neLng,
			@RequestParam("annee") Integer annee
		) {
    	if (annee==null) {
    		return new GeoJsonRoot();
    	} else {
    		return geomapService.findAllIrisByArea(annee, swLat, swLng, neLat, neLng);
    	}
    }


    /**
     * get insee by polygon.
     * @param polygon seach polygon
     * @param annee year
     * @return  list of carre insee
     */
    @CrossOrigin(origins = "${web.cors.allowed-origins}")
    @GetMapping("/polygon")
    public GeoJsonRoot getCarreByArea(@RequestParam("polygon") Polygon polygon, @RequestParam("annee") Integer annee) {
        if (annee==null) {
        	return new GeoJsonRoot();
        } else {
        	return geomapService.findAllIrisByArea(polygon, annee);	
        }
    	
    }

}
