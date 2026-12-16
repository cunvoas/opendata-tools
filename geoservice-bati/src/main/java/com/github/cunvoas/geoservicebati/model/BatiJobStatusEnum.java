package com.github.cunvoas.geoservicebati.model;

/**
 * Statuts de la file {@code bati.bati_job} (patron carre / Copernicus).
 */
public enum BatiJobStatusEnum {
    /** En attente de traitement par le batch. */
    TO_PROCESS,
    /** En cours de traitement. */
    IN_PROCESS,
    /** Traité avec succès. */
    PROCESSED,
    /** Échec technique, repris automatiquement après délai. */
    IN_ERROR
}
