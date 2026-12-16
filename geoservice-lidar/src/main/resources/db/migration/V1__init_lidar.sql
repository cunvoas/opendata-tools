-- Schéma applicatif dédié sur la base PostgreSQL partagée.
-- Aucune écriture dans public (code LiDAR non commité d'isochrone laissé intact)
-- ni dans bati. Aucune clé étrangère vers les schémas voisins.

CREATE SCHEMA IF NOT EXISTS lidar;

-- File de batch par parc (patron carre / Copernicus étendu au statut NOT_COVERED).
CREATE TABLE IF NOT EXISTS lidar.lidar_job (
    job_id BIGSERIAL PRIMARY KEY,
    park_area_id BIGINT NOT NULL,
    demand TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed TIMESTAMP,
    status VARCHAR(16) NOT NULL DEFAULT 'TO_PROCESS',
    force BOOLEAN NOT NULL DEFAULT FALSE,
    last_error VARCHAR(500)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_lidar_job_park_area
ON lidar.lidar_job (park_area_id);

CREATE INDEX IF NOT EXISTS idx_lidar_job_status_demand
ON lidar.lidar_job (status, demand);

-- Mesures MNH agrégées par parc (équivalent isolé de public.lidar_result).
CREATE TABLE IF NOT EXISTS lidar.lidar_result (
    id BIGSERIAL PRIMARY KEY,
    park_area_id BIGINT NOT NULL,
    parc_et_jardin_id BIGINT,
    cadastre_id VARCHAR(5),
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mission_code VARCHAR(60),
    acquisition_start_date TIMESTAMP,
    acquisition_end_date TIMESTAMP,
    sensor VARCHAR(250),
    resolution_m NUMERIC(6, 2),
    sample_count INTEGER,
    mnh_mean NUMERIC(8, 2),
    mnh_min NUMERIC(8, 2),
    mnh_max NUMERIC(8, 2),
    mnh_stddev NUMERIC(8, 2),
    pct_under_0_5 NUMERIC(5, 2),
    pct_0_5_to_2 NUMERIC(5, 2),
    pct_2_to_5 NUMERIC(5, 2),
    pct_5_to_15 NUMERIC(5, 2),
    pct_above_15 NUMERIC(5, 2),
    building_masked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_lidar_result_park_area
ON lidar.lidar_result (park_area_id, requested_at DESC);

CREATE INDEX IF NOT EXISTS idx_lidar_result_parc
ON lidar.lidar_result (parc_et_jardin_id);
