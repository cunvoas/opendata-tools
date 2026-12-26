package com.github.cunvoas.geoserviceisochrone.model.admin;

import java.util.Date;

import com.github.cunvoas.geoserviceisochrone.model.vegetation.VegetationResultObjectType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Travail de récupération de végétation pour un objet : parc, IRIS ou cadastre.
 *
 * <p>File d'attente persistante : une demande est déposée en statut
 * {@code TO_PROCESS}, puis un traitement planifié par lots consomme la file et
 * stocke la réponse dans {@code vegetation_results}.</p>
 *
 * <p>Le couple {@code (typeObjet, identifiant)} est unique : un seul job par objet.
 * L'identifiant renseigné dépend du type ({@code parcEtJardinId}, {@code irisFid}
 * ou {@code cadastreId}).</p>
 */
@Data
@EqualsAndHashCode(of = {"typeObjet", "parcEtJardinId", "irisFid", "cadastreId"})
@Entity(name = "vegetation_job")
public class VegetationJob {

	/** Identifiant technique de la demande. */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "job_id")
	private Long jobId;

	/** Type d'objet traité. */
	@Enumerated(EnumType.STRING)
	@Column(name = "type_objet", nullable = false, length = 30)
	private VegetationResultObjectType typeObjet;

	/** Identifiant du parc ou jardin ({@code parc_jardin.identifiant}). */
	@Column(name = "parc_et_jardin_id")
	private Long parcEtJardinId;

	/** Identifiant IRIS ({@code iris_shape.fid}). */
	@Column(name = "iris_fid")
	private Integer irisFid;

	/** Code INSEE du cadastre ({@code cadastre.id_insee}). */
	@Column(name = "cadastre_id", length = 5)
	private String cadastreId;

	/** Date de mise en file d'attente. */
	@Column(name = "demand")
	private Date demand = new Date();

	/** Date du dernier traitement. */
	@Column(name = "processed")
	private Date processed;

	/** Statut du traitement. */
	@Column(name = "status")
	private ComputeJobStatusEnum status = ComputeJobStatusEnum.TO_PROCESS;

	/** Relance forcée : ignore la mesure existante. */
	@Column(name = "force")
	private boolean force;
}
