package com.github.cunvoas.geoservicebati.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository;
import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository.BuildingRow;

import lombok.RequiredArgsConstructor;

/**
 * Persistance massive du bâti par lots (JdbcTemplate batchUpdate), sans insert ligne à ligne JPA.
 */
@Service
@RequiredArgsConstructor
public class BatiImportService {

    private final BatiBuildingRepository buildingRepository;

    /**
     * Persiste un lot de bâtiments déjà normalisés (aucun appel si la liste est vide).
     *
     * @param records bâtiments à enregistrer
     */
    public void saveBatch(List<BuildingRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        buildingRepository.saveBatch(records);
    }

    /**
     * Lit les bâtiments d'un lot pour l'API de restitution.
     *
     * @param lot lot géographique
     * @param millesime millésime facultatif
     * @return lignes de bâtiments
     */
    public List<BuildingRow> findByLot(String lot, String millesime) {
        return buildingRepository.findByLot(lot, millesime);
    }

    /**
     * Indique si des bâtiments sont chargés pour le lot.
     *
     * @param lot lot géographique
     * @return vrai si au moins une ligne existe
     */
    public boolean hasAny(String lot) {
        return buildingRepository.hasAny(lot);
    }

    /**
     * Bâtiment normalisé prêt à être persisté avec sa provenance et ses valeurs brutes.
     *
     * @param source source d'origine (BDNB ou OSM)
     * @param idSource identifiant dans la source
     * @param lot lot géographique
     * @param millesime millésime de chargement
     * @param wkt géométrie WKT en EPSG:4326
     * @param heightM hauteur arbitrée en mètres
     * @param levels nombre de niveaux retenu
     * @param heightSource provenance de la hauteur
     * @param rawBdnbHeight hauteur brute BDNB
     * @param rawBdnbLevels niveaux bruts BDNB
     * @param rawOsmHeight hauteur brute OSM
     * @param rawOsmLevels niveaux bruts OSM
     */
    public record BuildingRecord(String source, String idSource, String lot, String millesime,
            String wkt, BigDecimal heightM, Integer levels,
            com.github.cunvoas.geoservicebati.model.HeightSourceEnum heightSource,
            BigDecimal rawBdnbHeight, Integer rawBdnbLevels,
            BigDecimal rawOsmHeight, Integer rawOsmLevels) {
    }

    /**
     * Découpe une liste en lots bornés pour l'écriture par batch.
     *
     * @param items éléments à découper
     * @param size taille maximale d'un lot
     * @param <T> type des éléments
     * @return liste de sous-listes
     */
    public static <T> List<List<T>> chunks(List<T> items, int size) {
        List<List<T>> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) {
            result.add(new ArrayList<>(items.subList(i, Math.min(items.size(), i + size))));
        }
        return result;
    }
}
