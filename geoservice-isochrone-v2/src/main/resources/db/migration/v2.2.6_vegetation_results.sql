-- Mesures de vegetation Copernicus par objet : parc, IRIS ou cadastre.
-- Cle metier composite : type_objet + identifiant de l'objet (un seul renseigne).
-- Pas de reprise de donnees : seule la structure est creee.
CREATE TABLE IF NOT EXISTS public.vegetation_results (
    id BIGSERIAL PRIMARY KEY,
    type_objet VARCHAR(30) NOT NULL,
    parc_et_jardin_id BIGINT,
    iris_fid INTEGER,
    cadastre_id VARCHAR(5),
    ndvi_mean NUMERIC(6,4),
    ndvi_min NUMERIC(6,4),
    ndvi_max NUMERIC(6,4),
    ndvi_stddev NUMERIC(6,4),
    ndre_mean NUMERIC(6,4),
    ndre_min NUMERIC(6,4),
    ndre_max NUMERIC(6,4),
    ndre_stddev NUMERIC(6,4),
    gndvi_mean NUMERIC(6,4),
    gndvi_min NUMERIC(6,4),
    gndvi_max NUMERIC(6,4),
    gndvi_stddev NUMERIC(6,4),
    savi_mean NUMERIC(6,4),
    savi_min NUMERIC(6,4),
    savi_max NUMERIC(6,4),
    savi_stddev NUMERIC(6,4),
    ndvi_acquisition_date TIMESTAMP,
    ndvi_request_date TIMESTAMP,
    CONSTRAINT ck_vegetation_results_target CHECK (
        (type_objet = 'PARC_ET_JARDIN' AND parc_et_jardin_id IS NOT NULL AND iris_fid IS NULL AND cadastre_id IS NULL)
        OR (type_objet = 'IRIS' AND iris_fid IS NOT NULL AND parc_et_jardin_id IS NULL AND cadastre_id IS NULL)
        OR (type_objet = 'CADASTRE' AND cadastre_id IS NOT NULL AND parc_et_jardin_id IS NULL AND iris_fid IS NULL)
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_results_parc
    ON public.vegetation_results (parc_et_jardin_id)
    WHERE type_objet = 'PARC_ET_JARDIN';
CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_results_iris
    ON public.vegetation_results (iris_fid)
    WHERE type_objet = 'IRIS';
CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_results_cadastre
    ON public.vegetation_results (cadastre_id)
    WHERE type_objet = 'CADASTRE';

-- File d'attente des rafraichissements de vegetation, traitee par lots par VegetationBatchJobService.
-- Cle metier composite : type_objet + identifiant de l'objet (un seul renseigne).
CREATE TABLE IF NOT EXISTS public.vegetation_job (
    job_id BIGSERIAL PRIMARY KEY,
    type_objet VARCHAR(30) NOT NULL,
    parc_et_jardin_id BIGINT,
    iris_fid INTEGER,
    cadastre_id VARCHAR(5),
    demand TIMESTAMP NOT NULL DEFAULT now(),
    processed TIMESTAMP,
    status INTEGER NOT NULL DEFAULT 0,
    force BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_vegetation_job_target CHECK (
        (type_objet = 'PARC_ET_JARDIN' AND parc_et_jardin_id IS NOT NULL AND iris_fid IS NULL AND cadastre_id IS NULL)
        OR (type_objet = 'IRIS' AND iris_fid IS NOT NULL AND parc_et_jardin_id IS NULL AND cadastre_id IS NULL)
        OR (type_objet = 'CADASTRE' AND cadastre_id IS NOT NULL AND parc_et_jardin_id IS NULL AND iris_fid IS NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_vegetation_job_status_demand
    ON public.vegetation_job (status, demand);
CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_job_parc
    ON public.vegetation_job (parc_et_jardin_id)
    WHERE type_objet = 'PARC_ET_JARDIN';
CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_job_iris
    ON public.vegetation_job (iris_fid)
    WHERE type_objet = 'IRIS';
CREATE UNIQUE INDEX IF NOT EXISTS uq_vegetation_job_cadastre
    ON public.vegetation_job (cadastre_id)
    WHERE type_objet = 'CADASTRE';
