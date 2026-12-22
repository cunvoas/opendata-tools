package com.github.cunvoas.geoserviceisochrone.controller.rest.bo;

import com.github.cunvoas.geoserviceisochrone.service.export.PublicationStatus;

import lombok.Data;

/**
 * Réponse d'un calcul : la requête enrichie du nombre de carrés, de l'état de publication et d'un message.
 */
@Data
public class ComputeJobResponse extends ComputeJobRequest {

	@Override
	protected boolean canEqual(final Object other) {
		return other instanceof ComputeJobResponse;
	}
	private Integer nbCarre;
	private Integer nbIris;
	private Integer nbCadastre;
	private boolean canPublish;
	private String message;
	private PublicationStatus publication;
	
	/**
	 * Recopie les identifiants de périmètre de la requête.
	 * @param reg requête d'origine
	 */
	public ComputeJobResponse(ComputeJobRequest reg) {
		this.setCom2coId(reg.getCom2coId());
		this.setCityId(reg.getCityId());
		this.setParkId(reg.getParkId());
	}
}