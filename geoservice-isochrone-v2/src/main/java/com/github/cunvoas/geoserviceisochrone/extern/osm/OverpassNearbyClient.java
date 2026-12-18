package com.github.cunvoas.geoserviceisochrone.extern.osm;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Client Overpass borné : récupère les chemins et portails OSM autour d'un parc.
 */
@Component
public class OverpassNearbyClient {

	private final RestClient restClient;
	private final OverpassNearbyParser parser;
	private final String url;
	private final int timeoutSeconds;
	private final String userAgent;

	public OverpassNearbyClient(RestClient.Builder restClientBuilder,
			OverpassNearbyParser parser,
			@Value("${overpass.api.url:https://overpass-api.de/api/interpreter}") String url,
			@Value("${overpass.api.timeout-seconds:25}") int timeoutSeconds,
			@Value("${overpass.api.user-agent:opendata-tools-osm-probe/1.0}") String userAgent) {
		this.restClient = restClientBuilder.build();
		this.parser = parser;
		this.url = url;
		this.timeoutSeconds = timeoutSeconds;
		this.userAgent = userAgent;
	}

	/**
	 * Requête Overpass sur la bbox du contour élargie de {@code bufferMeters}.
	 */
	public OsmNearbyData fetchNearby(Geometry contour, int bufferMeters) {
		if (contour == null || contour.isEmpty()) {
			throw new IllegalArgumentException("Contour vide");
		}
		if (bufferMeters < 0) {
			throw new IllegalArgumentException("Buffer négatif");
		}

		Envelope env = contour.getEnvelopeInternal();
		double lat = env.centre().y;
		double deltaLat = bufferMeters / 111_320d;
		double deltaLon = bufferMeters / (111_320d * Math.max(0.1d, Math.cos(Math.toRadians(lat))));
		double south = env.getMinY() - deltaLat;
		double west = env.getMinX() - deltaLon;
		double north = env.getMaxY() + deltaLat;
		double east = env.getMaxX() + deltaLon;

		String query = String.format(Locale.ROOT,
				"[out:json][timeout:%d];(way[\"highway\"](%.6f,%.6f,%.6f,%.6f);"
						+ "node[\"barrier\"~\"^(gate|entrance)$\"](%.6f,%.6f,%.6f,%.6f);"
						+ "node[\"entrance\"](%.6f,%.6f,%.6f,%.6f););out tags geom;",
				timeoutSeconds,
				south, west, north, east,
				south, west, north, east,
				south, west, north, east);

		String body = restClient.post()
				.uri(url)
				.header(HttpHeaders.USER_AGENT, userAgent)
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8))
				.retrieve()
				.body(String.class);

		if (body == null || body.isBlank()) {
			throw new IllegalStateException("Réponse Overpass vide");
		}
		return parser.parse(body);
	}
}
