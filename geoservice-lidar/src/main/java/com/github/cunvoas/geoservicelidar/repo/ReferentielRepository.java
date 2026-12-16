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

    /**
     * Vérifie l'existence d'une zone de parc dans le schéma isochrone.
     *
     * @param parkAreaId identifiant {@code public.park_area.id}
     * @return vrai si le parc existe
     */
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

    /**
     * Vérifie l'existence d'une ville dans le référentiel isochrone.
     *
     * @param cityId identifiant de ville
     * @return vrai si la ville existe
     */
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

    /**
     * Vérifie l'existence d'un EPCI dans le référentiel isochrone.
     *
     * @param com2coId identifiant de communauté de communes
     * @return vrai si l'EPCI existe
     */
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

    /**
     * Identifiants de zones de parc calculées d'une ville pour une année (ou toutes années).
     *
     * @param cityId identifiant de ville
     * @param annee année de référence facultative
     * @return identifiants {@code park_area.id}
     */
    public List<Long> findParkIdsByCity(Long cityId, Integer annee) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT pa.id FROM public.park_area_computed pac"
                        + " JOIN public.park_area pa ON pa.id = pac.id"
                        + " JOIN public.parc_jardin pj ON pj.identifiant = pa.id_parc_jardin"
                        + " WHERE pj.id_city = ? AND (?::int IS NULL OR pac.annee = ?)",
                Long.class, cityId, annee, annee);
    }

    /**
     * Identifiants de zones de parc calculées d'un EPCI pour une année (ou toutes années).
     *
     * @param com2coId identifiant d'EPCI
     * @param annee année de référence facultative
     * @return identifiants {@code park_area.id}
     */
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
     *
     * @param parkAreaId identifiant de la zone de parc
     * @return géométrie du parc et code INSEE, ou null si absent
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
     *
     * @param wkt4326 géométrie WKT WGS84
     * @return géométrie WKT en EPSG:2154
     */
    public String toLambert93Wkt(String wkt4326) {
        return jdbcTemplate.queryForObject(
                "SELECT ST_AsText(ST_Transform(ST_SetSRID(ST_GeomFromText(?), 4326), 2154))",
                String.class, wkt4326);
    }

    /**
     * Géométrie d'un parc et son rattachement territorial.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @param parcEtJardinId identifiant du parc métier
     * @param contourWkt contour réel du parc en WGS84
     * @param inseeCode code INSEE de la commune
     */
    public record ParkGeometry(Long parkAreaId, Long parcEtJardinId, String contourWkt, String inseeCode) {
    }
}
