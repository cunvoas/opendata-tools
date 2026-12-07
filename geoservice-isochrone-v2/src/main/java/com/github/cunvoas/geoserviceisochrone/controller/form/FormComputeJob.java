package com.github.cunvoas.geoserviceisochrone.controller.form;

import java.util.List;

import com.github.cunvoas.geoserviceisochrone.model.admin.ComputeJobStat;

import lombok.Data;

/**
 * Form for ComputeJob page.
 */
@Data
public class FormComputeJob {
	
	private List<ComputeJobStat> stats;
	
	/**
	 * Indique si des statistiques de calcul sont disponibles.
	 * @return vrai si la liste de statistiques est non vide
	 */
	/**
	 * Indique si des statistiques de calcul sont disponibles.
	 * @return true si la liste n'est pas vide
	 */
	public boolean hasStats(){
		return stats!=null && !stats.isEmpty();
	}
	
	private String requestCity; // insee code
	
	private Integer requestPark; // parkId
	
	
}
