-- Schéma applicatif dédié sur la base PostgreSQL partagée.
-- Aucune écriture hors schéma bati, aucune clé étrangère vers le schéma isochrone.

CREATE SCHEMA IF NOT EXISTS bati;

-- File de batch par lot (patron ndvi_job / carre) : idempotente sur (lot, source).
CREATE TABLE IF NOT EXISTS bati.bati_job (
    job_id BIGSERIAL PRIMARY KEY,
    lot VARCHAR(8) NOT NULL,
    source VARCHAR(16) NOT NULL,
    millesime VARCHAR(16),
    demand TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed TIMESTAMP,
    status INTEGER NOT NULL DEFAULT 0,
    force BOOLEAN NOT NULL DEFAULT FALSE,
    last_error VARCHAR(500)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_bati_job_lot_source
ON bati.bati_job (lot, source);

CREATE INDEX IF NOT EXISTS idx_bati_job_status_demand
ON bati.bati_job (status, demand);

-- Table staging BDNB alimentée par psql COPY (script sql/massImportBdnb.sql).
CREATE TABLE IF NOT EXISTS bati.bati_staging_bdnb (
    data TEXT
);

-- Bâti normalisé avec provenance et valeurs brutes par source.
CREATE TABLE IF NOT EXISTS bati.bati_building (
    id BIGSERIAL PRIMARY KEY,
    source VARCHAR(16) NOT NULL,
    id_source VARCHAR(128) NOT NULL,
    lot VARCHAR(8) NOT NULL,
    millesime VARCHAR(16) NOT NULL,
    geom geometry(Geometry, 4326),
    height_m NUMERIC(8, 2),
    levels INTEGER,
    height_source VARCHAR(16) NOT NULL,
    raw_height_bdnb NUMERIC(8, 2),
    raw_levels_bdnb INTEGER,
    raw_height_osm NUMERIC(8, 2),
    raw_levels_osm INTEGER,
    imported_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_bati_building_source_id
ON bati.bati_building (source, id_source);

CREATE INDEX IF NOT EXISTS idx_bati_building_lot
ON bati.bati_building (lot);

CREATE INDEX IF NOT EXISTS idx_bati_building_geom
ON bati.bati_building USING GIST (geom);

-- Suivi des zones OSM acquises (couverture inégale vs erreur technique).
CREATE TABLE IF NOT EXISTS bati.bati_osm_zone (
    job_id BIGINT NOT NULL REFERENCES bati.bati_job (job_id) ON DELETE CASCADE,
    zone_code VARCHAR(64) NOT NULL,
    state VARCHAR(16) NOT NULL,
    detail VARCHAR(500),
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (job_id, zone_code)
);
