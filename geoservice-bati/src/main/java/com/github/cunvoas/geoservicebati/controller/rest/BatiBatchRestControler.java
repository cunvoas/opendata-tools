package com.github.cunvoas.geoservicebati.controller.rest;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.config.security.TokenManagement;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService;
import com.github.cunvoas.geoservicebati.service.BatiBatchJobService.ProgressStat;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * API REST de gestion des lots du batch bâti, sur le patron /mvc/ajax/jobs/api (carre / NDVI).
 */
@Slf4j
@RestController
@RequestMapping("/mvc/ajax/jobs/api")
@RequiredArgsConstructor
public class BatiBatchRestControler {

    private static final Pattern LOT_PATTERN = Pattern.compile("FR|2[AB]|0[1-9]|[1-9][0-9]|97[1-6]");

    private final BatiProperties properties;
    private final TokenManagement tokenManagement;
    private final BatiBatchJobService batchJobService;
    private final TerritoireRepository territoireRepository;

    /**
     * Dépose une demande de chargement pour un lot et une source.
     * Contrôle le feature flipping, le jeton, la validité du lot, de la source et du millésime,
     * puis l'existence du territoire dans le référentiel en lecture seule.
     *
     * @param req demande de lot (jeton, lot, source, millésime, forçage)
     * @return 202 avec le nombre de jobs mis en file, 400, 401, 403 ou 404 selon le cas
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
        if (req.lot() == null || !LOT_PATTERN.matcher(req.lot()).matches()) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        BatiSourceEnum source;
        try {
            source = BatiSourceEnum.valueOf(req.source() == null ? "" : req.source());
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (req.millesime() != null && !req.millesime().matches("\\d{4}")) {
            return new ResponseEntity<>(HttpStatus.BAD_REQUEST);
        }
        if (!territoireRepository.existsLot(req.lot())) {
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
        boolean queued = batchJobService.requestLot(req.lot(), source, req.millesime(), req.force());
        BatchResponse resp = new BatchResponse(req.lot(), source.name(), queued ? 1 : 0);
        log.info("Demande batch bâti lot={} source={} mise en file={}",
                req.lot(), source, queued ? 1 : 0);
        return new ResponseEntity<>(resp, HttpStatus.ACCEPTED);
    }

    /**
     * Compteurs d'avancement par lot et source.
     *
     * @return statistiques agrégées des jobs
     */
    @GetMapping("/progress")
    @PreAuthorize("hasAuthority('ADMINISTRATOR')")
    public List<ProgressStat> progress() {
        return batchJobService.getProgressStats();
    }

    /**
     * Corps de demande de chargement d'un lot.
     *
     * @param token jeton anti-rejeu signé
     * @param lot lot géographique ({@code FR} ou département)
     * @param source source ({@code BDNB} ou {@code OSM})
     * @param millesime millésime facultatif (4 chiffres)
     * @param force relance forcée
     */
    public record BatchRequest(String token, String lot, String source, String millesime, boolean force) {
    }

    /**
     * Réponse de dépôt de lot.
     *
     * @param lot lot demandé
     * @param source source demandée
     * @param jobsQueued nombre de jobs effectivement mis en file (0 si doublon idempotent)
     */
    public record BatchResponse(String lot, String source, int jobsQueued) {
    }
}
