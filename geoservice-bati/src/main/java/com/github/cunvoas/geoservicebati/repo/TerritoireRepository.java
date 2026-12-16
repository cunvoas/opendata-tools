package com.github.cunvoas.geoservicebati.repo;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Lecture seule du référentiel territorial du schéma isochrone ({@code public.city}).
 * Aucune clé étrangère, aucune écriture (D02, D06.1).
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class TerritoireRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * Indique si le lot (FR ou code département) existe dans le référentiel territorial lu.
     */
    /**
     * Vérifie qu'un lot géographique existe dans le référentiel territorial lu en lecture seule.
     *
     * @param lot lot {@code FR} ou code département
     * @return vrai si le lot est connu (FR toujours vrai), faux si absent ou référentiel illisible
     */
    public boolean existsLot(String lot) {
        if ("FR".equals(lot)) {
            return true;
        }
        try {
            Boolean exists = jdbcTemplate.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM public.city WHERE insee_code LIKE ?)",
                    Boolean.class, lot + "%");
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.warn("Référentiel territorial public.city illisible : {}", e.getMessage());
            return false;
        }
    }

    /**
     * Départements couverts par le lot (lot FR = tous les départements présents dans public.city).
     */
    /**
     * Départements couverts par le lot demandé.
     *
     * @param lot lot {@code FR} (tous les départements du référentiel) ou code département
     * @return liste de codes département
     */
    public List<String> findDepartments(String lot) {
        if (!"FR".equals(lot)) {
            return List.of(lot);
        }
        try {
            return jdbcTemplate.queryForList(
                    "SELECT DISTINCT left(insee_code, 2) FROM public.city"
                            + " WHERE insee_code IS NOT NULL AND length(insee_code) >= 2 ORDER BY 1",
                    String.class);
        } catch (Exception e) {
            log.warn("Référentiel territorial public.city illisible : {}", e.getMessage());
            return List.of();
        }
    }
}
