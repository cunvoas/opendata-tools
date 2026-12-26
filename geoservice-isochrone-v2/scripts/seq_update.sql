-- SELECT c.relname FROM pg_class c WHERE c.relkind = 'S' order BY c.relname;

ALTER SEQUENCE IF EXISTS bati.bati_building_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS bati.bati_job_job_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS lidar.lidar_job_job_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS lidar.lidar_result_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.manual_eval_work_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.manual_park_proposal_meta_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.manual_park_proposal_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.ndvi_job_job_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.ndvi_observation_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.ndvi_result_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.park_proposal_meta_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_activity_stats INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_asso INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_city INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_com2com INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_contrib INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_dashboard INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_ign_topo_vegetal INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_mel_park INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_park INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_park_entrance INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_park_pref INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_photo INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_project_simul INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_refresh_token INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_region INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.seq_ign_topo_vegetal_splited INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.vegetation_job_job_id_seq INCREMENT 1 START 1;
ALTER SEQUENCE IF EXISTS public.vegetation_results_id_seq INCREMENT 1 START 1;

SELECT setval('bati.bati_building_id_seq', COALESCE((SELECT max(id) FROM bati.bati_building), 0) + 1, false);
SELECT setval('bati.bati_job_job_id_seq', COALESCE((SELECT max(job_id) FROM bati.bati_job), 0) + 1, false);
SELECT setval('lidar.lidar_job_job_id_seq', COALESCE((SELECT max(job_id) FROM lidar.lidar_job), 0) + 1, false);
SELECT setval('lidar.lidar_result_id_seq', COALESCE((SELECT max(id) FROM lidar.lidar_result), 0) + 1, false);
SELECT setval('public.manual_eval_work_seq', COALESCE((SELECT max(id) FROM public.manual_eval_work), 0) + 1, false);
SELECT setval('public.manual_park_proposal_meta_seq', COALESCE((SELECT max(id) FROM public.manual_park_proposal_meta), 0) + 1, false);
SELECT setval('public.manual_park_proposal_seq', COALESCE((SELECT max(id) FROM public.manual_park_proposal), 0) + 1, false);
SELECT setval('public.ndvi_job_job_id_seq', COALESCE((SELECT max(job_id) FROM public.ndvi_job), 0) + 1, false);
SELECT setval('public.ndvi_observation_id_seq', COALESCE((SELECT max(id) FROM public.ndvi_observation), 0) + 1, false);
SELECT setval('public.ndvi_result_id_seq', COALESCE((SELECT max(id) FROM public.ndvi_result), 0) + 1, false);
SELECT setval('public.park_proposal_meta_seq', COALESCE((SELECT max(id) FROM public.park_proposal_meta), 0) + 1, false);
SELECT setval('public.seq_activity_stats', COALESCE((SELECT max(id) FROM public.adm_activity_stats), 0) + 1, false);
SELECT setval('public.seq_asso', COALESCE((SELECT max(id) FROM public.adm_asso), 0) + 1, false);
SELECT setval('public.seq_city', COALESCE((SELECT max(id) FROM public.city), 0) + 1, false);
SELECT setval('public.seq_com2com', COALESCE((SELECT max(id) FROM public.adm_com2commune), 0) + 1, false);
SELECT setval('public.seq_contrib', COALESCE((SELECT max(id) FROM public.adm_contrib), 0) + 1, false);
SELECT setval('public.seq_dashboard', COALESCE((SELECT max(id) FROM public.dashboard), 0) + 1, false);
DO $$
BEGIN
  IF to_regclass('public.ign_topo_vegetal') IS NOT NULL THEN
    EXECUTE $sql$SELECT setval('public.seq_ign_topo_vegetal', COALESCE((SELECT max(id::bigint) FROM public.ign_topo_vegetal WHERE id ~ '^[0-9]+$'), 0) + 1, false)$sql$;
  END IF;
END $$;
SELECT setval('public.seq_mel_park', COALESCE((SELECT max(identifiant) FROM public.parc_jardin), 0) + 1, false);
SELECT setval('public.seq_park', COALESCE((SELECT max(id) FROM public.park_area), 0) + 1, false);
SELECT setval('public.seq_park_entrance', COALESCE((SELECT max(id) FROM public.park_entrance), 0) + 1, false);
SELECT setval('public.seq_park_pref', COALESCE((SELECT max(identifiant) FROM public.parc_prefecture), 0) + 1, false);
SELECT setval('public.seq_photo', COALESCE((SELECT max(id) FROM public.parc_photo), 0) + 1, false);
SELECT setval('public.seq_project_simul', COALESCE((SELECT max(id) FROM public.project_simul), 0) + 1, false);
SELECT setval('public.seq_refresh_token', COALESCE((SELECT max(id) FROM public.auth_refresh_token), 0) + 1, false);
SELECT setval('public.seq_region', COALESCE((SELECT max(id) FROM public.adm_region), 0) + 1, false);

DO $$
BEGIN
  IF to_regclass('public.ign_topo_vegetal_splited') IS NOT NULL THEN
    EXECUTE $sql$SELECT setval('public.seq_ign_topo_vegetal_splited', COALESCE((SELECT max(id) FROM public.ign_topo_vegetal_splited), 0) + 1, false)$sql$;
  END IF;
END $$;
SELECT setval('public.vegetation_job_job_id_seq', COALESCE((SELECT max(job_id) FROM public.vegetation_job), 0) + 1, false);
SELECT setval('public.vegetation_results_id_seq', COALESCE((SELECT max(id) FROM public.vegetation_results), 0) + 1, false);
