-- A JOUER MANUELLEMENT, apres deploiement du code qui lit vegetation_results.
-- Supprime de park_area_computed les colonnes de vegetation desormais portees
-- par vegetation_results. Aucune donnee n'est recopiee par la migration.
ALTER TABLE public.park_area_computed
    DROP COLUMN IF EXISTS ndvi_mean,
    DROP COLUMN IF EXISTS ndvi_min,
    DROP COLUMN IF EXISTS ndvi_max,
    DROP COLUMN IF EXISTS ndvi_stddev,
    DROP COLUMN IF EXISTS ndre_mean,
    DROP COLUMN IF EXISTS ndre_min,
    DROP COLUMN IF EXISTS ndre_max,
    DROP COLUMN IF EXISTS ndre_stddev,
    DROP COLUMN IF EXISTS gndvi_mean,
    DROP COLUMN IF EXISTS gndvi_min,
    DROP COLUMN IF EXISTS gndvi_max,
    DROP COLUMN IF EXISTS gndvi_stddev,
    DROP COLUMN IF EXISTS savi_mean,
    DROP COLUMN IF EXISTS savi_min,
    DROP COLUMN IF EXISTS savi_max,
    DROP COLUMN IF EXISTS savi_stddev,
    DROP COLUMN IF EXISTS ndvi_acquisition_date,
    DROP COLUMN IF EXISTS ndvi_request_date;

-- Optionnel : anciennes tables de l'ancien modele, a supprimer manuellement
-- apres verification (les donnees ne sont pas reprises).
-- DROP TABLE IF EXISTS public.ndvi_result;
-- DROP TABLE IF EXISTS public.ndvi_job;
-- DROP TABLE IF EXISTS public.ndvi_observation;
