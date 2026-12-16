package com.github.cunvoas.geoservicelidar.model;

/**
 * Statuts de la file {@code lidar.lidar_job}.
 * {@link #NOT_COVERED} (territoire sans dalle IGN publiée) n'est jamais rejoué automatiquement.
 */
public enum LidarJobStatusEnum {
    /** En attente de traitement par le batch. */
    TO_PROCESS,
    /** En cours de traitement. */
    IN_PROCESS,
    /** Mesure MNH extraite et persistée avec succès. */
    PROCESSED,
    /** Erreur technique temporaire (réseau, HTTP, timeout, parsing), reprise quotidienne. */
    IN_ERROR,
    /** Territoire non couvert par les dalles IGN ou parc sans contour polygonal, jamais rejoué automatiquement. */
    NOT_COVERED;

    /**
     * Statut persisté en base (lisible par SQL, sans dépendre de l'ordinal).
     *
     * @return nom du statut
     */
    public String dbValue() {
        return name();
    }
}
