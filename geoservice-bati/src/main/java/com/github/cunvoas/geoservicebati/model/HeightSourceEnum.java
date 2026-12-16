package com.github.cunvoas.geoservicebati.model;

/**
 * Provenance de la hauteur restituée.
 */
public enum HeightSourceEnum {
    /** Hauteur issue directement de BDNB (champ h_max). */
    BDNB,
    /** Hauteur issue directement d'OSM (tag building:height). */
    OSM,
    /** Hauteur dérivée du nombre de niveaux (niveaux × ~3 m). */
    HEURISTIQUE,
    /** Aucune donnée de hauteur ni de niveaux : valeur null, jamais 0 m. */
    ABSENT
}
