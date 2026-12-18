package com.github.cunvoas.geoserviceisochrone.service.park;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.geom.util.GeometryFixer;
import org.locationtech.jts.linearref.LengthIndexedLine;
import org.locationtech.jts.operation.distance.DistanceOp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.extern.osm.OsmNearbyData;
import com.github.cunvoas.geoserviceisochrone.extern.osm.OsmNode;
import com.github.cunvoas.geoserviceisochrone.extern.osm.OsmWay;
import com.github.cunvoas.geoserviceisochrone.extern.osm.OverpassNearbyClient;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate.Confidence;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkEntranceCandidate.Source;

/**
 * Sonde les entrées potentielles d'un parc à partir des données OSM proches.
 * Les pistes basse fiabilité sont déduites de quelques points du contour.
 */
@Service
public class ParkEntranceProbeService {

	private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);
	private static final double EARTH_RADIUS_METERS = 6_371_000d;
	private static final Set<String> HIGH_HIGHWAYS = Set.of("footway", "path", "steps", "pedestrian");
	private static final Set<String> MEDIUM_HIGHWAYS = Set.of("service", "track", "cycleway", "residential", "living_street");
	private static final Set<String> PRIVATE_ACCESS = Set.of("private", "no", "customers");

	private final OverpassNearbyClient nearbyClient;

	@Value("${overpass.probe.buffer-meters:50}")
	private int bufferMeters = 50;
	@Value("${overpass.probe.gate-band-meters:15}")
	private double gateBandMeters = 15;
	@Value("${overpass.probe.low-confidence-max-meters:20}")
	private double lowConfidenceMaxMeters = 20;
	@Value("${overpass.probe.sample-spacing-meters:15}")
	private double sampleSpacingMeters = 15;
	@Value("${overpass.probe.max-samples:15}")
	private int maxSamples = 15;
	@Value("${overpass.probe.max-low-candidates:5}")
	private int maxLowCandidates = 5;
	@Value("${overpass.probe.dedup-meters:5}")
	private double dedupMeters = 5;

	public ParkEntranceProbeService(OverpassNearbyClient nearbyClient) {
		this.nearbyClient = nearbyClient;
	}

	/**
	 * Interroge Overpass autour du contour puis calcule les pistes.
	 */
	public List<ParkEntranceCandidate> probe(Geometry rawContour) {
		Geometry contour = prepareContour(rawContour);
		OsmNearbyData nearby = nearbyClient.fetchNearby(contour, bufferMeters);
		return probe(contour, nearby);
	}

	/**
	 * Calcule les pistes à partir de données OSM déjà chargées.
	 */
	public List<ParkEntranceCandidate> probe(Geometry rawContour, OsmNearbyData nearby) {
		Geometry contour = prepareContour(rawContour);
		Geometry boundary = exteriorBoundary(contour);

		List<ParkEntranceCandidate> candidates = new ArrayList<>();
		addGateCandidates(boundary, nearby, candidates);
		addCrossingCandidates(contour, boundary, nearby, candidates);

		if (candidates.isEmpty()) {
			addLowConfidenceCandidates(boundary, nearby, candidates);
		}

		candidates.sort(Comparator
				.comparingInt((ParkEntranceCandidate c) -> confidenceRank(c.confidence()))
				.thenComparingDouble(c -> c.distanceMeters() == null ? Double.MAX_VALUE : c.distanceMeters()));
		return candidates;
	}

	private void addGateCandidates(Geometry boundary, OsmNearbyData nearby, List<ParkEntranceCandidate> candidates) {
		for (OsmNode node : nearby.nodes()) {
			String barrier = lower(node.tags().get("barrier"));
			boolean barrierMatch = "gate".equals(barrier) || "entrance".equals(barrier);
			boolean entranceTag = node.tags().containsKey("entrance");
			if (!barrierMatch && !entranceTag) {
				continue;
			}

			double boundaryDistance = distanceMetersToGeometry(node.coordinate(), boundary);
			if (boundaryDistance > gateBandMeters) {
				continue;
			}

			NearestWay nearestWay = nearestUsableWay(node.coordinate(), nearby.ways());
			boolean connectedToWay = nearestWay != null && nearestWay.distanceMeters() <= gateBandMeters;
			if (entranceTag && !barrierMatch && !connectedToWay) {
				continue;
			}

			Confidence confidence = (barrierMatch || connectedToWay) ? Confidence.HIGH : Confidence.MEDIUM;
			String tag = barrierMatch ? "barrier=" + barrier : "entrance=" + node.tags().get("entrance");
			String reason = "Portail/entrée OSM (" + tag + ") à " + Math.round(boundaryDistance) + " m du contour";
			Point point = FACTORY.createPoint(new Coordinate(node.coordinate().x, node.coordinate().y));
			addIfNotNear(candidates, new ParkEntranceCandidate(point, Source.OSM_GATE, confidence,
					reason, "node/" + node.id(), round(boundaryDistance)));
		}
	}

	private void addCrossingCandidates(Geometry contour, Geometry boundary, OsmNearbyData nearby,
			List<ParkEntranceCandidate> candidates) {
		for (OsmWay way : nearby.ways()) {
			if (!isUsableHighway(way)) {
				continue;
			}
			Geometry inside = way.geometry().intersection(contour);
			if (inside.isEmpty() || inside.getLength() < 1e-9) {
				continue;
			}
			Geometry crossing = boundary.intersection(way.geometry());
			if (crossing.isEmpty()) {
				continue;
			}

			Confidence confidence = HIGH_HIGHWAYS.contains(way.tags().get("highway"))
					? Confidence.HIGH : Confidence.MEDIUM;
			String reason = "Chemin OSM (" + way.tags().get("highway") + ") qui croise le contour";
			for (Coordinate coordinate : crossing.getCoordinates()) {
				Point point = FACTORY.createPoint(new Coordinate(coordinate.x, coordinate.y));
				addIfNotNear(candidates, new ParkEntranceCandidate(point, Source.OSM_PATH_CROSSING, confidence,
						reason, "way/" + way.id(), 0d));
			}
		}
	}

	private void addLowConfidenceCandidates(Geometry boundary, OsmNearbyData nearby,
			List<ParkEntranceCandidate> candidates) {
		List<LowHit> hits = new ArrayList<>();
		for (Coordinate sample : sampleBoundary(boundary)) {
			NearestWay nearestWay = nearestUsableWay(sample, nearby.ways());
			if (nearestWay == null) {
				continue;
			}
			double distance = nearestWay.distanceMeters();
			if (distance < 1.0d || distance > lowConfidenceMaxMeters) {
				continue;
			}
			Coordinate boundaryPoint = nearestPointOn(boundary, nearestWay.point());
			hits.add(new LowHit(boundaryPoint, nearestWay.way(), distance));
		}

		hits.sort(Comparator.comparingDouble(LowHit::distanceMeters));
		int kept = 0;
		for (LowHit hit : hits) {
			if (kept >= maxLowCandidates) {
				break;
			}
			String highway = hit.way().tags().get("highway");
			String reason = "Point du contour à " + Math.round(hit.distanceMeters())
					+ " m du chemin OSM (" + highway + ")";
			ParkEntranceCandidate candidate = new ParkEntranceCandidate(
					FACTORY.createPoint(hit.boundaryPoint()), Source.SHAPE_SAMPLE_NEAR_PATH,
					Confidence.LOW, reason, "way/" + hit.way().id(), round(hit.distanceMeters()));
			if (addIfNotNear(candidates, candidate)) {
				kept++;
			}
		}
	}

	private List<Coordinate> sampleBoundary(Geometry boundary) {
		LengthIndexedLine indexed = new LengthIndexedLine(boundary);
		double length = indexed.getEndIndex();
		if (length <= 1e-12d) {
			return List.of();
		}
		double perimeterMeters = length * 111_320d;
		int count = Math.max(4, Math.min(maxSamples, (int) Math.ceil(perimeterMeters / sampleSpacingMeters)));
		List<Coordinate> samples = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			Coordinate c = indexed.extractPoint(length * i / count);
			samples.add(new Coordinate(c.x, c.y));
		}
		return samples;
	}

	private boolean addIfNotNear(List<ParkEntranceCandidate> candidates, ParkEntranceCandidate candidate) {
		Coordinate coordinate = candidate.point().getCoordinate();
		for (ParkEntranceCandidate existing : candidates) {
			if (haversineMeters(coordinate, existing.point().getCoordinate()) < dedupMeters) {
				return false;
			}
		}
		candidates.add(candidate);
		return true;
	}

	private NearestWay nearestUsableWay(Coordinate from, List<OsmWay> ways) {
		NearestWay best = null;
		for (OsmWay way : ways) {
			if (!isUsableHighway(way)) {
				continue;
			}
			Coordinate wayPoint = nearestPointOn(way.geometry(), from);
			double distance = haversineMeters(from, wayPoint);
			if (best == null || distance < best.distanceMeters()) {
				best = new NearestWay(way, wayPoint, distance);
			}
		}
		return best;
	}

	private static Coordinate nearestPointOn(Geometry target, Coordinate from) {
		DistanceOp op = new DistanceOp(FACTORY.createPoint(from), target);
		Coordinate[] points = op.nearestPoints();
		Point first = FACTORY.createPoint(points[0]);
		Point second = FACTORY.createPoint(points[1]);
		return target.distance(first) <= target.distance(second) ? points[0] : points[1];
	}

	private static double distanceMetersToGeometry(Coordinate from, Geometry target) {
		return haversineMeters(from, nearestPointOn(target, from));
	}

	private static boolean isUsableHighway(OsmWay way) {
		String highway = way.tags().get("highway");
		if (highway == null || !(HIGH_HIGHWAYS.contains(highway) || MEDIUM_HIGHWAYS.contains(highway))) {
			return false;
		}
		return !isPrivate(way.tags().get("access")) && !isPrivate(way.tags().get("foot"));
	}

	private static boolean isPrivate(String value) {
		return value != null && PRIVATE_ACCESS.contains(value.toLowerCase(Locale.ROOT));
	}

	private static Geometry prepareContour(Geometry rawContour) {
		if (rawContour == null || rawContour.isEmpty()) {
			throw new IllegalArgumentException("Contour vide");
		}
		Geometry contour = rawContour.isValid() ? rawContour : GeometryFixer.fix(rawContour);
		if (!(contour instanceof Polygon || contour instanceof MultiPolygon)) {
			throw new IllegalArgumentException("Contour non polygonal");
		}
		return contour;
	}

	private static Geometry exteriorBoundary(Geometry contour) {
		List<LineString> rings = new ArrayList<>();
		if (contour instanceof Polygon polygon) {
			rings.add(polygon.getExteriorRing());
		} else if (contour instanceof MultiPolygon multiPolygon) {
			for (int i = 0; i < multiPolygon.getNumGeometries(); i++) {
				rings.add(((Polygon) multiPolygon.getGeometryN(i)).getExteriorRing());
			}
		}
		return FACTORY.createMultiLineString(rings.toArray(LineString[]::new));
	}

	private static double haversineMeters(Coordinate a, Coordinate b) {
		double lat1 = Math.toRadians(a.y);
		double lat2 = Math.toRadians(b.y);
		double dLat = lat2 - lat1;
		double dLon = Math.toRadians(b.x - a.x);
		double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
				+ Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
		return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1d, Math.sqrt(h)));
	}

	private static int confidenceRank(Confidence confidence) {
		return switch (confidence) {
		case HIGH -> 0;
		case MEDIUM -> 1;
		case LOW -> 2;
		};
	}

	private static double round(double value) {
		return Math.round(value * 10d) / 10d;
	}

	private static String lower(String value) {
		return value == null ? "" : value.toLowerCase(Locale.ROOT);
	}

	private record NearestWay(OsmWay way, Coordinate point, double distanceMeters) {
	}

	private record LowHit(Coordinate boundaryPoint, OsmWay way, double distanceMeters) {
	}
}
