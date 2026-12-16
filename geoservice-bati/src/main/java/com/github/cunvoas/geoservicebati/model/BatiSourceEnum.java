package com.github.cunvoas.geoservicebati.model;

/**
 * Sources de hauteur gérées par le batch bâti.
 */
public enum BatiSourceEnum {
    /** Base de Données Nationale des Bâtiments (fichiers GeoJSON chargés par COPY). */
    BDNB,
    /** OpenStreetMap via l'API Overpass par zones bornées. */
    OSM
}
