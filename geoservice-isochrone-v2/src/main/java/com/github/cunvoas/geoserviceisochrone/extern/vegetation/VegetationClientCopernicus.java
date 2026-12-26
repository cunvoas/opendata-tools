package com.github.cunvoas.geoserviceisochrone.extern.vegetation;


import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.geojson.GeoJsonWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Composant d'intégration avec l'API Statistical de Copernicus Data Space Ecosystem (CDSE).
 * Récupère les statistiques de quatre indices Sentinel-2 (moyenne, min, max, écart-type)
 * d'un polygone de parc : NDVI, NDRE, GNDVI et SAVI.
 *
 * <p>Les quatre indices sont calculés dans le même appel : le NDVI (B08/B04) mesure la
 * vigueur, le NDRE (B08/B05) reste sensible dans les couverts denses où le NDVI sature,
 * le GNDVI (B08/B03) suit la concentration en chlorophylle et le SAVI (Soil-Adjusted Vegetation Index,
 * B08/B04 avec correction du sol L = 0,5) limite l'influence de la réflectance du sol sur les
 * couverts clairsemés. Le capteur MSI de Sentinel-2 fournit les bandes B03 et B05
 * dont ces indices ont besoin.</p>
 *
 * <p>Le résultat porte aussi la période d'agrégation et le nombre de pixels valides :
 * ces métadonnées sont conservées dans la table {@code vegetation_results}, car le
 * satellite ne repasse pas tous les ans au même endroit.</p>
 *
 * <p>Une configuration absente ou une absence de donnée retourne {@link Optional#empty()}.
 * Les erreurs techniques (indisponibilité, quota, timeout) sont propagées à l'appelant :
 * {@link VegetationBatchJobService} les marque {@code IN_ERROR} pour reprise ultérieure.</p>
 *
 * @see <a href="https://documentation.dataspace.copernicus.eu/APIs/SentinelHub/Statistical.html">CDSE - Statistical API</a>
 * @see <a href="https://documentation.dataspace.copernicus.eu/APIs/Token.html">CDSE - Access Token</a>
 */
@Component
@Slf4j
public class VegetationClientCopernicus {

    private static final Logger log = LoggerFactory.getLogger(VegetationClientCopernicus.class);

    private static final String CRS_WGS84 = "http://www.opengis.net/def/crs/EPSG/0/4326";
    /** Sentinel-2 Level-2A (surface reflectance) : bandes B03/B04/B05/B08 et masque SCL disponibles. */
    private static final String COLLECTION_L2A = "sentinel-2-l2a";
    // Marge de sécurité avant l'expiration effective du token (30 s)
    private static final Duration TOKEN_EXPIRY_MARGIN = Duration.ofSeconds(30);

    /**
     * NDVI (B08/B04), NDRE (B08/B05), GNDVI (B08/B03) et SAVI (B08/B04 corrigé du sol)
     * calculés dans le même appel.
     * La sortie est demandée à 10 m : Sentinel Hub rééchantillonne B03 (10 m) et B05 (20 m)
     * sur cette grille, donc les quatre indices sont comparables pixel à pixel.
     * Pixels nuageux, saturés, ombres et eau exclus via le masque SCL.
     */
    private static final String VEGETATION_INDICES_EVALSCRIPT = """
            //VERSION=3
            function setup() {
              return {
                input: [{ bands: ["B03", "B04", "B05", "B08", "SCL", "dataMask"] }],
                output: [
                  { id: "ndvi", bands: 1, sampleType: "FLOAT32" },
                  { id: "ndre", bands: 1, sampleType: "FLOAT32" },
                  { id: "gndvi", bands: 1, sampleType: "FLOAT32" },
                  { id: "savi", bands: 1, sampleType: "FLOAT32" },
                  { id: "dataMask", bands: 1 }
                ]
              };
            }
            function evaluatePixel(s) {
              var ndvi = (s.B08 - s.B04) / (s.B08 + s.B04);
              var ndre = (s.B08 - s.B05) / (s.B08 + s.B05);
              var gndvi = (s.B08 - s.B03) / (s.B08 + s.B03);
              var savi = ((s.B08 - s.B04) / (s.B08 + s.B04 + 0.5)) * 1.5;
              var valid = s.dataMask === 1
                  && (s.B04 + s.B08) !== 0
                  && (s.B05 + s.B08) !== 0
                  && (s.B03 + s.B08) !== 0
                  && [1, 3, 6, 8, 9, 10].indexOf(s.SCL) === -1;
              return { ndvi: [ndvi], ndre: [ndre], gndvi: [gndvi], savi: [savi], dataMask: [valid ? 1 : 0] };
            }
            """;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestClient restClient;
    private final RestClient authClient;

    // Token en cache, recyclé jusqu'à expiration puis renouvelé
    private String accessToken;
    private Instant tokenExpiry = Instant.EPOCH;

    @Value("${application.ndvi.enabled:false}")
    private boolean enabled;

    @Value("${application.ndvi.copernicus.client-id:}")
    private String clientId;

    @Value("${application.ndvi.copernicus.client-secret:}")
    private String clientSecret;

    @Value("${application.ndvi.copernicus.token-url}")
    private String tokenUrl;

    @Value("${application.ndvi.copernicus.statistics-url}")
    private String statisticsUrl;

    /** Premier jour de la fenêtre NDVI, au format MM-dd (inclus). */
    @Value("${application.ndvi.window.from:06-01}")
    private String windowFrom;

    /** Dernier jour de la fenêtre NDVI, au format MM-dd (inclus). */
    @Value("${application.ndvi.window.to:06-06}")
    private String windowTo;

    /** Premier jour de la fenêtre de secours 1, au format MM-dd (inclus). Vide = pas de secours. */
    @Value("${application.ndvi.window.fallback1.from:07-01}")
    private String fallback1WindowFrom;
    /** Dernier jour de la fenêtre de secours 1, au format MM-dd (inclus). Vide = pas de secours. */
    @Value("${application.ndvi.window.fallback1.to:07-06}")
    private String fallback1WindowTo;

    /** Premier jour de la fenêtre de secours 2, au format MM-dd (inclus). Vide = pas de secours. */
    @Value("${application.ndvi.window.fallback2.from:05-25}")
    private String fallback2WindowFrom;
    /** Dernier jour de la fenêtre de secours 2, au format MM-dd (inclus). Vide = pas de secours. */
    @Value("${application.ndvi.window.fallback2.to:05-31}")
    private String fallback2WindowTo;

    /** Nombre total de tentatives en cas d'erreur I/O (réseau, timeout). */
    @Value("${application.ndvi.retry-max-attempts:3}")
    private int retryMaxAttempts = 3;

    /** Délai initial entre deux tentatives, multiplié par le numéro de tentative. */
    @Value("${application.ndvi.retry-delay-ms:2000}")
    private long retryDelayMs = 2000;

    /**
     * @param restClientBuilder builder fourni par Spring Boot
     * @param timeoutMs délai max (connexion + lecture) d'un appel CDSE
     */
    public VegetationClientCopernicus(
    		RestClient.Builder restClientBuilder,
            VegetationQuotaService quotaService,
            @Value("${application.ndvi.timeout-ms:10000}") int timeoutMs) {
    	
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                	HttpClient
                		.newBuilder()
                		.connectTimeout(Duration.ofMillis(timeoutMs))
                		.build());
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));
        
        this.restClient = restClientBuilder.clone()
                .requestFactory(requestFactory)
                // quota à l'extérieur : une seule réservation par appel logique, remboursée si non-2XX
                .requestInterceptor(new MonthlyQuotaInterceptor(quotaService))
                .requestInterceptor(new RateLimitingInterceptor())
                .build();
        this.authClient = restClientBuilder.clone()
                .requestFactory(requestFactory)
                // le token OAuth n'est pas un appel Sentinel Hub : hors quota
                .build();
    }

    /**
     * Indique si le NDVI peut être récupéré (feature activée et credentials présents).
     * @return vrai si un appel CDSE est possible
     */
    public boolean isEnabled() {
        return enabled && StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret);
    }

    /**
     * Retourne un token d'accès OAuth2 valide, en le recyclant jusqu'à expiration.
     * @return le JWT à passer en Bearer aux appels sur les API CDSE
     */
    public synchronized String getAccessToken() {
        if (Instant.now().isAfter(this.tokenExpiry.minus(TOKEN_EXPIRY_MARGIN))) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);

            CdsTokenResponse token = this.authClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(CdsTokenResponse.class);

            if (token == null || token.accessToken() == null || token.expiresIn() == null) {
                log.warn("Copernicus OIDC: réponse de token invalide ou vide");
                throw new IllegalStateException("Récupération du token Copernicus impossible");
            }

            this.accessToken = token.accessToken();
            this.tokenExpiry = Instant.now().plusSeconds(token.expiresIn());
            log.info("Copernicus OIDC: token renouvelé, expiration dans {} s", token.expiresIn());
        }
        return this.accessToken;
    }

    /**
     * Calcule les statistiques NDVI du polygone d'un parc.
     *
     * @param objectId identifiant de l'objet ciblé (traçabilité des logs)
     * @param parkGeometry géométrie JTS du parc, de l'IRIS ou du cadastre (EPSG:4326)
     * @return les statistiques de végétation, ou vide si le fournisseur n'a aucune donnée
     * @throws RuntimeException en cas d'erreur technique (réseau, quota, HTTP)
     */
    public Optional<VegetationStatistics> fetchVegetation(Object objectId, Geometry parkGeometry) {
        if (!isEnabled()) {
            log.warn("Végétation non récupérée pour l'objet {} : configuration CDSE absente ou désactivée", objectId);
            return Optional.empty();
        }
        Optional<VegetationStatistics> stats = fetchWindow(objectId, parkGeometry, windowFrom, windowTo);
        // first fallback
        if (stats.isEmpty() && StringUtils.hasText(fallback1WindowFrom) && StringUtils.hasText(fallback1WindowTo)) {
            log.info("Végétation: aucune donnée sur la période principale pour l'objet {}, essai de la période de secours 1", objectId);
            stats = fetchWindow(objectId, parkGeometry, fallback1WindowFrom, fallback1WindowTo);
        }
        // second fallback
        if (stats.isEmpty() && StringUtils.hasText(fallback2WindowFrom) && StringUtils.hasText(fallback2WindowTo)) {
            log.info("Végétation: aucune donnée sur la période principale pour l'objet {}, essai de la période de secours 2", objectId);
            stats = fetchWindow(objectId, parkGeometry, fallback2WindowFrom, fallback2WindowTo);
        }
        
        if (stats.isEmpty()) {
            log.warn("Végétation: aucune donnée exploitable pour l'objet {}", objectId);
        }
        return stats;
    }

    /**
     * Appelle l'API Statistical sur une fenêtre MM-dd donnée.
     * @param objectId identifiant de l'objet ciblé (logs)
     * @param parkGeometry géométrie WGS84 de l'objet
     * @param from premier jour de la fenêtre (MM-dd)
     * @param to dernier jour de la fenêtre (MM-dd)
     * @return statistiques, ou vide si aucune donnée
     */
    private Optional<VegetationStatistics> fetchWindow(Object objectId, Geometry parkGeometry, String from, String to) {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                JsonNode response = restClient.post()
                        .uri(statisticsUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + getAccessToken())
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(buildRequest(parkGeometry, from, to))
                        .retrieve()
                        .body(JsonNode.class);

                Optional<VegetationStatistics> stats = parseResponse(response);
                if (stats.isEmpty()) {
                    log.debug("Végétation: pas de donnée pour l'objet {} sur la fenêtre {} → {}", objectId, from, to);
                }
                return stats;
            } catch (ResourceAccessException e) {
                if (attempt >= retryMaxAttempts || Thread.currentThread().isInterrupted()) {
                    throw e;
                }
                long delay = retryDelayMs * attempt;
                log.warn("Végétation: erreur I/O pour l'objet {} (tentative {}/{}) : {} ; nouvelle tentative dans {} ms",
                        objectId, attempt, retryMaxAttempts, e.getCause() != null ? e.getCause().toString() : e.getMessage(), delay);
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    /**
     * Construit le corps de la requête Statistical pour une fenêtre donnée.
     * @param parkGeometry géométrie WGS84 du parc
     * @param from premier jour de la fenêtre (MM-dd)
     * @param to dernier jour de la fenêtre (MM-dd)
     * @return corps de requête prêt à être sérialisé
     */
    private Map<String, Object> buildRequest(Geometry parkGeometry, String from, String to) {
        JsonNode geometry = OBJECT_MAPPER.readTree(new GeoJsonWriter().write(parkGeometry));

        // Fenêtre configurée (année précédente pour disposer de l'archive L2A complète)
        int year = LocalDate.now().getYear() - 1;
        LocalDate start = MonthDay.parse("--" + from).atYear(year);
        // borne de fin exclusive : lendemain du dernier jour inclus
        LocalDate endExclusive = MonthDay.parse("--" + to).atYear(year).plusDays(1);
        String isoFrom = start + "T00:00:00Z";
        String isoTo = endExclusive + "T00:00:00Z";
        // Un seul intervalle d'agrégation sur toute la fenêtre (API Statistical : champ obligatoire)
        String aggregationInterval = "P" + ChronoUnit.DAYS.between(start, endExclusive) + "D";
        Map<String, Object> input = Map.of(
                "bounds", Map.of("geometry", geometry, "properties", Map.of("crs", CRS_WGS84)),
                "data", List.of(Map.of(
                        "type", COLLECTION_L2A,
                        "dataFilter", Map.of("mosaickingOrder", "leastCC"))));
        int[] size = requestSize(parkGeometry);
        Map<String, Object> aggregation = Map.of(
                "timeRange", Map.of(
                        "from", isoFrom,
                        "to", isoTo),
                "aggregationInterval", Map.of("of", aggregationInterval),
                "evalscript", VEGETATION_INDICES_EVALSCRIPT,
                "width", size[0],
                "height", size[1]);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("input", input);
        request.put("aggregation", aggregation);
        return request;
    }

    /**
     * Calcule la taille de sortie à la résolution native Sentinel-2 (10 m) pour éviter
     * de suréchantillonner un petit parc et de gonfler les Processing Units CDSE.
     * Plafonnée à 512×512 (coût area ≤ 1 PU).
     *
     * @param parkGeometry emprise du parc en WGS84
     * @return largeur et hauteur en pixels, chacune entre 1 et 512
     */
    static int[] requestSize(Geometry parkGeometry) {
        Envelope env = parkGeometry.getEnvelopeInternal();
        double midLat = Math.toRadians((env.getMinY() + env.getMaxY()) / 2.0);
        int width = (int) Math.ceil(env.getWidth() * 111_320.0 * Math.cos(midLat) / 10.0);
        int height = (int) Math.ceil(env.getHeight() * 110_540.0 / 10.0);
        return new int[] {
                Math.max(1, Math.min(512, width)),
                Math.max(1, Math.min(512, height))
        };
    }

    /**
     * Extrait la dernière mesure exploitable de la réponse Statistical API.
     * @param response réponse JSON de l'API
     * @return statistiques NDVI, ou vide si aucune donnée
     */
    static Optional<VegetationStatistics> parseResponse(JsonNode response) {
        JsonNode data = response == null ? null : response.path("data");
        if (data == null || !data.isArray()) {
            return Optional.empty();
        }
        for (int i = data.size() - 1; i >= 0; i--) {
            JsonNode item = data.get(i);
            VegetationStatistics.IndexStatistics ndvi = toIndexStatistics(item, "ndvi");
            VegetationStatistics.IndexStatistics ndre = toIndexStatistics(item, "ndre");
            VegetationStatistics.IndexStatistics gndvi = toIndexStatistics(item, "gndvi");
            VegetationStatistics.IndexStatistics savi = toIndexStatistics(item, "savi");
            // les indices partagent la même grille : le premier disponible donne le nombre de pixels
            int sampleCount = sampleCount(item, "ndvi", "ndre", "gndvi", "savi");
            if (sampleCount > 0
                    && (ndvi != null || ndre != null || gndvi != null || savi != null)) {
                JsonNode interval = item.path("interval");
                // La période retournée est conservée pour l'historique : elle permet
                // de rattacher l'observation à la bonne année lors d'une reventilation.
                return Optional.of(new VegetationStatistics(
                        ndvi,
                        ndre,
                        gndvi,
                        savi,
                        toDate(interval.path("to").asText(null)),
                        toDate(interval.path("from").asText(null)),
                        sampleCount));
            }
        }
        return Optional.empty();
    }

    /**
     * Nombre de pixels valides du premier indice qui en fournit un.
     * @param item élément de réponse CDSE
     * @param indices indices à tester dans l'ordre
     * @return nombre de pixels, 0 si aucun
     */
    private static int sampleCount(JsonNode item, String... indices) {
        for (String index : indices) {
            JsonNode value = item.path("outputs").path(index).path("bands").path("B0").path("stats")
                    .path("sampleCount");
            if (value.isNumber() && value.asInt() > 0) {
                return value.asInt();
            }
        }
        return 0;
    }

    /**
     * Lit les statistiques d'un indice (moyenne, min, max, écart-type).
     * @param item élément de réponse CDSE
     * @param index nom de l'indice (ndvi, ndre, gndvi, savi)
     * @return statistiques, ou null si la moyenne est absente
     */
    private static VegetationStatistics.IndexStatistics toIndexStatistics(JsonNode item, String index) {
        JsonNode stats = item.path("outputs").path(index).path("bands").path("B0").path("stats");
        if (!stats.path("mean").isNumber()) {
            return null;
        }
        return new VegetationStatistics.IndexStatistics(
                toDecimal(stats, "mean"),
                toDecimal(stats, "min"),
                toDecimal(stats, "max"),
                toDecimal(stats, "stDev"));
    }

    /**
     * Lit un champ numérique en BigDecimal.
     * @param stats nœud des statistiques
     * @param field nom du champ
     * @return valeur décimale, ou null si absente
     */
    private static BigDecimal toDecimal(JsonNode stats, String field) {
        JsonNode value = stats.path(field);
        return value.isNumber() ? BigDecimal.valueOf(value.asDouble()) : null;
    }

    /**
     * Convertit un instant ISO-8601 en Date.
     * @param isoInstant instant au format ISO-8601
     * @return date, ou null si vide ou invalide
     */
    private static Date toDate(String isoInstant) {
        if (!StringUtils.hasText(isoInstant)) {
            return null;
        }
        try {
            return Date.from(Instant.parse(isoInstant));
        } catch (Exception e) {
            return null;
        }
    }
}
