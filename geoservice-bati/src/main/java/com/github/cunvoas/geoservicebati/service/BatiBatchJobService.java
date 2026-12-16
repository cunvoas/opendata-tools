package com.github.cunvoas.geoservicebati.service;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.model.BatiJob;
import com.github.cunvoas.geoservicebati.model.BatiJobStatusEnum;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.repo.BatiJobRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * File {@code bati_job} et batch planifié : idempotence (lot + source), statuts
 * TO_PROCESS → IN_PROCESS → PROCESSED/IN_ERROR, recyclage des jobs bloqués et reprise des erreurs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BatiBatchJobService {

    private final BatiJobRepository jobRepository;
    private final BatiProperties properties;
    private final BdnbImportService bdnbImportService;
    private final OsmAcquisitionService osmAcquisitionService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    /**
     * Indique si le batch est activé par feature flipping.
     *
     * @return vrai si le batch peut consommer la file
     */
    public boolean isEnabled() {
        return properties.getBatch().isEnabled();
    }

    /**
     * Dépose un job (lot + source), idempotent sans doublon en file.
     *
     * @param lot lot géographique
     * @param source source à charger
     * @param millesime millésime facultatif
     * @param force relance forcée
     * @return vrai si un job a été créé ou remis en file
     */
    public boolean requestLot(String lot, BatiSourceEnum source, String millesime, boolean force) {
        if (!isEnabled()) {
            return false;
        }
        Optional<BatiJob> existing = jobRepository.findByLotAndSource(lot, source.name());
        BatiJob job;
        if (existing.isPresent()) {
            job = existing.get();
            if (BatiJobStatusEnum.IN_PROCESS.equals(job.getStatus())) {
                return false;
            }
            if (!force && BatiJobStatusEnum.TO_PROCESS.equals(job.getStatus())) {
                return false;
            }
            job.setStatus(BatiJobStatusEnum.TO_PROCESS);
            job.setDemand(new Date());
            job.setProcessed(null);
            job.setLastError(null);
            job.setForce(force);
            if (millesime != null) {
                job.setMillesime(millesime);
            }
        } else {
            job = new BatiJob();
            job.setLot(lot);
            job.setSource(source.name());
            job.setMillesime(millesime);
            job.setForce(force);
        }
        jobRepository.save(job);
        return true;
    }

    /**
     * Consomme la file par un lot borné à chaque cycle planifié.
     * Ne fait rien si le flipping est désactivé ou si un cycle est déjà en cours.
     */
    @Scheduled(fixedDelayString = "${application.bati.batch.delay-seconds:300}",
            initialDelayString = "${application.bati.batch.initial-delay-seconds:60}",
            timeUnit = TimeUnit.SECONDS)
    public void processJobs() {
        if (!isEnabled() || !running.compareAndSet(false, true)) {
            return;
        }
        try {
            // shortcut: un seul lot par cycle (scheduler mono-thread),
            // augmenter si un TaskScheduler dédié est ajouté.
            List<BatiJob> jobs = jobRepository.findByStatusOrderByDemandAsc(
                    BatiJobStatusEnum.TO_PROCESS, Pageable.ofSize(properties.getBatch().getPageSize()));
            for (BatiJob job : jobs) {
                processOne(job);
            }
        } finally {
            running.set(false);
        }
    }

    /**
     * Traite un job : marque {@code IN_PROCESS}, exécute le chargement de la source,
     * puis passe {@code PROCESSED} ou {@code IN_ERROR} avec message d'erreur.
     *
     * @param job job à traiter
     */
    public void processOne(BatiJob job) {
        job.setStatus(BatiJobStatusEnum.IN_PROCESS);
        job.setProcessed(new Date());
        job.setLastError(null);
        jobRepository.save(job);
        try {
            if (BatiSourceEnum.BDNB.name().equals(job.getSource())) {
                bdnbImportService.importLot(job.getLot(), job.getMillesime());
            } else if (BatiSourceEnum.OSM.name().equals(job.getSource())) {
                osmAcquisitionService.acquireLot(job.getJobId(), job.getLot(), job.getMillesime());
            } else {
                throw new IllegalStateException("Source inconnue : " + job.getSource());
            }
            job.setStatus(BatiJobStatusEnum.PROCESSED);
        } catch (Exception e) {
            log.warn("Job bati {} ({} {}) en erreur : {}", job.getJobId(), job.getLot(),
                    job.getSource(), e.getMessage());
            job.setStatus(BatiJobStatusEnum.IN_ERROR);
            job.setLastError(truncate(e.getMessage()));
        } finally {
            job.setProcessed(new Date());
            job.setForce(false);
            jobRepository.save(job);
        }
    }

    /**
     * Recycle en {@code TO_PROCESS} les jobs bloqués {@code IN_PROCESS} au-delà du seuil configuré.
     */
    @Scheduled(cron = "0 25 */4 * * *")
    public void recycleUndoneJobs() {
        Date oldDate = hoursAgo(properties.getBatch().getRecycleInProcessHours(), 15);
        List<BatiJob> jobs = jobRepository.findOnStartUnfinishedProcessed(oldDate);
        for (BatiJob job : jobs) {
            job.setDemand(new Date());
            job.setStatus(BatiJobStatusEnum.TO_PROCESS);
            jobRepository.save(job);
        }
        if (!jobs.isEmpty()) {
            log.warn("{} jobs bâti bloqués remis en file", jobs.size());
        }
    }

    /**
     * Rejoue quotidiennement les jobs en erreur technique ({@code IN_ERROR}) depuis plus du délai configuré.
     */
    @Scheduled(cron = "0 20 0 * * *")
    public void recycleErrorJobs() {
        Date oldDate = hoursAgo(properties.getBatch().getRecycleErrorHours(), 0);
        List<BatiJob> jobs = jobRepository.findOnErrorAndProcessed(oldDate);
        for (BatiJob job : jobs) {
            job.setDemand(new Date());
            job.setStatus(BatiJobStatusEnum.TO_PROCESS);
            jobRepository.save(job);
        }
        if (!jobs.isEmpty()) {
            log.warn("{} jobs bâti en erreur remis en file", jobs.size());
        }
    }

    /**
     * Agrège les compteurs d'avancement par lot et source pour l'API et l'écran de suivi.
     *
     * @return statistiques d'avancement
     */
    public List<ProgressStat> getProgressStats() {
        List<ProgressStat> stats = new ArrayList<>();
        for (Object[] row : jobRepository.getProgressStats()) {
            stats.add(new ProgressStat(
                    (String) row[0],
                    (String) row[1],
                    ((Number) row[2]).longValue(),
                    ((Number) row[3]).longValue(),
                    ((Number) row[4]).longValue(),
                    ((Number) row[5]).longValue()));
        }
        return stats;
    }

    /**
     * Compte les jobs dans un statut donné.
     *
     * @param status statut recherché
     * @return nombre de jobs
     */
    public long countByStatus(BatiJobStatusEnum status) {
        return jobRepository.countByStatus(status);
    }

    /**
     * Calcule une date située dans le passé (heures et minutes retranchées).
     *
     * @param hours heures à retrancher
     * @param minutes minutes à retrancher
     * @return date calculée
     */
    private static Date hoursAgo(int hours, int minutes) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.HOUR, -hours);
        cal.add(Calendar.MINUTE, -minutes);
        return cal.getTime();
    }

    /**
     * Tronque un message d'erreur à 500 caractères pour la colonne {@code last_error}.
     *
     * @param value message brut
     * @return message tronqué
     */
    private static String truncate(String value) {
        return value == null || value.length() <= 500 ? value : value.substring(0, 500);
    }

    /**
     * Compteurs d'avancement d'un couple lot + source.
     *
     * @param lot lot géographique
     * @param source source
     * @param toProcess jobs en attente
     * @param inProcess jobs en cours
     * @param processed jobs traités
     * @param inError jobs en erreur
     */
    public record ProgressStat(String lot, String source, long toProcess, long inProcess,
            long processed, long inError) {
    }
}
