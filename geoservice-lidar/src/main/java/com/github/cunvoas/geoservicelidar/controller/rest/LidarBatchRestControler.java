package com.github.cunvoas.geoservicelidar.controller.rest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.config.security.TokenManagement;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService;
import com.github.cunvoas.geoservicelidar.service.LidarBatchJobService.ProgressStat;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * API REST de gestion du batch LiDAR par périmètre (parc, ville, EPCI),
 * sur le patron /mvc/ajax/jobs/api (carre / NDVI).
 */
@Slf4j
@RestController
@RequestMapping("/mvc/ajax/jobs/api")
@RequiredArgsConstructor
public class LidarBatchRestControler {

    private final LidarProperties properties;
    private final TokenManagement tokenManagement;
    private final LidarBatchJobService batchJobService;
    private final ReferentielRepository referentielRepository;

    /**
     * Dépose une demande de calcul LiDAR pour un périmètre unique (parc, ville ou EPCI).
     * Contrôle le feature flipping, le jeton, l'unicité du périmètre et son existence dans
     * le référentiel isochrone lu en lecture seule.
     *
     * @param req demande (jeton, périmètre, année facultative, forçage)
     * @return 202 avec le nombre de parcs mis en file, 400, 401, 403 ou 404 selon le cas
     */
    @PostMapping("/request")
    @PreAuthorize("hasAuthority('ADMINISTRATOR')")
    public ResponseEntity<BatchResponse> request(@RequestBody BatchRequest req) {
        if (!properties.getBatch().isEnabled()) {
            return new ResponseEntity<>(HttpStatus.FORBIDDEN);
        }
        if (req == null || !tokenManagement.isTokenValid(req.token())) {
            return new ResponseEntity<>(HttpStatus.UNAUTHORIZED);
        }
        int scopes = (req.parkId() != null ? 1 : 0)
                + (req.cityId() != null ? 1 : 0)
                + (req.com2coId() != null ? 1 : 0);
        if (scopes != 1) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        int queued;
        if (req.parkId() != null) {
            if (req.parkId() <= 0) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
            if (!referentielRepository.parkExists(req.parkId())) {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
            queued = batchJobService.requestForParc(req.parkId(), req.force()) ? 1 : 0;
        } else if (req.cityId() != null) {
            if (req.cityId() <= 0) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
            if (!referentielRepository.cityExists(req.cityId())) {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
            queued = batchJobService.requestForCity(req.cityId(), req.annee(), req.force());
        } else {
            if (req.com2coId() <= 0) {
                return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
            }
            if (!referentielRepository.epciExists(req.com2coId())) {
                return new ResponseEntity<>(HttpStatus.NOT_FOUND);
            }
            queued = batchJobService.requestForCom2co(req.com2coId(), req.annee(), req.force());
        }
        log.info("Demande batch lidar parkId={} cityId={} com2coId={} : {} parc(s) mis en file",
                req.parkId(), req.cityId(), req.com2coId(), queued);
        return new ResponseEntity<>(new BatchResponse(queued), HttpStatus.ACCEPTED);
    }

    /**
     * Compteurs d'avancement du batch LiDAR.
     *
     * @return compteurs par statut (dont non couverts)
     */
    @GetMapping("/progress")
    @PreAuthorize("hasAuthority('ADMINISTRATOR')")
    public ProgressStat progress() {
        return batchJobService.progress();
    }

    /**
     * Corps de demande de calcul LiDAR (un seul périmètre parmi parc, ville, EPCI).
     *
     * @param token jeton anti-rejeu signé
     * @param parkId identifiant de la zone de parc
     * @param cityId identifiant de ville
     * @param com2coId identifiant d'EPCI
     * @param annee année de référence facultative
     * @param force relance forcée
     */
    public record BatchRequest(String token, Long parkId, Long cityId, Long com2coId, Integer annee,
            boolean force) {
    }

    /**
     * Réponse de dépôt de batch.
     *
     * @param parksQueued nombre de parcs effectivement mis en file
     */
    public record BatchResponse(int parksQueued) {
    }
}
