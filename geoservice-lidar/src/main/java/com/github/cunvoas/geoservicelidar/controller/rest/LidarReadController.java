package com.github.cunvoas.geoservicelidar.controller.rest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;
import com.github.cunvoas.geoservicelidar.repo.LidarJobRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository.ResultRow;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;

import lombok.RequiredArgsConstructor;

/**
 * API de lecture LiDAR versionnée (LAN) avec état de couverture explicite :
 * COVERED / NOT_COVERED / NOT_COMPUTED, jamais de zéro fictif.
 */
@RestController
@RequestMapping("/api/v1/lidar")
@RequiredArgsConstructor
public class LidarReadController {

    private final LidarResultRepository resultRepository;
    private final LidarJobRepository jobRepository;
    private final ReferentielRepository referentielRepository;

    /**
     * Restitue la mesure LiDAR la plus récente d'un parc et son état de couverture.
     * Sans mesure : {@code NOT_COVERED} si le dernier job est non couvert, {@code NOT_COMPUTED} sinon.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @return 200 avec la couverture et la mesure éventuelle, 400 si identifiant invalide, 404 si parc inconnu
     */
    @GetMapping("/parks/{parkAreaId}")
    public ResponseEntity<ParkLidarResponse> park(@PathVariable Long parkAreaId) {
        if (parkAreaId <= 0) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (!referentielRepository.parkExists(parkAreaId)) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        ResultRow row = resultRepository.findLatestByParkAreaId(parkAreaId);
        if (row != null) {
            return ResponseEntity.ok(new ParkLidarResponse(parkAreaId, "COVERED", true, row));
        }
        boolean notCovered = jobRepository.findByParkAreaId(parkAreaId)
                .map(j -> LidarJobStatusEnum.NOT_COVERED.equals(j.getStatus()))
                .orElse(false);
        return ResponseEntity.ok(new ParkLidarResponse(parkAreaId,
                notCovered ? "NOT_COVERED" : "NOT_COMPUTED", false, null));
    }

    /**
     * Réponse de lecture LiDAR d'un parc.
     *
     * @param parkAreaId identifiant de la zone de parc
     * @param coverage état de couverture ({@code COVERED}, {@code NOT_COVERED}, {@code NOT_COMPUTED})
     * @param covered vrai si une mesure est disponible
     * @param result mesure MNH détaillée, null si non couverte ou non calculée
     */
    public record ParkLidarResponse(Long parkAreaId, String coverage, boolean covered,
            ResultRow result) {
    }
}
