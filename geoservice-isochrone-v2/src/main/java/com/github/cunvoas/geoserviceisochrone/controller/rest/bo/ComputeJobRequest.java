package com.github.cunvoas.geoserviceisochrone.controller.rest.bo;

import lombok.Data;

/**
 * Demande de calcul : jeton et identifiant du périmètre (parc, ville, EPCI).
 */
@Data
public class ComputeJobRequest {
	
	private String token;
	private String com2coId;
	private String cityId;
	private String parkId;
	private String parkOverpass;
	/** Lancement Copernicus sur les IRIS (EPCI ou ville) au lieu des parcs. */
	private boolean iris;
	/** Lancement Copernicus sur le cadastre (EPCI ou ville). */
	private boolean cadastre;
	private Integer requestedYear;

}
