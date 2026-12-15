package com.github.cunvoas.geoservicelidar.extern;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Date;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;

/**
 * Agrégateur zonal en mémoire sur grille BIL 32 bits flottants ({@code image/x-bil;bits=32})
 * retournée par IGN Géoplateforme WMS-R en projection Lambert-93 ({@code EPSG:2154}).
 *
 * <p>Règles appliquées :</p>
 * <ul>
 *   <li>Orientation vérifiée sur {@code data.geopf.fr/wms-r} : little-endian float32,
 *       ligne 0 au nord ({@code maxY}), colonne 0 à l'ouest ({@code minX}).</li>
 *   <li>Exclusion explicite des pixels {@code NoData} ({@code NaN}, infinis, ou
 *       {@code <= -999.0f}, la valeur NoData IGN observée étant {@code -9999.0f}).</li>
 *   <li>Hauteurs négatives résiduelles (bruit LiDAR proche du sol) : valeurs dans
 *       {@code [-1.0 ; 0.0[} bornées à {@code 0.0} m ; valeurs aberrantes
 *       ({@code < -1.0} ou {@code > 150.0} m) exclues.</li>
 *   <li>Filtrage géométrique exact des centres de pixels par {@link PreparedGeometry}
 *       sur le polygone du parc projeté en {@code EPSG:2154}.</li>
 *   <li>Répartition sur 5 tranches de hauteur : {@code < 0,5 m}, {@code 0,5–2 m},
 *       {@code 2–5 m}, {@code 5–15 m}, {@code > 15 m}.</li>
 * </ul>
 */
public final class LidarZonalAggregator {

	/** Seuil en dessous duquel un pixel float32 est considéré NoData IGN (-9999 observé). */
	static final float NODATA_THRESHOLD = -999.0f;
	/** Seuil inférieur de bruit résiduel autour du sol acceptable avant bornage à 0. */
	static final float RESIDUAL_NEGATIVE_FLOOR = -1.0f;
	/** Plafond physique de sécurité (mètres). */
	static final float MAX_PLAUSIBLE_HEIGHT_M = 150.0f;

	private static final GeometryFactory LAMB93_FACTORY = new GeometryFactory(new PrecisionModel(), 2154);

	private LidarZonalAggregator() {
	}

	/**
	 * Spécification d'une requête raster sur l'enveloppe Lambert-93 d'un polygone.
	 *
	 * @param minX est minimal (EPSG:2154)
	 * @param minY nord minimal (EPSG:2154)
	 * @param maxX est maximal (EPSG:2154)
	 * @param maxY nord maximal (EPSG:2154)
	 * @param width largeur de grille en pixels
	 * @param height hauteur de grille en pixels
	 * @param effectiveResolutionM pas effectif maximal en mètres
	 */
	public record GridSpec(
			double minX,
			double minY,
			double maxX,
			double maxY,
			int width,
			int height,
			double effectiveResolutionM) {

		/**
		 * @return BBOX formatée pour WMS 1.3.0 {@code EPSG:2154}
		 */
		public String toBboxParam() {
			return minX + "," + minY + "," + maxX + "," + maxY;
		}
	}

	/**
	 * Calcule la grille raster adaptée à la géométrie Lambert-93 en respectant le plafond de taille.
	 *
	 * @param geometry2154 géométrie du parc en EPSG:2154
	 * @param targetResolutionM résolution cible en mètres (ex. 0,5 m)
	 * @param maxGridSize dimension maximale par axe (inférieure à la limite IGN 5010)
	 * @return spécification de grille WMS-R
	 */
	public static GridSpec computeGridSpec(Geometry geometry2154, double targetResolutionM, int maxGridSize) {
		if (geometry2154 == null || geometry2154.isEmpty()) {
			throw new IllegalArgumentException("La géométrie Lambert-93 est vide");
		}
		double res = targetResolutionM > 0 ? targetResolutionM : 0.5;
		int maxDim = Math.max(1, Math.min(maxGridSize > 0 ? maxGridSize : 2048, 5010));
		Envelope env = geometry2154.getEnvelopeInternal();
		double minX = env.getMinX();
		double maxX = env.getMaxX();
		double minY = env.getMinY();
		double maxY = env.getMaxY();

		double spanX = Math.max(env.getWidth(), res);
		double spanY = Math.max(env.getHeight(), res);
		double step = Math.max(res, Math.max(spanX, spanY) / maxDim);

		int width = Math.max(1, Math.min(maxDim, (int) Math.ceil(spanX / step)));
		int height = Math.max(1, Math.min(maxDim, (int) Math.ceil(spanY / step)));
		double effectiveStep = Math.max(spanX / width, spanY / height);

		// Enveloppe ajustée si géométrie dégénérée (largeur/hauteur nulle)
		double effMaxX = env.getWidth() > 0 ? maxX : minX + spanX;
		double effMaxY = env.getHeight() > 0 ? maxY : minY + spanY;
		return new GridSpec(minX, minY, effMaxX, effMaxY, width, height, effectiveStep);
	}

