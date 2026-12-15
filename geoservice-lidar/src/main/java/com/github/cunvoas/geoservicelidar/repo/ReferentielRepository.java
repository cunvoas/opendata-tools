package com.github.cunvoas.geoservicelidar.repo;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Lecture seule du référentiel isochrone (schéma {@code public}) : parcs, territoires,
 * calculs et reprojection PostGIS. Aucune écriture, aucune clé étrangère (D06).
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ReferentielRepository {

    private final JdbcTemplate jdbcTemplate;

    public boolean parkExists(Long parkAreaId) {
        try {
            Boolean exists = jdbcTemplate.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM public.park_area WHERE id = ?)",
                    Boolean.class, parkAreaId);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Référentiel public.park_area illisible : {}", e.getMessage());
            return false;
        }
    }

    public boolean cityExists(Long cityId) {
        try {
            Boolean exists = jdbcTemplate.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM public.city WHERE id = ?)", Boolean.class, cityId);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Référentiel public.city illisible : {}", e.getMessage());
            return false;
        }
    }

    public boolean epciExists(Long com2coId) {
        try {
            Boolean exists = jdbcTemplate.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM public.adm_com2commune WHERE id = ?)",
                    Boolean.class, com2coId);
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Référentiel public.adm_com2commune illisible : {}", e.getMessage());
            return false;
        }
    }

    public List<Long> findParkIdsByCity(Long cityId, Integer annee) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT pa.id FROM public.park_area_computed pac"
                        + " JOIN public.park_area pa ON pa.id = pac.id"
                        + " JOIN public.parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
                        + " WHERE pj.id_city = ? AND (?::int IS NULL OR pac.annee = ?)",
                Long.class, cityId, annee, annee);
    }

    public List<Long> findParkIdsByCom2co(Long com2coId, Integer annee) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT pa.id FROM public.park_area_computed pac"
                        + " JOIN public.park_area pa ON pa.id = pac.id"
                        + " JOIN public.parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
                        + " JOIN public.city ci ON ci.id = pj.id_city"
                        + " WHERE ci.id_comm2co = ? AND (?::int IS NULL OR pac.annee = ?)",
                Long.class, com2coId, annee, annee);
    }

    /**
     * Contour réel du parc (WGS84) et rattachement commune.
     */
    public ParkGeometry findParkGeometry(Long parkAreaId) {
        List<ParkGeometry> rows = jdbcTemplate.query(
                "SELECT pa.id, pa.id_parc_jardin, ST_AsText(pj.contour) AS contour, c.insee_code"
                        + " FROM public.park_area pa"
                        + " JOIN public.parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
                        + " LEFT JOIN public.city c ON c.id = pj.id_city"
                        + " WHERE pa.id = ?",
                (rs, i) -> new ParkGeometry(
                        rs.getLong("id"),
                        rs.getObject("id_parc_jardin") == null ? null : rs.getLong("id_parc_jardin"),
                        rs.getString("contour"),
                        rs.getString("insee_code")),
                parkAreaId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Reprojection WGS84 -> Lambert-93 via PostGIS (lecture seule).
     */
    public String toLambert93Wkt(String wkt4326) {
        return jdbcTemplate.queryForObject(
                "SELECT ST_AsText(ST_Transform(ST_SetSRID(ST_GeomFromText(?), 4326), 2154))",
                String.class, wkt4326);
    }

    public record ParkGeometry(Long parkAreaId, Long parcEtJardinId, String contourWkt, String inseeCode) {
    }
}
