package com.github.cunvoas.geoserviceisochrone.model.isochrone;

import org.locationtech.jts.geom.Point;

/**
 * Piste d'entrée de parc calculée à partir d'OSM. Non persistée à ce stade.
 */
public record ParkEntranceCandidate(
		Point point,
		Source source,
		Confidence confidence,
		String reason,
		String osmRef,
		Double distanceMeters) {

	public enum Source {
		OSM_GATE,
		OSM_PATH_CROSSING,
		SHAPE_SAMPLE_NEAR_PATH
	}

	public enum Confidence {
		HIGH,
		MEDIUM,
		LOW
	}
}
