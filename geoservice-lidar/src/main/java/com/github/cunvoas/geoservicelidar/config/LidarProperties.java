package com.github.cunvoas.geoservicelidar.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * Propriétés de l'application LiDAR (préfixe {@code application.lidar}).
 */
@Data
@ConfigurationProperties(prefix = "application.lidar")
public class LidarProperties {

    /** Paramètres du batch LiDAR. */
    private Batch batch = new Batch();
    /** Paramètres du client IGN Géoplateforme. */
    private Ign ign = new Ign();
    /** Paramètres de restriction réseau LAN. */
    private Lan lan = new Lan();

    /** Paramètres d'exécution du batch LiDAR. */
    @Data
    public static class Batch {
        private boolean enabled = false;
        private long delaySeconds = 300;
        private long initialDelaySeconds = 90;
        private int pageSize = 10;
        private int recycleInProcessHours = 8;
        private int recycleErrorHours = 24;
    }

    /** Paramètres des API IGN (WFS métadonnées, WMS-R MNH, grille, débit). */
    @Data
    public static class Ign {
        private String wfsUrl = "https://data.geopf.fr/wfs/ows";
        private String wfsTypename = "IGNF_LIDAR-HD_METADONNEE:metadata";
        private String wmsUrl = "https://data.geopf.fr/wms-r";
        private String wmsLayer = "IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93";
        private double resolutionM = 0.5;
        private int maxGridSize = 2048;
        private int timeoutMs = 15_000;
        private double rateLimitPerSecond = 1.0;
    }

    /** Paramètres de restriction d'accès au réseau local. */
    @Data
    public static class Lan {
        private boolean enabled = false;
        private List<String> allowedCidrs = new ArrayList<>();
    }
}
