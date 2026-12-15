package com.github.cunvoas.geoservicebati.model;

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
 * Demande de chargement par lot (lot = FR ou code département) et source (BDNB ou OSM).
 */
@Data
@Entity(name = "bati_job")
@Table(name = "bati_job", schema = "bati",
        indexes = @Index(name = "idx_bati_job_status_demand", columnList = "status, demand"),
        uniqueConstraints = @UniqueConstraint(name = "uq_bati_job_lot_source", columnNames = {"lot", "source"}))
public class BatiJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "job_id")
    private Long jobId;

    @Column(name = "lot", nullable = false, length = 8)
    private String lot;

    @Column(name = "source", nullable = false, length = 16)
    private String source;

    @Column(name = "millesime", length = 16)
    private String millesime;

    @Column(name = "demand", nullable = false)
    private Date demand = new Date();

    @Column(name = "processed")
    private Date processed;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private BatiJobStatusEnum status = BatiJobStatusEnum.TO_PROCESS;

    @Column(name = "force", nullable = false)
    private boolean force;

    @Column(name = "last_error", length = 500)
    private String lastError;
}
