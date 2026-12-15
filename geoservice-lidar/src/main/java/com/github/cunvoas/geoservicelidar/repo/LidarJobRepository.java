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

    List<LidarJob> findByStatusOrderByDemandAsc(LidarJobStatusEnum status, Pageable page);

    Optional<LidarJob> findByParkAreaId(Long parkAreaId);

    long countByStatus(LidarJobStatusEnum status);

    @Query(nativeQuery = true,
            value = "SELECT * FROM lidar.lidar_job WHERE status = 'IN_PROCESS' AND processed <= :processed")
    List<LidarJob> findOnStartUnfinishedProcessed(@Param("processed") Date processed);

    @Query(nativeQuery = true,
            value = "SELECT * FROM lidar.lidar_job WHERE status = 'IN_ERROR' AND processed <= :processed")
    List<LidarJob> findOnErrorAndProcessed(@Param("processed") Date processed);
}
