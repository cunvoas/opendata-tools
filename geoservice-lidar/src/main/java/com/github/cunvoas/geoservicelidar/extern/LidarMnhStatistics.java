package com.github.cunvoas.geoservicelidar.extern;

import java.math.BigDecimal;
import java.util.Date;

/**
 * Statistiques LiDAR MNH (Modèle Numérique de Hauteur) et répartition sur les
 * 5 tranches de hauteur agrégées sur le polygone réel d'un parc.
 *
 * @param mnhMean hauteur moyenne au-dessus du sol (m)
 * @param mnhMin hauteur minimale (m)
 * @param mnhMax hauteur maximale (m)
 * @param mnhStddev écart-type des hauteurs (m)
 * @param sampleCount nombre de pixels valides (hors NoData) dans le polygone
 * @param pctUnder05 pourcentage de pixels &lt; 0,5 m (sol / herbacé)
 * @param pct05To2 pourcentage de pixels dans [0,5 ; 2[ m (arbustif bas)
 * @param pct2To5 pourcentage de pixels dans [2 ; 5[ m (arbustif haut / jeune arbre)
 * @param pct5To15 pourcentage de pixels dans [5 ; 15[ m (strate arborée)
 * @param pctAbove15 pourcentage de pixels &ge; 15 m (grands arbres)
 * @param missionCode code mission IGN LiDAR HD
 * @param acquisitionStartDate date de début d'acquisition du vol
 * @param acquisitionEndDate date de fin d'acquisition du vol
 * @param sensor référence capteur déclarée par l'IGN
 * @param resolutionM pas d'échantillonnage effectif en mètres
 * @param buildingMasked indique si les hauteurs de bâti ont été masquées (false par défaut)
 */
public record LidarMnhStatistics(
		BigDecimal mnhMean,
		BigDecimal mnhMin,
		BigDecimal mnhMax,
		BigDecimal mnhStddev,
		int sampleCount,
		BigDecimal pctUnder05,
		BigDecimal pct05To2,
		BigDecimal pct2To5,
		BigDecimal pct5To15,
		BigDecimal pctAbove15,
		String missionCode,
		Date acquisitionStartDate,
		Date acquisitionEndDate,
		String sensor,
		BigDecimal resolutionM,
		boolean buildingMasked) {
}
