package com.github.cunvoas.geoservicelidar.extern;

import java.net.URI;
import java.net.http.HttpClient;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.WKTReader;
import org.locationtech.jts.io.geojson.GeoJsonReader;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import com.github.cunvoas.geoservicelidar.config.LidarProperties;
import com.github.cunvoas.geoservicelidar.extern.LidarZonalAggregator.GridSpec;
import com.github.cunvoas.geoservicelidar.repo.ReferentielRepository;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Client IGN Géoplateforme LiDAR HD MNH : WFS métadonnées puis WMS-Raster
 * {@code image/x-bil;bits=32} en EPSG:2154, agrégation en mémoire sans écriture disque.
 */
@Component
@Slf4j
public class ClientIgnLidar {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final GeoJsonReader GEOJSON_READER = new GeoJsonReader();

    private final RestClient restClient;
    private final LidarProperties properties;
    private final ReferentielRepository referentielRepository;

    public ClientIgnLidar(RestClient.Builder restClientBuilder, LidarProperties properties,
            ReferentielRepository referentielRepository) {
        this.properties = properties;
        this.referentielRepository = referentielRepository;
        int timeoutMs = properties.getIgn().getTimeoutMs() > 0 ? properties.getIgn().getTimeoutMs() : 15_000;
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs)).build());
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = restClientBuilder.clone()
                .requestFactory(requestFactory)
                .requestInterceptor(new LidarRateLimitingInterceptor(
                        properties.getIgn().getRateLimitPerSecond()))
                .build();
    }

    /**
     * Récupère et agrège les statistiques MNH pour un polygone de parc (EPSG:4326).
     */
    public LidarFetchOutcome fetchMnhForPark(Long parkAreaId, Geometry polygon4326) {
        if (polygon4326 == null || polygon4326.isEmpty()) {
            return LidarFetchOutcome.notCovered();
        }
        Geometry geometry2154 = transformToLambert93(polygon4326);
        GridSpec grid = LidarZonalAggregator.computeGridSpec(
                geometry2154, properties.getIgn().getResolutionM(), properties.getIgn().getMaxGridSize());

        WfsMetadata metadata = queryWfsMetadata(polygon4326, geometry2154.getEnvelopeInternal());
        if (metadata == null) {
            log.info("LiDAR MNH : aucune dalle IGN publiée pour le parc {}", parkAreaId);
            return LidarFetchOutcome.notCovered();
        }
        byte[] bilBytes = fetchWmsBil(grid);
        return LidarZonalAggregator.aggregate(bilBytes, grid, geometry2154,
                metadata.missionCode(), metadata.startDate(), metadata.endDate(), metadata.sensor());
    }

    /**
     * Reprojecte la géométrie WGS84 en Lambert-93 via PostGIS (lecture seule).
     *
     * @param polygon4326 polygone en EPSG:4326
     * @return géométrie en EPSG:2154
     */
    Geometry transformToLambert93(Geometry polygon4326) {
        String wkt2154 = referentielRepository.toLambert93Wkt(polygon4326.toText());
        if (!StringUtils.hasText(wkt2154)) {
            throw new IllegalStateException("La reprojection PostGIS vers EPSG:2154 a retourné une chaîne vide");
        }
        try {
            Geometry geom = new WKTReader().read(wkt2154);
            geom.setSRID(2154);
            return geom;
        } catch (Exception e) {
            throw new IllegalStateException("Lecture WKT EPSG:2154 impossible : " + e.getMessage(), e);
        }
    }

    /**
     * Interroge le WFS métadonnées IGN sur l'enveloppe Lambert-93 et agrège les dalles
     * intersectant réellement le polygone du parc.
     *
     * @param polygon4326 polygone du parc en WGS84
     * @param env2154 enveloppe en Lambert-93
     * @return métadonnées agrégées ou null si aucune dalle publiée
     */
    WfsMetadata queryWfsMetadata(Geometry polygon4326, Envelope env2154) {
        String bbox = env2154.getMinX() + "," + env2154.getMinY() + ","
                + env2154.getMaxX() + "," + env2154.getMaxY() + ",EPSG:2154";
        URI uri = UriComponentsBuilder.fromUriString(properties.getIgn().getWfsUrl())
                .queryParam("SERVICE", "WFS")
                .queryParam("VERSION", "2.0.0")
                .queryParam("REQUEST", "GetFeature")
                .queryParam("TYPENAME", properties.getIgn().getWfsTypename())
                .queryParam("BBOX", bbox)
                .queryParam("COUNT", 50)
                .queryParam("OUTPUTFORMAT", "application/json")
                .build().encode().toUri();
        String jsonBody = restClient.get().uri(uri).retrieve().body(String.class);
        if (!StringUtils.hasText(jsonBody)) {
            throw new IllegalStateException("Réponse WFS IGN vide");
        }
        return parseWfsMetadata(jsonBody, polygon4326);
    }

    /**
     * Parse la réponse GeoJSON du WFS et fusionne missions, capteurs et bornes de dates.
     *
     * @param jsonBody réponse WFS GeoJSON
     * @param polygon4326 polygone du parc pour le test d'intersection
     * @return métadonnées agrégées ou null si aucune feature ne correspond
     */
    static WfsMetadata parseWfsMetadata(String jsonBody, Geometry polygon4326) {
        JsonNode features = OBJECT_MAPPER.readTree(jsonBody).get("features");
        if (features == null || !features.isArray() || features.isEmpty()) {
            return null;
        }
        Set<String> missions = new LinkedHashSet<>();
        Set<String> sensors = new LinkedHashSet<>();
        Date minStart = null;
        Date maxEnd = null;
        boolean hasMatch = false;
        for (JsonNode feature : features) {
            if (!featureIntersects(feature, polygon4326)) {
                continue;
            }
            hasMatch = true;
            JsonNode props = feature.get("properties");
            if (props == null || props.isNull()) {
                continue;
            }
            String mission = textOrNull(props, "code_mission");
            if (StringUtils.hasText(mission)) {
                missions.add(mission);
            }
            String sensor = textOrNull(props, "capteur");
            if (StringUtils.hasText(sensor)) {
                sensors.add(sensor);
            }
            Date start = parseIgnDate(textOrNull(props, "date_debut_acquisition"));
            if (start != null && (minStart == null || start.before(minStart))) {
                minStart = start;
            }
            Date end = parseIgnDate(textOrNull(props, "date_fin_acquisition"));
            if (end != null && (maxEnd == null || end.after(maxEnd))) {
                maxEnd = end;
            }
        }
        if (!hasMatch) {
            return null;
        }
        String missionCode = missions.isEmpty() ? null : truncate(String.join(",", missions), 60);
        String sensorStr = sensors.isEmpty() ? null : truncate(String.join(",", sensors), 250);
        return new WfsMetadata(missionCode, minStart, maxEnd, sensorStr);
    }

    /**
     * Teste l'intersection géométrique d'une feature WFS avec le parc (vrai par tolérance si illisible).
     *
     * @param feature feature GeoJSON
     * @param polygon4326 polygone du parc
     * @return vrai si la feature intersecte ou si sa géométrie est absente
     */
    private static boolean featureIntersects(JsonNode feature, Geometry polygon4326) {
        JsonNode geomNode = feature.get("geometry");
        if (geomNode == null || geomNode.isNull()) {
            return true;
        }
        try {
            Geometry tileGeom = GEOJSON_READER.read(geomNode.toString());
            return tileGeom == null || tileGeom.intersects(polygon4326);
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Télécharge en mémoire la grille MNH au format BIL 32 bits depuis le WMS-R IGN.
     *
     * @param grid spécification de la grille Lambert-93
     * @return octets BIL bruts
     */
    byte[] fetchWmsBil(GridSpec grid) {
        URI uri = UriComponentsBuilder.fromUriString(properties.getIgn().getWmsUrl())
                .queryParam("SERVICE", "WMS")
                .queryParam("VERSION", "1.3.0")
                .queryParam("EXCEPTIONS", "text/xml")
                .queryParam("REQUEST", "GetMap")
                .queryParam("LAYERS", properties.getIgn().getWmsLayer())
                .queryParam("FORMAT", "image/x-bil;bits=32")
                .queryParam("STYLES", "")
                .queryParam("CRS", "EPSG:2154")
                .queryParam("BBOX", grid.toBboxParam())
                .queryParam("WIDTH", grid.width())
                .queryParam("HEIGHT", grid.height())
                .build().encode().toUri();
        ResponseEntity<byte[]> response = restClient.get().uri(uri).retrieve().toEntity(byte[].class);
        byte[] body = response.getBody();
        if (body == null || body.length == 0) {
            throw new IllegalStateException("Réponse WMS-R MNH vide");
        }
        if (response.getHeaders().getContentType() != null
                && response.getHeaders().getContentType().toString().contains("xml")) {
            throw new IllegalStateException("Erreur WMS-R IGN (XML)");
        }
        return body;
    }

    /**
     * Lit un champ texte d'un nœud JSON, null si absent ou null.
     *
     * @param node nœud parent
     * @param field nom du champ
     * @return texte ou null
     */
    private static String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return child == null || child.isNull() ? null : child.asString();
    }

    /**
     * Tronque un texte à une longueur maximale.
     *
     * @param value texte source
     * @param maxLen longueur maximale
     * @return texte tronqué
     */
    private static String truncate(String value, int maxLen) {
        return value == null || value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    /**
     * Parse une date IGN dans les formats UTC supportés.
     *
     * @param raw date textuelle
     * @return date ou null si vide ou non reconnue
     */
    static Date parseIgnDate(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        String[] patterns = { "yyyy-MM-dd'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd" };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.ROOT);
                fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
                return fmt.parse(trimmed);
            } catch (ParseException ignored) {
                // Essai du format suivant
            }
        }
        return null;
    }

    /**
     * Métadonnées agrégées des dalles WFS couvrant un parc.
     *
     * @param missionCode codes mission concaténés
     * @param startDate date de début d'acquisition la plus ancienne
     * @param endDate date de fin d'acquisition la plus récente
     * @param sensor capteurs concaténés
     */
    record WfsMetadata(String missionCode, Date startDate, Date endDate, String sensor) {
    }
}
