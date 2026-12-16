package com.github.cunvoas.geoservicelidar.repo;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoservicelidar.extern.LidarMnhStatistics;

import lombok.RequiredArgsConstructor;

/**
 * Persistance et lecture des mesures LiDAR dans le schéma {@code lidar} (SQL direct).
 */
@Repository
@RequiredArgsConstructor
public class LidarResultRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Indique si une mesure existe déjà pour un parc.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @return vrai si au moins une mesure est enregistrée
     */
    public boolean existsByParkAreaId(Long parkAreaId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM lidar.lidar_result WHERE park_area_id = ?",
                Integer.class, parkAreaId);
        return count != null && count > 0;
    }

    /**
     * Enregistre une mesure MNH agrégée pour un parc.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @param parcEtJardinId identifiant du parc métier
     * @param inseeCode code INSEE de la commune
     * @param requestedAt date de calcul
     * @param s statistiques MNH et métadonnées de mission
     */
    public void save(Long parkAreaId, Long parcEtJardinId, String inseeCode, Date requestedAt,
            LidarMnhStatistics s) {
        jdbcTemplate.update(
                "INSERT INTO lidar.lidar_result (park_area_id, parc_et_jardin_id, cadastre_id,"
                        + " requested_at, mission_code, acquisition_start_date, acquisition_end_date,"
                        + " sensor, resolution_m, sample_count, mnh_mean, mnh_min, mnh_max, mnh_stddev,"
                        + " pct_under_0_5, pct_0_5_to_2, pct_2_to_5, pct_5_to_15, pct_above_15,"
                        + " building_masked) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                parkAreaId, parcEtJardinId, inseeCode, new java.sql.Timestamp(requestedAt.getTime()),
                s.missionCode(),
                s.acquisitionStartDate() == null ? null : new java.sql.Timestamp(s.acquisitionStartDate().getTime()),
                s.acquisitionEndDate() == null ? null : new java.sql.Timestamp(s.acquisitionEndDate().getTime()),
                s.sensor(), s.resolutionM(), s.sampleCount(), s.mnhMean(), s.mnhMin(), s.mnhMax(),
                s.mnhStddev(), s.pctUnder05(), s.pct05To2(), s.pct2To5(), s.pct5To15(), s.pctAbove15(),
                s.buildingMasked());
    }

    /**
     * Lit la mesure la plus récente d'un parc.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @return mesure ou null si aucune
     */
    public ResultRow findLatestByParkAreaId(Long parkAreaId) {
        List<ResultRow> rows = jdbcTemplate.query(
                "SELECT park_area_id, parc_et_jardin_id, cadastre_id, requested_at, mission_code,"
                        + " acquisition_start_date, acquisition_end_date, sensor, resolution_m,"
                        + " sample_count, mnh_mean, mnh_min, mnh_max, mnh_stddev,"
                        + " pct_under_0_5, pct_0_5_to_2, pct_2_to_5, pct_5_to_15, pct_above_15, building_masked"
                        + " FROM lidar.lidar_result WHERE park_area_id = ? ORDER BY requested_at DESC LIMIT 1",
                (rs, i) -> new ResultRow(
                        rs.getLong("park_area_id"),
                        rs.getObject("parc_et_jardin_id") == null ? null : rs.getLong("parc_et_jardin_id"),
                        rs.getString("cadastre_id"),
                        rs.getTimestamp("requested_at"),
                        rs.getString("mission_code"),
                        rs.getTimestamp("acquisition_start_date"),
                        rs.getTimestamp("acquisition_end_date"),
                        rs.getString("sensor"),
                        rs.getBigDecimal("resolution_m"),
                        rs.getObject("sample_count") == null ? null : rs.getInt("sample_count"),
                        rs.getBigDecimal("mnh_mean"),
                        rs.getBigDecimal("mnh_min"),
                        rs.getBigDecimal("mnh_max"),
                        rs.getBigDecimal("mnh_stddev"),
                        rs.getBigDecimal("pct_under_0_5"),
                        rs.getBigDecimal("pct_0_5_to_2"),
                        rs.getBigDecimal("pct_2_to_5"),
                        rs.getBigDecimal("pct_5_to_15"),
                        rs.getBigDecimal("pct_above_15"),
                        rs.getBoolean("building_masked")),
                parkAreaId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Mesure LiDAR persistée, exposée par l'API de lecture.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @param parcEtJardinId identifiant du parc métier
     * @param cadastreId code INSEE de la commune
     * @param requestedAt date de calcul
     * @param missionCode code mission IGN
     * @param acquisitionStartDate début d'acquisition du vol
     * @param acquisitionEndDate fin d'acquisition du vol
     * @param sensor capteur LiDAR déclaré
     * @param resolutionM résolution effective de la grille
     * @param sampleCount nombre de pixels valides
     * @param mnhMean hauteur moyenne (m)
     * @param mnhMin hauteur minimale (m)
     * @param mnhMax hauteur maximale (m)
     * @param mnhStddev écart-type des hauteurs (m)
     * @param pctUnder05 pourcentage &lt; 0,5 m
     * @param pct05To2 pourcentage 0,5–2 m
     * @param pct2To5 pourcentage 2–5 m
     * @param pct5To15 pourcentage 5–15 m
     * @param pctAbove15 pourcentage &ge; 15 m
     * @param buildingMasked indicateur de masquage bâti
     */
    public record ResultRow(Long parkAreaId, Long parcEtJardinId, String cadastreId, Date requestedAt,
            String missionCode, Date acquisitionStartDate, Date acquisitionEndDate, String sensor,
            BigDecimal resolutionM, Integer sampleCount, BigDecimal mnhMean, BigDecimal mnhMin,
            BigDecimal mnhMax, BigDecimal mnhStddev, BigDecimal pctUnder05, BigDecimal pct05To2,
            BigDecimal pct2To5, BigDecimal pct5To15, BigDecimal pctAbove15, boolean buildingMasked) {
    }
}
