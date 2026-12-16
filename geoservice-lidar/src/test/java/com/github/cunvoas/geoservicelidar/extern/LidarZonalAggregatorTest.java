package com.github.cunvoas.geoservicelidar.extern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.WKTReader;

import com.github.cunvoas.geoservicelidar.extern.LidarZonalAggregator.GridSpec;

/**
 * Tests de l'agrégation zonale BIL : NoData, négatifs résiduels, tranches et plafond de grille.
 */
class LidarZonalAggregatorTest {

    /**
     * Les pixels valides sont agrégés, NoData exclu et négatifs résiduels bornés à 0 m.
     */
    @Test
    void aggregatesValidPixelsAndExcludesNoDataAndBoundsNegatives() throws Exception {
        GridSpec grid = new GridSpec(0, 0, 2, 2, 2, 2, 1.0);
        float[] values = { -0.5f, 1.0f, 6.0f, Float.NaN };
        ByteBuffer buffer = ByteBuffer.allocate(4 * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : values) {
            buffer.putFloat(v);
        }
        Geometry polygon = new WKTReader().read("POLYGON((0 0, 2 0, 2 2, 0 2, 0 0))");
        polygon.setSRID(2154);

        LidarFetchOutcome outcome = LidarZonalAggregator.aggregate(
                buffer.array(), grid, polygon, "M1", null, null, "CAP");

        assertTrue(outcome.isCovered());
        LidarMnhStatistics s = outcome.statistics();
        assertEquals(3, s.sampleCount());
        assertEquals(new BigDecimal("2.33"), s.mnhMean());
        assertEquals(new BigDecimal("0.00"), s.mnhMin());
        assertEquals(new BigDecimal("6.00"), s.mnhMax());
        assertEquals(new BigDecimal("33.33"), s.pctUnder05());
        assertEquals(new BigDecimal("33.33"), s.pct05To2());
        assertEquals(new BigDecimal("33.33"), s.pct5To15());
        assertFalse(s.buildingMasked());
    }

    /**
     * Une grille sans pixel valide retourne NOT_COVERED.
     */
    @Test
    void returnsNotCoveredWhenNoValidPixel() throws Exception {
        GridSpec grid = new GridSpec(0, 0, 1, 1, 1, 1, 1.0);
        ByteBuffer buffer = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putFloat(-9999.0f);
        Geometry polygon = new WKTReader().read("POLYGON((0 0, 1 0, 1 1, 0 1, 0 0))");
        polygon.setSRID(2154);

        LidarFetchOutcome outcome = LidarZonalAggregator.aggregate(
                buffer.array(), grid, polygon, null, null, null, null);

        assertFalse(outcome.isCovered());
    }

    /**
     * La grille générée respecte la dimension maximale demandée.
     */
    @Test
    void gridSpecCapsDimension() throws Exception {
        Geometry polygon = new WKTReader().read("POLYGON((0 0, 1000 0, 1000 1000, 0 1000, 0 0))");
        GridSpec grid = LidarZonalAggregator.computeGridSpec(polygon, 0.5, 100);
        assertTrue(grid.width() <= 100 && grid.height() <= 100);
    }
}
