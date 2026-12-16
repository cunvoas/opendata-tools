package com.github.cunvoas.geoservicebati.service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

import javax.sql.DataSource;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chargement massif BDNB : {@code COPY} vers la table staging puis
 * {@code INSERT … SELECT} (même SQL que {@code sql/massImportBdnb.sql}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BdnbImportService {

    private static final String CONVERT_SQL =
            "INSERT INTO bati.bati_building ("
            + " source, id_source, lot, millesime, geom, height_m, levels, height_source,"
            + " raw_height_bdnb, raw_levels_bdnb, imported_at"
            + ") SELECT 'BDNB',"
            + " COALESCE(data::json -> 'properties' ->> 'batiment_groupe_id', data::json -> 'properties' ->> 'id'),"
            + " ?, ?,"
            + " ST_SetSRID(ST_GeomFromGeoJSON(data::json -> 'geometry'), 4326),"
            + " COALESCE(NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0),"
            + "   CASE WHEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) IS NOT NULL"
            + "        THEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) * 3.0 END),"
            + " NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0),"
            + " CASE WHEN NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0) IS NOT NULL THEN 'BDNB'"
            + "      WHEN NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0) IS NOT NULL THEN 'HEURISTIQUE'"
            + "      ELSE 'ABSENT' END,"
            + " NULLIF((data::json -> 'properties' ->> 'h_max')::numeric, 0),"
            + " NULLIF((data::json -> 'properties' ->> 'nb_floors')::integer, 0),"
            + " CURRENT_TIMESTAMP"
            + " FROM bati.bati_staging_bdnb"
            + " WHERE data IS NOT NULL AND length(trim(data)) > 0"
            + " ON CONFLICT (source, id_source) DO UPDATE SET"
            + " lot = EXCLUDED.lot, millesime = EXCLUDED.millesime, geom = EXCLUDED.geom,"
            + " height_m = EXCLUDED.height_m, levels = EXCLUDED.levels,"
            + " height_source = EXCLUDED.height_source,"
            + " raw_height_bdnb = EXCLUDED.raw_height_bdnb, raw_levels_bdnb = EXCLUDED.raw_levels_bdnb,"
            + " imported_at = CURRENT_TIMESTAMP";

    private final DataSource dataSource;

    @Value("${application.bati.bdnb-source-dir:}")
    private String sourceDir;

    /**
     * Charge le fichier GeoJSON BDNB du lot depuis le répertoire configuré.
     *
     * @param lot lot géographique (nom du fichier {@code <lot>.geojson})
     * @param millesime millésime à associer aux lignes
     * @return nombre de lignes chargées
     */
    public int importLot(String lot, String millesime) {
        if (sourceDir == null || sourceDir.isBlank()) {
            throw new IllegalStateException("Répertoire source BDNB non configuré (application.bati.bdnb-source-dir)");
        }
        Path file = Path.of(sourceDir).resolve(lot + ".geojson");
        if (!Files.isReadable(file)) {
            throw new IllegalStateException("Fichier BDNB introuvable ou illisible : " + file);
        }
        return importFile(lot, millesime, file);
    }

    /**
     * Charge un fichier GeoJSON (1 ligne = 1 objet) vers le staging par COPY puis conversion
     * par {@code INSERT … SELECT}, avec analyse et réindexation en fin de transaction.
     *
     * @param lot lot géographique
     * @param millesime millésime à associer aux lignes
     * @param file fichier source lisible
     * @return nombre de lignes de la table staging converties
     */
    public int importFile(String lot, String millesime, Path file) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (Statement st = connection.createStatement()) {
                    st.execute("TRUNCATE bati.bati_staging_bdnb");
                }
                CopyManager copyManager = connection.unwrap(PGConnection.class).getCopyAPI();
                try (InputStream in = Files.newInputStream(file)) {
                    copyManager.copyIn(
                            "COPY bati.bati_staging_bdnb (data) FROM STDIN ENCODING 'UTF8'", in);
                }
                int inserted;
                try (var ps = connection.prepareStatement(CONVERT_SQL)) {
                    ps.setString(1, lot);
                    ps.setString(2, millesime);
                    inserted = ps.executeUpdate();
                }
                connection.commit();
                connection.setAutoCommit(true);
                try (Statement st = connection.createStatement()) {
                    st.execute("VACUUM (ANALYZE) bati.bati_building");
                    st.execute("REINDEX TABLE bati.bati_building");
                }
                log.info("BDNB chargé pour lot={} millesime={} : {} lignes", lot, millesime, inserted);
                return inserted;
            } catch (Exception e) {
                connection.rollback();
                throw e;
            }
        } catch (Exception e) {
            throw new IllegalStateException("Échec chargement BDNB : " + e.getMessage(), e);
        }
    }
}
