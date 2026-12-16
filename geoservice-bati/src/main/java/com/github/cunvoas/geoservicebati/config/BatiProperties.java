package com.github.cunvoas.geoservicebati.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * Propriétés de l'application bâti (préfixe {@code application.bati}).
 */
@Data
@ConfigurationProperties(prefix = "application.bati")
public class BatiProperties {

    /** Paramètres du batch de chargement par lot. */
    private Batch batch = new Batch();
    /** Paramètres d'arbitrage des hauteurs entre sources. */
    private Height height = new Height();
    /** Paramètres d'acquisition Overpass/OSM. */
    private Osm osm = new Osm();
    /** Paramètres de restriction réseau LAN. */
    private Lan lan = new Lan();

    /** Paramètres d'exécution du batch. */
    @Data
    public static class Batch {
        private boolean enabled = false;
        private long delaySeconds = 300;
        private long initialDelaySeconds = 60;
        private int pageSize = 10;
        private int recycleInProcessHours = 8;
        private int recycleErrorHours = 24;
    }

    /** Paramètres de calcul de hauteur (précédence et heuristique). */
    @Data
    public static class Height {
        /** Précedence PO (D07.1) : BDNB ou OSM. */
        private String precedence = "BDNB";
        private double heuristicMetersPerLevel = 3.0;
    }

    /** Paramètres d'acquisition OSM (endpoint, timeout, taille de lot). */
    @Data
    public static class Osm {
        private String url = "https://overpass-api.de/api/interpreter";
        private int timeoutSeconds = 180;
        private long requestTimeoutMs = 300_000;
        private int batchSize = 500;
    }

    /** Paramètres de restriction d'accès au réseau local. */
    @Data
    public static class Lan {
        private boolean enabled = false;
        private List<String> allowedCidrs = new ArrayList<>();
    }
}
