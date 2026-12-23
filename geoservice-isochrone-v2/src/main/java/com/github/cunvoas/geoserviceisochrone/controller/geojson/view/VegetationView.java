package com.github.cunvoas.geoserviceisochrone.controller.geojson.view;

import java.math.BigDecimal;
import java.util.Date;

import com.github.cunvoas.geoserviceisochrone.model.geojson.GeoJsonProperty;

import lombok.Getter;
import lombok.Setter;

/**
 * Propriétés GeoJSON communes aux objets portant une mesure de végétation
 * (parc, IRIS ou cadastre).
 */
@Getter
@Setter
public abstract class VegetationView extends GeoJsonProperty {

	private Boolean ndviEnabled;
	private BigDecimal ndviMean;
	private BigDecimal ndviMin;
	private BigDecimal ndviMax;
	private BigDecimal ndviStddev;
	private BigDecimal ndreMean;
	private BigDecimal ndreMin;
	private BigDecimal ndreMax;
	private BigDecimal ndreStddev;
	private BigDecimal gndviMean;
	private BigDecimal gndviMin;
	private BigDecimal gndviMax;
	private BigDecimal gndviStddev;
	private BigDecimal saviMean;
	private BigDecimal saviMin;
	private BigDecimal saviMax;
	private BigDecimal saviStddev;
	private Date ndviAcquisitionDate;
	/** Recouvrement évalué (minéral, clairsemé, dense). */
	private String vegetationRecouvrement;
	/** Score de santé de la végétation sur 100. */
	private Double vegetationScore;
	/** Confiance de l'évaluation (Élevée, Moyenne, Faible, Nulle). */
	private String vegetationConfiance;
	/** Diagnostic physiologique (stress, diagnostic limité). */
	private String vegetationDiagnostic;
	/** Hétérogénéité spatiale de la zone. */
	private String vegetationHomogeneite;
	/** Anomalie locale (amplitude NDVI), null si non calculable. */
	private Boolean vegetationAnomalie;
}
