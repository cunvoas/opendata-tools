package com.github.cunvoas.geoservicelidar.model;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;

/**
 * Travail d'acquisition LiDAR MNH pour un parc ({@code public.park_area.id}).
 */
@Data
@Entity(name = "lidar_job")
@Table(name = "lidar_job", schema = "lidar",
        indexes = @Index(name = "idx_lidar_job_status_demand", columnList = "status, demand"),
        uniqueConstraints = @UniqueConstraint(name = "uq_lidar_job_park_area", columnNames = {"park_area_id"}))
public class LidarJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "job_id")
    private Long jobId;

    @Column(name = "park_area_id", nullable = false)
    private Long parkAreaId;

    @Column(name = "demand", nullable = false)
    private Date demand = new Date();

    @Column(name = "processed")
    private Date processed;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private LidarJobStatusEnum status = LidarJobStatusEnum.TO_PROCESS;

    @Column(name = "force", nullable = false)
    private boolean force;

    @Column(name = "last_error", length = 500)
    private String lastError;
}
