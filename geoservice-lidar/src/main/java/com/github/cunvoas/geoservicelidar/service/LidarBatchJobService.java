package com.github.cunvoas.geoservicelidar.service;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Polygonal;
import org.locationtech.jts.io.WKTReader;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.extern.ClientIgnLidar;
import com.github.cunvoas.geoservicelidar.extern.LidarFetchOutcome;
import com.github.cunvoas.geoservicelidar.model.LidarJob;
import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;
import com.github.cunvoas.geoservicelidar.repo.LidarJobRepository;
import com.github.cunvoas.geoservicelidar.repo.LidarResultRepository;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository.ParkGeometry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * File {@code lidar_job} et batch planifié par parc (patron carre / Copernicus étendu) :
 * idempotence par parc, statut NOT_COVERED jamais rejoué, recyclage IN_PROCESS, reprise IN_ERROR.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LidarBatchJobService {

    private final LidarJobRepository jobRepository;
    private final LidarResultRepository resultRepository;
    private final ReferentielRepository referentielRepository;
    private final ClientIgnLidar clientIgnLidar;
    private final LidarProperties properties;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public boolean isEnabled() {
        return properties.getBatch().isEnabled();
    }

    public boolean hasResult(Long parkAreaId) {
        return parkAreaId != null && resultRepository.existsByParkAreaId(parkAreaId);
    }

    public boolean requestForParc(Long parkAreaId, boolean force) {
        if (!isEnabled() || parkAreaId == null) {
            return false;
        }
        if (!force && hasResult(parkAreaId)) {
            return false;
        }
        return enqueue(parkAreaId, force);
    }

    public int requestForCity(Long cityId, Integer annee, boolean force) {
        if (!isEnabled() || cityId == null) {
            return 0;
        }
        return enqueueAll(referentielRepository.findParkIdsByCity(cityId, annee), force);
    }

    public int requestForCom2co(Long com2coId, Integer annee, boolean force) {
        if (!isEnabled() || com2coId == null) {
            return 0;
        }
        return enqueueAll(referentielRepository.findParkIdsByCom2co(com2coId, annee), force);
    }

    private int enqueueAll(List<Long> parkIds, boolean force) {
        int count = 0;
        for (Long parkId : parkIds) {
            if (enqueue(parkId, force)) {
                count++;
            }
        }
        return count;
    }

    boolean enqueue(Long parkAreaId, boolean force) {
        if (parkAreaId == null) {
            return false;
        }
        Optional<LidarJob> existing = jobRepository.findByParkAreaId(parkAreaId);
        LidarJob job;
        if (existing.isPresent()) {
            job = existing.get();
            if (LidarJobStatusEnum.IN_PROCESS.equals(job.getStatus())) {
                return false;
            }
            if (!force && (LidarJobStatusEnum.TO_PROCESS.equals(job.getStatus())
                    || LidarJobStatusEnum.NOT_COVERED.equals(job.getStatus()))) {
                return false;
            }
            job.setStatus(LidarJobStatusEnum.TO_PROCESS);
            job.setDemand(new Date());
            job.setProcessed(null);
            job.setLastError(null);
            job.setForce(force);
        } else {
            job = new LidarJob();
            job.setParkAreaId(parkAreaId);
            job.setDemand(new Date());
            job.setStatus(LidarJobStatusEnum.TO_PROCESS);
            job.setForce(force);
        }
        jobRepository.save(job);
        return true;
    }

    @Scheduled(fixedDelayString = "${application.lidar.batch.delay-seconds:300}",
            initialDelayString = "${application.lidar.batch.initial-delay-seconds:90}",
            timeUnit = TimeUnit.SECONDS)
    public void processJobs() {
        if (!isEnabled() || !running.compareAndSet(false, true)) {
            return;
        }
        try {
            List<LidarJob> jobs = jobRepository.findByStatusOrderByDemandAsc(
                    LidarJobStatusEnum.TO_PROCESS, Pageable.ofSize(properties.getBatch().getPageSize()));
            for (LidarJob job : jobs) {
                processOne(job);
            }
        } finally {
            running.set(false);
        }
    }

    public void processOne(LidarJob job) {
        job.setStatus(LidarJobStatusEnum.IN_PROCESS);
        job.setProcessed(new Date());
        job.setLastError(null);
        jobRepository.save(job);
        try {
            ParkGeometry park = referentielRepository.findParkGeometry(job.getParkAreaId());
            if (park == null) {
                job.setStatus(LidarJobStatusEnum.IN_ERROR);
                job.setLastError("Zone de parc absente du référentiel");
                return;
            }
            Geometry contour = parsePolygon(park.contourWkt());
            if (!(contour instanceof Polygonal) || contour.isEmpty()) {
                job.setStatus(LidarJobStatusEnum.NOT_COVERED);
                return;
            }
            if (!job.isForce() && hasResult(job.getParkAreaId())) {
                job.setStatus(LidarJobStatusEnum.PROCESSED);
                return;
            }
            LidarFetchOutcome outcome = clientIgnLidar.fetchMnhForPark(job.getParkAreaId(), contour);
            if (!outcome.isCovered()) {
                job.setStatus(LidarJobStatusEnum.NOT_COVERED);
                return;
            }
            resultRepository.save(job.getParkAreaId(), park.parcEtJardinId(), park.inseeCode(),
                    new Date(), outcome.statistics());
            job.setStatus(LidarJobStatusEnum.PROCESSED);
        } catch (Exception e) {
            log.warn("LiDAR en erreur technique pour park_area_id={} : {}", job.getParkAreaId(),
                    e.getMessage());
            job.setStatus(LidarJobStatusEnum.IN_ERROR);
            job.setLastError(truncate(e.getMessage()));
        } finally {
            job.setProcessed(new Date());
            job.setForce(false);
            jobRepository.save(job);
        }
    }

    private static Geometry parsePolygon(String wkt) {
        if (wkt == null || wkt.isBlank()) {
            return null;
        }
        try {
            Geometry geometry = new WKTReader().read(wkt);
            geometry.setSRID(4326);
            return geometry;
        } catch (Exception e) {
            throw new IllegalStateException("Contour de parc illisible : " + e.getMessage(), e);
        }
    }

    @Scheduled(cron = "0 35 */4 * * *")
    public void recycleUndoneJobs() {
        if (!isEnabled()) {
            return;
        }
        Date threshold = hoursAgo(properties.getBatch().getRecycleInProcessHours(), 15);
        List<LidarJob> jobs = jobRepository.findOnStartUnfinishedProcessed(threshold);
        for (LidarJob job : jobs) {
            job.setDemand(new Date());
            job.setStatus(LidarJobStatusEnum.TO_PROCESS);
            jobRepository.save(job);
        }
        if (!jobs.isEmpty()) {
            log.warn("{} jobs lidar bloqués remis en file", jobs.size());
        }
    }

    @Scheduled(cron = "0 30 0 * * *")
    public void recycleErrorJobs() {
        if (!isEnabled()) {
            return;
        }
        Date threshold = hoursAgo(properties.getBatch().getRecycleErrorHours(), 0);
        List<LidarJob> jobs = jobRepository.findOnErrorAndProcessed(threshold);
        for (LidarJob job : jobs) {
            job.setDemand(new Date());
            job.setStatus(LidarJobStatusEnum.TO_PROCESS);
            jobRepository.save(job);
        }
        if (!jobs.isEmpty()) {
            log.warn("{} jobs lidar en erreur remis en file", jobs.size());
        }
    }

    public ProgressStat progress() {
        return new ProgressStat(
                jobRepository.countByStatus(LidarJobStatusEnum.TO_PROCESS),
                jobRepository.countByStatus(LidarJobStatusEnum.IN_PROCESS),
                jobRepository.countByStatus(LidarJobStatusEnum.PROCESSED),
                jobRepository.countByStatus(LidarJobStatusEnum.IN_ERROR),
                jobRepository.countByStatus(LidarJobStatusEnum.NOT_COVERED));
    }

    private static Date hoursAgo(int hours, int minutes) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.HOUR, -hours);
        cal.add(Calendar.MINUTE, -minutes);
        return cal.getTime();
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 500 ? value : value.substring(0, 500);
    }

    public record ProgressStat(long toProcess, long inProcess, long processed, long inError,
            long notCovered) {
    }
}
