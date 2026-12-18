package com.github.cunvoas.geoserviceisochrone.extern.osm;

import java.util.List;

/**
 * Données OSM collectées autour d'un parc : chemins et nœuds remarquables.
 */
public record OsmNearbyData(List<OsmWay> ways, List<OsmNode> nodes) {

	public OsmNearbyData {
		ways = ways == null ? List.of() : List.copyOf(ways);
		nodes = nodes == null ? List.of() : List.copyOf(nodes);
	}

	public static OsmNearbyData empty() {
		return new OsmNearbyData(List.of(), List.of());
	}
}
