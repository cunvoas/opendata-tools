package com.github.cunvoas.geoservicelidar.extern;

import java.util.Optional;

/**
 * Résultat d'une requête d'acquisition LiDAR MNH auprès d'IGN Géoplateforme.
 *
 * <p>Distingue explicitement la disponibilité de la mesure ({@link Status#COVERED})
 * de l'absence de dalles LiDAR HD publiées sur le territoire ({@link Status#NOT_COVERED}).</p>
 *
 * @param status statut de couverture constaté
 * @param statistics statistiques MNH lorsque {@code status == COVERED}
 */
public record LidarFetchOutcome(Status status, LidarMnhStatistics statistics) {

	/** État de couverture retourné par le client IGN. */
	public enum Status {
		/** Territoire couvert et statistiques MNH disponibles. */
		COVERED,
		/** Aucune dalle publiée pour le parc ou aucun pixel valide dans le polygone. */
		NOT_COVERED
	}

	/**
	 * @param statistics statistiques calculées
	 * @return issue couverte
	 */
	public static LidarFetchOutcome covered(LidarMnhStatistics statistics) {
		return new LidarFetchOutcome(Status.COVERED, statistics);
	}

	/**
	 * @return issue non couverte
	 */
	public static LidarFetchOutcome notCovered() {
		return new LidarFetchOutcome(Status.NOT_COVERED, null);
	}

	/**
	 * @return vrai si des statistiques MNH ont été extraites
	 */
	public boolean isCovered() {
		return status == Status.COVERED && statistics != null;
	}

	/**
	 * @return statistiques optionnelles
	 */
	public Optional<LidarMnhStatistics> asOptional() {
		return Optional.ofNullable(statistics);
	}
}