	/**
	 * Agrège les valeurs BIL 32-bit float sur les pixels contenus dans {@code geometry2154}.
	 *
	 * @param bilBytes flux binaire retourné par WMS-R ({@code width * height * 4} octets)
	 * @param grid spécification de la grille demandée
	 * @param geometry2154 polygone du parc en EPSG:2154
	 * @param missionCode code mission IGN
	 * @param acquisitionStartDate début d'acquisition IGN
	 * @param acquisitionEndDate fin d'acquisition IGN
	 * @param sensor capteur IGN
	 * @return statistiques MNH ou vide si aucun pixel valide n'est dans le polygone
	 */
	public static LidarFetchOutcome aggregate(
			byte[] bilBytes,
			GridSpec grid,
			Geometry geometry2154,
			String missionCode,
			Date acquisitionStartDate,
			Date acquisitionEndDate,
			String sensor) {
		int expectedLength = grid.width() * grid.height() * Float.BYTES;
		if (bilBytes == null || bilBytes.length != expectedLength) {
			throw new IllegalStateException("Taille de grille BIL inattendue : reçu "
					+ (bilBytes == null ? 0 : bilBytes.length) + " octets, attendu " + expectedLength);
		}

		ByteBuffer buffer = ByteBuffer.wrap(bilBytes).order(ByteOrder.LITTLE_ENDIAN);
		PreparedGeometry prepared = PreparedGeometryFactory.prepare(geometry2154);

		double dx = (grid.maxX() - grid.minX()) / grid.width();
		double dy = (grid.maxY() - grid.minY()) / grid.height();

		int count = 0;
		double mean = 0.0;
		double m2 = 0.0;
		double min = Double.POSITIVE_INFINITY;
		double max = Double.NEGATIVE_INFINITY;

		int under05 = 0;
		int b05To2 = 0;
		int b2To5 = 0;
		int b5To15 = 0;
		int above15 = 0;

		for (int row = 0; row < grid.height(); row++) {
			double y = grid.maxY() - (row + 0.5) * dy;
			for (int col = 0; col < grid.width(); col++) {
				float raw = buffer.getFloat((row * grid.width() + col) * Float.BYTES);
				if (!Float.isFinite(raw) || raw <= NODATA_THRESHOLD
						|| raw < RESIDUAL_NEGATIVE_FLOOR || raw > MAX_PLAUSIBLE_HEIGHT_M) {
					continue;
				}
				double x = grid.minX() + (col + 0.5) * dx;
				Point center = LAMB93_FACTORY.createPoint(new Coordinate(x, y));
				if (!prepared.covers(center)) {
					continue;
				}

				// D03.1 : bornage à 0 m des hauteurs négatives résiduelles [-1.0 ; 0[
				double h = raw < 0.0f ? 0.0 : raw;

				count++;
				double delta = h - mean;
				mean += delta / count;
				double delta2 = h - mean;
				m2 += delta * delta2;

				if (h < min) {
					min = h;
				}
				if (h > max) {
					max = h;
				}

				if (h < 0.5) {
					under05++;
				} else if (h < 2.0) {
					b05To2++;
				} else if (h < 5.0) {
					b2To5++;
				} else if (h < 15.0) {
					b5To15++;
				} else {
					above15++;
				}
			}
		}

		if (count == 0) {
			return LidarFetchOutcome.notCovered();
		}

		double stddev = Math.sqrt(m2 / count);
		LidarMnhStatistics stats = new LidarMnhStatistics(
				scale2(mean),
				scale2(min),
				scale2(max),
				scale2(stddev),
				count,
				percent(under05, count),
				percent(b05To2, count),
				percent(b2To5, count),
				percent(b5To15, count),
				percent(above15, count),
				missionCode,
				acquisitionStartDate,
				acquisitionEndDate,
				sensor,
				scale2(grid.effectiveResolutionM()),
				false);
		return LidarFetchOutcome.covered(stats);
	}

	private static BigDecimal scale2(double value) {
		return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
	}

	private static BigDecimal percent(int bucketCount, int total) {
		return BigDecimal.valueOf((bucketCount * 100.0) / total).setScale(2, RoundingMode.HALF_UP);
	}
}
