-- Ajout des jobs de vegetation (vegetation_job) pour les IRIS et les CADASTRE
-- d'une region — version pgAdmin (pas de variables psql, pas de meta-commandes).
--
-- MODE PAR DEFAUT : ROLLBACK (aucune insertion conservee). Verifier les compteurs
-- affiches, puis remplacer ROLLBACK par COMMIT en fin de script et re-executer.
--
-- ETAPE 1 : editer UNIQUEMENT le bloc "CIBLE" ci-dessous (id_region).
-- ETAPE 2 : executer tout le script (F5) dans le Query Tool.
-- ETAPE 3 : lire les compteurs, puis COMMIT si tout est correct.
--
-- La region est lue via city.id_region (meme perimetre que les listes de
-- communes de l'application). Un objet est considere existant des qu'un ligne
-- vegetation_job existe pour le meme type et le meme identifiant, quel que soit
-- son statut.

BEGIN;

-- ===== CIBLE : editer cette valeur =====
CREATE TEMP TABLE tmp_cible ON COMMIT DROP AS
SELECT 9::bigint AS id_region   -- <- id de la region (ex. 9 = Hauts-de-France)
;

SELECT r.id, r.name
FROM public.adm_region r
JOIN tmp_cible c ON c.id_region = r.id;

-- ===== Volumes avant insertion =====
WITH cibles_iris AS (
  SELECT DISTINCT i.fid
  FROM public.iris_shape i
  JOIN public.city c ON c.insee_code = i.code_insee
  CROSS JOIN tmp_cible p
  WHERE c.id_region = p.id_region
    AND i.fid IS NOT NULL
    AND i.contour IS NOT NULL
),
cibles_cadastre AS (
  SELECT DISTINCT ca.id_insee
  FROM public.cadastre ca
  JOIN public.city c ON c.insee_code = ca.id_insee
  CROSS JOIN tmp_cible p
  WHERE c.id_region = p.id_region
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

-- ===== Insertion IRIS =====
INSERT INTO public.vegetation_job (type_objet, iris_fid, demand, status, force)
SELECT DISTINCT 'IRIS', i.fid, now(), 0, false
FROM public.iris_shape i
JOIN public.city c ON c.insee_code = i.code_insee
CROSS JOIN tmp_cible p
WHERE c.id_region = p.id_region
  AND i.fid IS NOT NULL
  AND i.contour IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM public.vegetation_job j
    WHERE j.type_objet = 'IRIS' AND j.iris_fid = i.fid
  )
ON CONFLICT DO NOTHING;

-- ===== Insertion CADASTRE =====
INSERT INTO public.vegetation_job (type_objet, cadastre_id, demand, status, force)
SELECT DISTINCT 'CADASTRE', ca.id_insee, now(), 0, false
FROM public.cadastre ca
JOIN public.city c ON c.insee_code = ca.id_insee
CROSS JOIN tmp_cible p
WHERE c.id_region = p.id_region
  AND ca.id_insee IS NOT NULL
  AND ca.geo_shape IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM public.vegetation_job j
    WHERE j.type_objet = 'CADASTRE' AND j.cadastre_id = ca.id_insee
  )
ON CONFLICT DO NOTHING;

-- ===== Jobs IRIS et CADASTRE de la region (etat apres insertion) =====
SELECT j.type_objet, count(*) AS nb_jobs
FROM public.vegetation_job j
CROSS JOIN tmp_cible p
WHERE (j.type_objet = 'IRIS' AND EXISTS (
         SELECT 1 FROM public.iris_shape i
         JOIN public.city c ON c.insee_code = i.code_insee
         WHERE i.fid = j.iris_fid AND c.id_region = p.id_region))
   OR (j.type_objet = 'CADASTRE' AND EXISTS (
         SELECT 1 FROM public.cadastre ca
         JOIN public.city c ON c.insee_code = ca.id_insee
         WHERE ca.id_insee = j.cadastre_id AND c.id_region = p.id_region))
GROUP BY j.type_objet
ORDER BY j.type_objet;

-- ===== Fin : ROLLBACK par securite =====
-- Remplacer ROLLBACK par COMMIT apres verification des compteurs ci-dessus.
ROLLBACK;
