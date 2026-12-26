package com.github.cunvoas.geoserviceisochrone.model.vegetation;

/**
 * Type d'objet portant une mesure de végétation.
 */
public enum VegetationResultObjectType {
	/** Parc ou jardin ({@code parc_jardin.identifiant}). */
	PARC_ET_JARDIN,
	/** Zone IRIS ({@code iris_shape.fid}). */
	IRIS,
	/** Emprise cadastrale ({@code cadastre.id_insee}). */
	CADASTRE
}
