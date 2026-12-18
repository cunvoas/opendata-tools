package com.github.cunvoas.geoserviceisochrone.extern.osm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Parse la réponse JSON Overpass d'une requête {@code out tags geom}.
 */
@Component
public class OverpassNearbyParser {

	private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

	private final ObjectMapper objectMapper;

	public OverpassNearbyParser(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	/**
	 * Convertit une réponse Overpass en chemins et nœuds JTS.
	 * Les coordonnées JTS sont en x=longitude, y=latitude.
	 */
	public OsmNearbyData parse(String json) {
		if (json == null || json.isBlank()) {
			throw new IllegalArgumentException("Réponse Overpass vide");
		}
		JsonNode root = objectMapper.readTree(json);
		JsonNode elements = root.path("elements");

		List<OsmWay> ways = new ArrayList<>();
		List<OsmNode> nodes = new ArrayList<>();
		if (!elements.isArray()) {
			return new OsmNearbyData(ways, nodes);
		}

		for (JsonNode element : elements) {
			String type = element.path("type").asString("");
			long id = element.path("id").asLong();
			Map<String, String> tags = readTags(element.path("tags"));

			if ("node".equals(type)) {
				Coordinate coordinate = readNodeCoordinate(element);
				if (coordinate != null) {
					nodes.add(new OsmNode(id, coordinate, tags));
				}
			} else if ("way".equals(type)) {
				LineString geometry = readLineString(element.path("geometry"));
				if (geometry != null) {
					ways.add(new OsmWay(id, geometry, tags));
				}
			}
		}
		return new OsmNearbyData(ways, nodes);
	}

	private static Map<String, String> readTags(JsonNode tagsNode) {
		Map<String, String> tags = new HashMap<>();
		if (tagsNode == null || !tagsNode.isObject()) {
			return tags;
		}
		for (Map.Entry<String, JsonNode> entry : tagsNode.properties()) {
			String value = entry.getValue().asString(null);
			if (value != null) {
				tags.put(entry.getKey(), value);
			}
		}
		return tags;
	}

	private static Coordinate readNodeCoordinate(JsonNode node) {
		if (node.has("lat") && node.has("lon")) {
			return new Coordinate(node.path("lon").asDouble(), node.path("lat").asDouble());
		}
		JsonNode geometry = node.path("geometry");
		if (geometry.isArray() && !geometry.isEmpty()) {
			return readCoordinate(geometry.get(0));
		}
		return null;
	}

	private static LineString readLineString(JsonNode geometryNode) {
		if (geometryNode == null || !geometryNode.isArray() || geometryNode.size() < 2) {
			return null;
		}
		List<Coordinate> coordinates = new ArrayList<>();
		for (JsonNode point : geometryNode) {
			Coordinate coordinate = readCoordinate(point);
			if (coordinate != null) {
				coordinates.add(coordinate);
			}
		}
		if (coordinates.size() < 2) {
			return null;
		}
		return FACTORY.createLineString(coordinates.toArray(Coordinate[]::new));
	}

	private static Coordinate readCoordinate(JsonNode point) {
		if (point == null || !point.has("lat") || !point.has("lon")) {
			return null;
		}
		return new Coordinate(point.path("lon").asDouble(), point.path("lat").asDouble());
	}
}
