package com.github.cunvoas.geoservicelidar.repo;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.github.cunvoas.geoservicelidar.model.LidarJob;
import com.github.cunvoas.geoservicelidar.model.LidarJobStatusEnum;

/**
 * File d'attente persistante LiDAR, isolée dans le schéma {@code lidar}.
 */
@Repository
public interface LidarJobRepository extends JpaRepository<LidarJob, Long> {

    /**
     * Jobs dans un statut donné, triés par date de demande (FIFO).
     *
     * @param status statut recherché
     * @param page pagination
     * @return jobs à traiter
     */
    List<LidarJob> findByStatusOrderByDemandAsc(LidarJobStatusEnum status, Pageable page);

    /**
     * Recherche le job unique d'un parc (idempotence par {@code park_area_id}).
     *
     * @param parkAreaId identifiant de la zone de parc
     * @return job existant éventuel
     */
    Optional<LidarJob> findByParkAreaId(Long parkAreaId);

    /**
     * Compte les jobs dans un statut donné.
     *
     * @param status statut recherché
     * @return nombre de jobs
     */
    long countByStatus(LidarJobStatusEnum status);

    /**
     * Jobs restés bloqués {@code IN_PROCESS} au-delà du seuil (recyclage).
     *
     * @param processed date limite
     * @return jobs à remettre en file
     */
    @Query(nativeQuery = true,
            value = "SELECT * FROM lidar.lidar_job WHERE status = 'IN_PROCESS' AND processed <= :processed")
    List<LidarJob> findOnStartUnfinishedProcessed(@Param("processed") Date processed);

    /**
     * Jobs en erreur technique {@code IN_ERROR} au-delà du délai de reprise.
     * N'inclut jamais {@code NOT_COVERED}.
     *
     * @param processed date limite
     * @return jobs à rejouer
     */
    @Query(nativeQuery = true,
            value = "SELECT * FROM lidar.lidar_job WHERE status = 'IN_ERROR' AND processed <= :processed")
    List<LidarJob> findOnErrorAndProcessed(@Param("processed") Date processed);
}
