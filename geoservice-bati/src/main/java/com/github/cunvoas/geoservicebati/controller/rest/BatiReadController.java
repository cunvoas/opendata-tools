package com.github.cunvoas.geoservicebati.controller.rest;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository.BuildingRow;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiImportService;

import lombok.RequiredArgsConstructor;

/**
 * API de lecture des hauteurs versionnée (LAN, sans exposition publique).
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BatiReadController {

    private static final Pattern LOT_PATTERN = Pattern.compile("FR|2[AB]|0[1-9]|[1-9][0-9]|97[1-6]");

    private final BatiImportService importService;
    private final TerritoireRepository territoireRepository;

    /**
     * Bâtiments d'un lot avec hauteur, niveaux, source et horodatage.
     * Distingue un lot non chargé ({@code loaded=false}) d'un lot chargé sans hauteur.
     *
     * @param lot lot géographique (obligatoire)
     * @param millesime millésime facultatif (4 chiffres)
     * @return 200 avec les bâtiments, 400 si paramètre invalide, 404 si lot inconnu
     */
    @GetMapping("/buildings")
    public ResponseEntity<ReadResponse> buildings(
            @RequestParam(required = false) String lot,
            @RequestParam(required = false) String millesime) {
        if (lot == null || !LOT_PATTERN.matcher(lot).matches()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (millesime != null && !millesime.matches("\\d{4}")) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (!territoireRepository.existsLot(lot)) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        boolean loaded = importService.hasAny(lot);
        if (!loaded) {
            return ResponseEntity.ok(new ReadResponse(lot, millesime, false, 0, List.of()));
        }
        List<BuildingView> views = importService.findByLot(lot, millesime).stream()
                .map(BatiReadController::toView)
                .toList();
        return ResponseEntity.ok(new ReadResponse(lot, millesime, true, views.size(), views));
    }

    /**
     * Convertit une ligne SQL de bâtiment en vue API.
     *
     * @param row ligne de bâti
     * @return vue sérialisable
     */
    private static BuildingView toView(BuildingRow row) {
        return new BuildingView(row.id(), row.source(), row.idSource(), row.millesime(),
                row.heightM(), row.levels(), row.heightSource(),
                row.importedAt() == null ? null : row.importedAt().toInstant().toString());
    }

    /**
     * Réponse de lecture des bâtiments d'un lot.
     *
     * @param lot lot demandé
     * @param millesime millésime demandé (facultatif)
     * @param loaded vrai si au moins un bâtiment est chargé pour le lot
     * @param count nombre de bâtiments retournés
     * @param buildings liste des bâtiments
     */
    public record ReadResponse(String lot, String millesime, boolean loaded, int count,
            List<BuildingView> buildings) {
    }

    /**
     * Vue d'un bâtiment avec sa hauteur et sa provenance.
     *
     * @param id identifiant technique
     * @param source source d'origine
     * @param idSource identifiant dans la source
     * @param millesime millésime de chargement
     * @param heightM hauteur arbitrée (nullable)
     * @param levels nombre de niveaux (nullable)
     * @param heightSource provenance de la hauteur
     * @param importedAt date d'import ISO-8601
     */
    public record BuildingView(Long id, String source, String idSource, String millesime,
            BigDecimal heightM, Integer levels, String heightSource, String importedAt) {
    }
}
