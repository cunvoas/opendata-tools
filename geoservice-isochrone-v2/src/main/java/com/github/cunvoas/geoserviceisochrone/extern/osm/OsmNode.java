package com.github.cunvoas.geoserviceisochrone.extern.osm;

import java.util.Map;
import java.util.TreeMap;

import org.locationtech.jts.geom.Coordinate;

/**
 * Nœud OSM brut (point + tags) retourné par Overpass.
 */
public record OsmNode(long id, Coordinate coordinate, Map<String, String> tags) {

	public OsmNode {
		tags = tags == null ? Map.of() : Map.copyOf(new TreeMap<>(tags));
	}
}
