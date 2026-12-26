package com.github.cunvoas.geoserviceisochrone.controller.geojson.view;

import java.util.Date;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * DTO for geojson Garden.
 */
@Data
@EqualsAndHashCode(callSuper=false, onlyExplicitlyIncluded = true)
public class ParkGardenView extends VegetationView {
	
	@EqualsAndHashCode.Include
	private String id;
	private String name;
	private String city;
	private String source;
	private Double surface;
	private Boolean oms;
	private Boolean entry;
	private Boolean actif;
	private Date dateDebut;
	private Date dateFin;
	
}
