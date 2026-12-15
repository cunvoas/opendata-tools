package com.github.cunvoas.geoservicelidar.model;

/**
 * Statuts de la file {@code lidar.lidar_job}.
 * {@link #NOT_COVERED} (territoire sans dalle IGN publiée) n'est jamais rejoué automatiquement.
 */
public enum LidarJobStatusEnum {
    TO_PROCESS,
    IN_PROCESS,
    PROCESSED,
    IN_ERROR,
    NOT_COVERED;

    /** Statut persisté en base (lisible par SQL, sans dépendre de l'ordinal). */
    public String dbValue() {
        return name();
    }
}
