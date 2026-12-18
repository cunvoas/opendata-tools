-- Autorise la source OSM (ordinal 3) dans la contrainte restaurée de parc_jardin.
-- Les enums ParcSourceEnum et ParcStatusEnum sont persistés en ordinal par Hibernate ;
-- la contrainte issue de l'ancien schéma n'acceptait que 0..2 pour source.
DO $$
DECLARE
    source_type text;
BEGIN
    SELECT data_type INTO source_type
      FROM information_schema.columns
     WHERE table_schema = 'public'
       AND table_name = 'parc_jardin'
       AND column_name = 'source';

    EXECUTE 'ALTER TABLE public.parc_jardin DROP CONSTRAINT IF EXISTS parc_jardin_source_check';

    IF source_type IN ('character varying', 'text') THEN
        EXECUTE 'ALTER TABLE public.parc_jardin ADD CONSTRAINT parc_jardin_source_check '
             || 'CHECK (source IN (''OPENDATA'', ''PREFECTURE'', ''AUTMEL'', ''OSM''))';
    ELSE
        EXECUTE 'ALTER TABLE public.parc_jardin ADD CONSTRAINT parc_jardin_source_check '
             || 'CHECK (source IN (0, 1, 2, 3))';
    END IF;
END $$;
