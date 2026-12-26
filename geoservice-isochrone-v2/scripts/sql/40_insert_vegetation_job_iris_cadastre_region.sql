-- Ajout des jobs de vegetation (vegetation_job) pour les IRIS et les CADASTRE
-- d'une region. Les objets deja presents dans vegetation_job sont ignores.
--
-- Usage :
--   psql "$DB_URL" -f scripts/sql/40_insert_vegetation_job_iris_cadastre_region.sql \
--        -v id_region=9
--
-- La region est lue via city.id_region (meme perimetre que les listes de
-- communes de l'application). Un objet est considere existant des qu'une ligne
-- vegetation_job existe pour le meme type et le meme identifiant, quel que soit
-- son statut.
\set ON_ERROR_STOP on
\pset pager off

\if :{?id_region}
\else
  \echo 'ERREUR : fournir -v id_region=...'
  \quit 1
\endif

\echo '=== Region ==='
SELECT r.id, r.name
FROM public.adm_region r
WHERE r.id = :id_region;

\echo '=== Volumes avant insertion ==='
WITH cibles_iris AS (
  SELECT DISTINCT i.fid
  FROM public.iris_shape i
  JOIN public.city c ON c.insee_code = i.code_insee
  WHERE c.id_region = :id_region
    AND i.fid IS NOT NULL
    AND i.contour IS NOT NULL
),
cibles_cadastre AS (
  SELECT DISTINCT ca.id_insee
  FROM public.cadastre ca
  JOIN public.city c ON c.insee_code = ca.id_insee
  WHERE c.id_region = :id_region
    AND ca.id_insee IS NOT NULL
    AND ca.geo_shape IS NOT NULL
)
SELECT (SELECT count(*) FROM cibles_iris) AS iris_cibles,
       (SELECT count(*) FROM cibles_iris t
         WHERE NOT EXISTS (SELECT 1 FROM public.vegetation_job j
                            WHERE j.type_objet = 'IRIS' AND j.iris_fid = t.fid)) AS iris_a_inserer,
       (SELECT count(*) FROM cibles_cadastre) AS cadastre_cibles,
       (SELECT count(*) FROM cibles_cadastre t
         WHERE NOT EXISTS (SELECT 1 FROM public.vegetation_job j
                            WHERE j.type_objet = 'CADASTRE' AND j.cadastre_id = t.id_insee)) AS cadastre_a_inserer;

BEGIN;

INSERT INTO public.vegetation_job (type_objet, iris_fid, demand, status, force)
SELECT DISTINCT 'IRIS', i.fid, now(), 0, false
FROM public.iris_shape i
JOIN public.city c ON c.insee_code = i.code_insee
WHERE c.id_region = :id_region
  AND i.fid IS NOT NULL
  AND i.contour IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM public.vegetation_job j
    WHERE j.type_objet = 'IRIS' AND j.iris_fid = i.fid
  )
ON CONFLICT DO NOTHING;

INSERT INTO public.vegetation_job (type_objet, cadastre_id, demand, status, force)
SELECT DISTINCT 'CADASTRE', ca.id_insee, now(), 0, false
FROM public.cadastre ca
JOIN public.city c ON c.insee_code = ca.id_insee
WHERE c.id_region = :id_region
  AND ca.id_insee IS NOT NULL
  AND ca.geo_shape IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM public.vegetation_job j
    WHERE j.type_objet = 'CADASTRE' AND j.cadastre_id = ca.id_insee
  )
ON CONFLICT DO NOTHING;

COMMIT;

\echo '=== Jobs IRIS et CADASTRE de la region apres insertion ==='
SELECT j.type_objet, count(*) AS nb_jobs
FROM public.vegetation_job j
WHERE (j.type_objet = 'IRIS' AND EXISTS (
         SELECT 1 FROM public.iris_shape i
         JOIN public.city c ON c.insee_code = i.code_insee
         WHERE i.fid = j.iris_fid AND c.id_region = :id_region))
   OR (j.type_objet = 'CADASTRE' AND EXISTS (
         SELECT 1 FROM public.cadastre ca
         JOIN public.city c ON c.insee_code = ca.id_insee
         WHERE ca.id_insee = j.cadastre_id AND c.id_region = :id_region))
GROUP BY j.type_objet
ORDER BY j.type_objet;
