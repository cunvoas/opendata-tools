--####################################################
-- Chargement massif BDNB par COPY (patron massImportCarreau200mSeuls.sql)
-- Usage :
--   psql "$DB_URL" -v file=/chemin/bdnb.geojson -v millesime=2026 -v lot=FR \
--        -f src/main/resources/sql/massImportBdnb.sql
-- lot = 'FR' (national) ou code département (2A, 2B, 75, ...)
--####################################################
\set ON_ERROR_STOP on

\if :{?file}
\else
  \echo 'paramètre psql manquant : file'
  \quit 3
\endif

\if :{?millesime}
\else
  \echo 'paramètre psql manquant : millesime (obligatoire, y compris en production)'
  \quit 3
\endif

\if :{?lot}
\else
  \echo 'paramètre psql manquant : lot (FR ou code département)'
  \quit 3
\endif

BEGIN;

TRUNCATE bati.bati_staging_bdnb;

-- IMPORT en masse : 1 ligne = 1 objet GeoJSON BDNB
COPY bati.bati_staging_bdnb (data) FROM :'file' ENCODING 'UTF8';

-- Conversion vers la table définitive (aucun insert ligne à ligne côté Java).
INSERT INTO bati.bati_building (
    source, id_source, lot, millesime, geom,
    height_m, levels, height_source, raw_height_bdnb, raw_levels_bdnb, imported_at
)
SELECT
    'BDNB' AS source,
    COALESCE(
        data::json -> 'properties' ->> 'batiment_groupe_id',
        data::json -> 'properties' ->> 'id'
    ) AS id_source,
    :'lot' AS lot,
    :'millesime' AS millesime,
    ST_SetSRID(ST_GeomFromGeoJSON(data::json -> 'geometry'), 4326) AS geom,
    COALESCE(
        NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0),
        CASE
            WHEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) IS NOT NULL
                THEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) * 3.0
        END
    ) AS height_m,
    NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) AS levels,
    CASE
        WHEN NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0) IS NOT NULL THEN 'BDNB'
        WHEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) IS NOT NULL THEN 'HEURISTIQUE'
        ELSE 'ABSENT'
    END AS height_source,
    NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0) AS raw_height_bdnb,
    NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) AS raw_levels_bdnb,
    CURRENT_TIMESTAMP AS imported_at
FROM bati.bati_staging_bdnb
WHERE data IS NOT NULL AND length(trim(data)) > 0
ON CONFLICT (source, id_source) DO UPDATE SET
    lot = EXCLUDED.lot,
    millesime = EXCLUDED.millesime,
    geom = EXCLUDED.geom,
    height_m = EXCLUDED.height_m,
    levels = EXCLUDED.levels,
    height_source = EXCLUDED.height_source,
    raw_height_bdnb = EXCLUDED.raw_height_bdnb,
    raw_levels_bdnb = EXCLUDED.raw_levels_bdnb,
    imported_at = CURRENT_TIMESTAMP;

COMMIT;

-- Restructuration et statistiques après chargement
VACUUM (FULL, ANALYZE) bati.bati_building;
REINDEX TABLE bati.bati_building;

-- Rejeu déterministe : la contrainte (source, id_source) garantit le même nombre de lignes.
