package com.github.cunvoas.geoserviceisochrone.controller.form;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Form simple pour la page de consultation cartographique (lecture seule).
 * Reprend uniquement les sélections territoriales et la localisation carte.
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class FormConsultMap extends AbstractFormLocate {

    @Override
    protected boolean canEqual(final Object other) {
        return other instanceof FormConsultMap;
    }
    /** Nom logique du formulaire (utilisé dans le modèle Thymeleaf). */
    private String formName = "territoire";

    // Ajout des propriétés lat/lon pour Thymeleaf
    /**
     * Latitude de la carte, convertie en nombre.
     * @return latitude, ou null si absente ou invalide
     */
    public Double getLat() {
        try {
            return mapLat != null ? Double.valueOf(mapLat) : null;
        } catch (Exception e) {
            return null;
        }
    }
    /**
     * Longitude de la carte, convertie en nombre.
     * @return longitude, ou null si absente ou invalide
     */
    /**
     * Longitude de la carte.
     * @return longitude, null si absente ou invalide
     */
    public Double getLon() {
        try {
            return mapLng != null ? Double.valueOf(mapLng) : null;
        } catch (Exception e) {
            return null;
        }
    }
}
