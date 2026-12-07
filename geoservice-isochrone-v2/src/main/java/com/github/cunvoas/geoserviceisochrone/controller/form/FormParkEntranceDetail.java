package com.github.cunvoas.geoserviceisochrone.controller.form;

import java.util.Date;

import org.springframework.format.annotation.DateTimeFormat;

import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntrance;
import com.github.cunvoas.geoserviceisochrone.util.NumberHelper;

import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Form for Entance page.
 */
@Data
@EqualsAndHashCode(callSuper=false)
public class FormParkEntranceDetail {
	
	/**
	 * Constructeur vide, utilisé pour le binding du formulaire.
	 */
	/**
	 * Constructeur vide, requis pour la liaison des données du formulaire.
	 */
	public FormParkEntranceDetail() {
		super();
	}
	
	/**
	 * constructor.
	 * @param form from form
	 */
	public FormParkEntranceDetail(FormParkEntrance form) {
		idRegion = form.getIdRegion();
		idCommunauteDeCommunes = form.getIdCommunauteDeCommunes();
		idCommune = form.getIdCommune();
		idPark = form.getIdPark();
	}
	
	/**
	 * constructor.
	 * @param bo from BO 
	 * @param form and form
	 */
	public FormParkEntranceDetail(ParkEntrance bo, FormParkEntrance form) {
		super();
		idRegion = form.getIdRegion();
		idCommunauteDeCommunes = form.getIdCommunauteDeCommunes();
		idCommune = form.getIdCommune();
		idPark = form.getIdPark();
		areaId= form.getAreaId();
		idEntrance = form.getIdEntrance();
		
		if (bo!=null) {
			entranceId = bo.getId();
			if (bo.getParkArea()!=null) {
				areaId= bo.getParkArea().getId();
			}
			description = bo.getDescription();
			ignDate = bo.getIgnDate();
			updateDate  = bo.getUpdateDate();
			entranceLink = bo.getEntranceLink();
			entranceLat = NumberHelper.toDouble(bo.getEntryLat());
			entranceLng = NumberHelper.toDouble(bo.getEntryLng());
			entrancePolygon = String.valueOf(bo.getPolygon());
		}
	}
	
	private String mode = "upd";
	
	// parent form ids
	private Long idRegion;
	private Long idCommunauteDeCommunes;
	private Long idCommune;
	private Long idPark;
	private Long idEntrance;
	
	private Long entranceId;
	private Long areaId;
	private String description;
	private Date ignDate;
	@Temporal(TemporalType.DATE)
	@DateTimeFormat (pattern="dd-MM-YYYY HH:mm:ss")
	private Date updateDate;
	private String entranceLink;
	private Double entranceLat;
	private Double entranceLng;
	private String entrancePolygon;
	
	

}
