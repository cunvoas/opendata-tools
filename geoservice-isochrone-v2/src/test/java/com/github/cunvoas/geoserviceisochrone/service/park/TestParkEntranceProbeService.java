package com.github.cunvoas.geoserviceisochrone.service.park;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;

import com.github.cunvoas.geoserviceisochrone.extern.osm.OsmNearbyData;
import com.github.cunvoas.geoserviceisochrone.extern.osm.OsmWay;
import com.github.cunvoas.geoserviceisochrone.extern.osm.OverpassNearbyParser;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate.Confidence;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate.Source;

import tools.jackson.databind.ObjectMapper;

class TestParkEntranceProbeService {

	private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);
	private final ParkEntranceProbeService service = new ParkEntranceProbeService(null);

	@Test
	void lannion_sainte_anne_detects_gate_and_path_crossings() throws Exception {
		OverpassNearbyParser parser = new OverpassNearbyParser(new ObjectMapper());
		OsmNearbyData data;
		try (InputStream in = getClass().getResourceAsStream("/overpass/lannion-probe.json")) {
			data = parser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}

		OsmWay park = data.ways().stream()
				.filter(w -> w.id() == 67823234L)
				.findFirst()
				.orElseThrow();
		Polygon contour = FACTORY.createPolygon(park.geometry().getCoordinates());

		List<ParkEntranceCandidate> candidates = service.probe(contour, data);

		assertFalse(candidates.isEmpty());
		assertTrue(candidates.stream().anyMatch(c -> c.source() == Source.OSM_GATE
				&& "node/818869164".equals(c.osmRef()) && c.confidence() == Confidence.HIGH));
		assertTrue(candidates.stream().anyMatch(c -> c.source() == Source.OSM_PATH_CROSSING
				&& c.confidence() == Confidence.HIGH));
		assertTrue(candidates.stream().noneMatch(c -> c.confidence() == Confidence.LOW));
	}

	@Test
	void low_confidence_candidate_uses_contour_point_near_public_path() {
		Polygon park = parkSquare();
		OsmWay nearbyPath = new OsmWay(999L, pathAlongEastSide(), Map.of("highway", "footway"));

		List<ParkEntranceCandidate> candidates = service.probe(park, new OsmNearbyData(List.of(nearbyPath), List.of()));

		assertFalse(candidates.isEmpty());
		assertTrue(candidates.size() <= 5);
		assertTrue(candidates.stream().allMatch(c -> c.confidence() == Confidence.LOW));
		assertTrue(candidates.stream().allMatch(c -> c.source() == Source.SHAPE_SAMPLE_NEAR_PATH));
		assertTrue(candidates.stream().allMatch(c -> c.distanceMeters() >= 1d && c.distanceMeters() <= 20d));
		assertTrue(candidates.stream().allMatch(c -> Math.abs(c.point().getX() - (-3.4590)) < 1e-6));
	}

	@Test
	void private_path_is_ignored() {
		Polygon park = parkSquare();
		OsmWay privatePath = new OsmWay(1000L, pathAlongEastSide(),
				Map.of("highway", "footway", "access", "private"));

		List<ParkEntranceCandidate> candidates = service.probe(park, new OsmNearbyData(List.of(privatePath), List.of()));

		assertTrue(candidates.isEmpty());
	}

	private static Polygon parkSquare() {
		return FACTORY.createPolygon(new Coordinate[] {
				new Coordinate(-3.4600, 48.7300),
				new Coordinate(-3.4590, 48.7300),
				new Coordinate(-3.4590, 48.7308),
				new Coordinate(-3.4600, 48.7308),
				new Coordinate(-3.4600, 48.7300)
		});
	}

	private static LineString pathAlongEastSide() {
		return FACTORY.createLineString(new Coordinate[] {
				new Coordinate(-3.45885, 48.7299),
				new Coordinate(-3.45885, 48.7309)
		});
	}
}
