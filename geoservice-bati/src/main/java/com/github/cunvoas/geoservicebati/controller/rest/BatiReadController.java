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

    private static BuildingView toView(BuildingRow row) {
        return new BuildingView(row.id(), row.source(), row.idSource(), row.millesime(),
                row.heightM(), row.levels(), row.heightSource(),
                row.importedAt() == null ? null : row.importedAt().toInstant().toString());
    }

    public record ReadResponse(String lot, String millesime, boolean loaded, int count,
            List<BuildingView> buildings) {
    }

    public record BuildingView(Long id, String source, String idSource, String millesime,
            BigDecimal heightM, Integer levels, String heightSource, String importedAt) {
    }
}
