package com.github.cunvoas.geoservicebati.repo;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoservicebati.service.BatiImportService.BuildingRecord;

import lombok.RequiredArgsConstructor;

/**
 * Accès SQL au bâti normalisé : ensemble des écritures par lots (JdbcTemplate batchUpdate),
 * jamais d'insert unitaire par entité JPA.
 */
@Repository
@RequiredArgsConstructor
public class BatiBuildingRepository {

    private static final String UPSERT = "INSERT INTO bati.bati_building ("
            + "source, id_source, lot, millesime, geom, height_m, levels, height_source,"
            + " raw_height_bdnb, raw_levels_bdnb, raw_height_osm, raw_levels_osm, imported_at"
            + ") VALUES (?, ?, ?, ?, ST_SetSRID(ST_GeomFromText(?, 4326)), ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)"
            + " ON CONFLICT (source, id_source) DO UPDATE SET"
            + " lot = EXCLUDED.lot, millesime = EXCLUDED.millesime, geom = EXCLUDED.geom,"
            + " height_m = EXCLUDED.height_m, levels = EXCLUDED.levels,"
            + " height_source = EXCLUDED.height_source,"
            + " raw_height_bdnb = EXCLUDED.raw_height_bdnb, raw_levels_bdnb = EXCLUDED.raw_levels_bdnb,"
            + " raw_height_osm = EXCLUDED.raw_height_osm, raw_levels_osm = EXCLUDED.raw_levels_osm,"
            + " imported_at = CURRENT_TIMESTAMP";

    private final JdbcTemplate jdbcTemplate;

    /**
     * Enregistre un lot de bâtiments en une opération JDBC groupée (upsert sur source + id_source).
     *
     * @param records bâtiments à persister (lot borné par l'appelant)
     */
    public void saveBatch(List<BuildingRecord> records) {
        List<Object[]> args = new ArrayList<>(records.size());
        for (BuildingRecord r : records) {
            args.add(new Object[] {
                r.source(), r.idSource(), r.lot(), r.millesime(), r.wkt(),
                r.heightM(), r.levels(), r.heightSource().name(),
                r.rawBdnbHeight(), r.rawBdnbLevels(), r.rawOsmHeight(), r.rawOsmLevels()
            });
        }
        jdbcTemplate.batchUpdate(UPSERT, args);
    }

    /**
     * Liste les bâtiments d'un lot, éventuellement filtrés par millésime.
     *
     * @param lot lot géographique ({@code FR} ou département)
     * @param millesime millésime facultatif
     * @return lignes de bâtiments triées par identifiant
     */
    public List<BuildingRow> findByLot(String lot, String millesime) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, source, id_source, lot, millesime, height_m, levels, height_source, imported_at"
                        + " FROM bati.bati_building WHERE lot = ?");
        List<Object> args = new ArrayList<>();
        args.add(lot);
        if (millesime != null && !millesime.isBlank()) {
            sql.append(" AND millesime = ?");
            args.add(millesime);
        }
        sql.append(" ORDER BY id");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new BuildingRow(
                rs.getLong("id"),
                rs.getString("source"),
                rs.getString("id_source"),
                rs.getString("lot"),
                rs.getString("millesime"),
                rs.getBigDecimal("height_m"),
                rs.getObject("levels") == null ? null : rs.getInt("levels"),
                rs.getString("height_source"),
                rs.getTimestamp("imported_at")), args.toArray());
    }

    /**
     * Indique si au moins un bâtiment est chargé pour le lot (distinction « non chargé »).
     *
     * @param lot lot géographique
     * @return vrai si des lignes existent
     */
    public boolean hasAny(String lot) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM bati.bati_building WHERE lot = ?", Integer.class, lot);
        return count != null && count > 0;
    }

    /**
     * Trace l'état d'acquisition d'une zone OSM (OK, EMPTY ou ERROR).
     *
     * @param jobId identifiant du job parent
     * @param zoneCode code de la zone (département)
     * @param state état de la zone
     * @param detail détail facultatif (nombre de bâtiments ou message d'erreur)
     */
    public void recordOsmZone(Long jobId, String zoneCode, String state, String detail) {
        jdbcTemplate.update(
                "INSERT INTO bati.bati_osm_zone (job_id, zone_code, state, detail, updated_at)"
                        + " VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)"
                        + " ON CONFLICT (job_id, zone_code) DO UPDATE SET"
                        + " state = EXCLUDED.state, detail = EXCLUDED.detail, updated_at = CURRENT_TIMESTAMP",
                jobId, zoneCode, state, detail);
    }

    /**
     * Ligne de bâti restituée par l'API de lecture.
     *
     * @param id identifiant technique
     * @param source source d'origine (BDNB ou OSM)
     * @param idSource identifiant source
     * @param lot lot géographique
     * @param millesime millésime de chargement
     * @param heightM hauteur arbitrée en mètres (nullable)
     * @param levels nombre de niveaux (nullable)
     * @param heightSource provenance de la hauteur
     * @param importedAt horodatage d'import
     */
    public record BuildingRow(Long id, String source, String idSource, String lot, String millesime,
            java.math.BigDecimal heightM, Integer levels, String heightSource, Timestamp importedAt) {
    }
}
