package com.github.cunvoas.geoservicebati.service;

import java.math.BigDecimal;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.model.BatiSourceEnum;
import com.github.cunvoas.geoservicebati.model.HeightSourceEnum;
import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiImportService.BuildingRecord;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Acquisition OSM par zones bornées (département, area Overpass) et écriture par lots.
 * Couverture vide = état EMPTY distinct d'une erreur technique.
 */
@Slf4j
@Service
public class OsmAcquisitionService {

    private final BatiProperties properties;
    private final TerritoireRepository territoireRepository;
    private final BatiImportService importService;
    private final BatiBuildingRepository buildingRepository;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final HeightArbitrator arbitrator;

    public OsmAcquisitionService(BatiProperties properties, TerritoireRepository territoireRepository,
            BatiImportService importService, BatiBuildingRepository buildingRepository,
            RestClient.Builder restClientBuilder, ObjectMapper objectMapper, HeightArbitrator arbitrator) {
        this.properties = properties;
        this.territoireRepository = territoireRepository;
        this.importService = importService;
        this.buildingRepository = buildingRepository;
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.arbitrator = arbitrator;
    }

    /**
     * Acquiert OSM pour un lot (FR = tous les départements du référentiel, sinon le département).
     * @param jobId job courant pour tracer les zones
     * @param lot lot demandé
     * @param millesime millésime à poser sur les lignes (année courante si absent)
     * @return nombre de lignes importées
     */
    public int acquireLot(Long jobId, String lot, String millesime) {
        List<String> departments = territoireRepository.findDepartments(lot);
        if (departments.isEmpty()) {
            throw new IllegalStateException("Aucun département trouvé pour le lot " + lot);
        }
        String effectiveMillesime = millesime != null && !millesime.isBlank()
                ? millesime : String.valueOf(Year.now().getValue());
        int imported = 0;
        List<String> errors = new ArrayList<>();
        for (String dept : departments) {
            try {
                List<BuildingRecord> records = acquireDepartment(dept, effectiveMillesime, lot);
                if (records.isEmpty()) {
                    buildingRepository.recordOsmZone(jobId, dept, "EMPTY", null);
                } else {
                    saveInChunks(records);
                    buildingRepository.recordOsmZone(jobId, dept, "OK", records.size() + " bâtiments");
                    imported += records.size();
                }
            } catch (Exception e) {
                log.warn("OSM zone {} en erreur : {}", dept, e.getMessage());
                errors.add(dept + ": " + e.getMessage());
                buildingRepository.recordOsmZone(jobId, dept, "ERROR", truncate(e.getMessage()));
            }
        }
        if (imported == 0 && !errors.isEmpty()) {
            throw new IllegalStateException("Acquisition OSM en échec : " + String.join(" ; ", errors));
        }
        return imported;
    }

    private void saveInChunks(List<BuildingRecord> records) {
        for (List<BuildingRecord> chunk : BatiImportService.chunks(records, properties.getOsm().getBatchSize())) {
            importService.saveBatch(chunk);
        }
    }

    /**
     * Requête Overpass bornée à une area départementale (ISO3166-2), jamais nationale.
     */
    List<BuildingRecord> acquireDepartment(String dept, String millesime, String lot) {
        String zone = "FR-" + dept;
        String query = "[out:json][timeout:" + properties.getOsm().getTimeoutSeconds() + "];"
                + "area[\"ISO3166-2\"=\"" + zone + "\"]->.a;"
                + "way[\"building\"](area.a);out tags geom;";
        long start = System.currentTimeMillis();
        String body = restClient.post()
                .uri(properties.getOsm().getUrl())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body("data=" + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8))
                .retrieve()
                .body(String.class);
        if (System.currentTimeMillis() - start > properties.getOsm().getRequestTimeoutMs()) {
            throw new IllegalStateException("Délai Overpass dépassé pour la zone " + zone);
        }
        JsonNode root = objectMapper.readTree(body);
        List<BuildingRecord> records = new ArrayList<>();
        JsonNode elements = root.path("elements");
        for (JsonNode el : elements) {
            JsonNode tags = el.path("tags");
            JsonNode geometry = el.path("geometry");
            if (!geometry.isArray() || geometry.isEmpty()) {
                continue;
            }
            Long id = el.path("id").isNumber() ? el.path("id").asLong() : null;
            if (id == null) {
                continue;
            }
            Double osmHeight = parseNumber(tags.path("building:height").asString(null));
            Integer osmLevels = parseLevels(tags.path("building:levels").asString(null));
            HeightArbitrator.ArbitratedHeight arb = arbitrator.arbitrate(null, null, osmHeight, osmLevels);
            String wkt = toPolygonWkt(geometry);
            records.add(new BuildingRecord(
                    BatiSourceEnum.OSM.name(),
                    "way/" + id,
                    lot,
                    millesime,
                    wkt,
                    arb.heightM(),
                    arb.levels(),
                    arb.source(),
                    null, null,
                    osmHeight == null ? null : BigDecimal.valueOf(osmHeight),
                    osmLevels));
        }
        return records;
    }

    private static String toPolygonWkt(JsonNode geometry) {
        StringBuilder sb = new StringBuilder("POLYGON((");
        boolean first = true;
        for (JsonNode point : geometry) {
            double lat = point.path("lat").asDouble();
            double lon = point.path("lon").asDouble();
            if (!first) {
                sb.append(',');
            }
            sb.append(lon).append(' ').append(lat);
            first = false;
        }
        sb.append("))");
        return sb.toString();
    }

    private static Double parseNumber(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("([0-9]+(?:[.,][0-9]+)?)")
                .matcher(raw.replace(',', '.'));
        if (!m.find()) {
            return null;
        }
        try {
            double value = Double.parseDouble(m.group(1));
            return value > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseLevels(String raw) {
        Double parsed = parseNumber(raw);
        return parsed == null ? null : (int) Math.round(parsed);
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 500 ? value : value.substring(0, 500);
    }
}
