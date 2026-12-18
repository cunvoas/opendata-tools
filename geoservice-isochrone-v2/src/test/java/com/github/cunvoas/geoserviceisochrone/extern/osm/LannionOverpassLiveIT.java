package com.github.cunvoas.geoserviceisochrone.extern.osm;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.web.client.RestClient;

import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate;
import com.github.cunvoas.geoserviceisochrone.service.park.ParkEntranceProbeService;

import tools.jackson.databind.ObjectMapper;

/**
 * Test réel Overpass sur Lannion, lancé uniquement avec OSM_LIVE_TEST=true.
 */
@EnabledIfEnvironmentVariable(named = "OSM_LIVE_TEST", matches = "true")
class LannionOverpassLiveIT {

	private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

	@Test
	void lannion_sainte_anne_probe_returns_candidates() throws Exception {
		OverpassNearbyParser parser = new OverpassNearbyParser(new ObjectMapper());
		OsmNearbyData fixture;
		try (InputStream in = getClass().getResourceAsStream("/overpass/lannion-probe.json")) {
			fixture = parser.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		OsmWay park = fixture.ways().stream()
				.filter(w -> w.id() == 67823234L)
				.findFirst()
				.orElseThrow();
		Polygon contour = FACTORY.createPolygon(park.geometry().getCoordinates());

		OverpassNearbyClient client = new OverpassNearbyClient(RestClient.builder(), parser,
				"https://overpass-api.de/api/interpreter", 25, "opendata-tools-osm-live-test/1.0");
		ParkEntranceProbeService service = new ParkEntranceProbeService(client);
		List<ParkEntranceCandidate> candidates = service.probe(contour);

		assertFalse(candidates.isEmpty());
	}
}
