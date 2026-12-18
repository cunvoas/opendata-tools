package com.github.cunvoas.geoserviceisochrone.extern.osm;

import java.util.Map;
import java.util.TreeMap;

import org.locationtech.jts.geom.LineString;

/**
 * Chemin OSM (géométrie + tags) retourné par Overpass.
 */
public record OsmWay(long id, LineString geometry, Map<String, String> tags) {

	public OsmWay {
		tags = tags == null ? Map.of() : Map.copyOf(new TreeMap<>(tags));
	}
}
