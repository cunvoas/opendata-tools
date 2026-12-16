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

    /** Identifiant technique de la demande. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "job_id")
    private Long jobId;

    /** Lot géographique : {@code FR} ou code département. */
    @Column(name = "lot", nullable = false, length = 8)
    private String lot;

    /** Source à charger : {@code BDNB} ou {@code OSM}. */
    @Column(name = "source", nullable = false, length = 16)
    private String source;

    /** Millésime de données demandé (année), facultatif. */
    @Column(name = "millesime", length = 16)
    private String millesime;

    /** Date de mise en file d'attente. */
    @Column(name = "demand", nullable = false)
    private Date demand = new Date();

    /** Date du dernier traitement effectif. */
    @Column(name = "processed")
    private Date processed;

    /** Statut courant dans la file. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private BatiJobStatusEnum status = BatiJobStatusEnum.TO_PROCESS;

    /** Relance forcée : remet en file même si déjà en attente ou non couvert. */
    @Column(name = "force", nullable = false)
    private boolean force;

    /** Message d'erreur technique tronqué (500 caractères). */
    @Column(name = "last_error", length = 500)
    private String lastError;
}
