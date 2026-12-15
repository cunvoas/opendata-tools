package com.github.cunvoas.geoservicelidar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Application LAN LiDAR MNH par parc, schéma PostgreSQL dédié {@code lidar}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableMethodSecurity
public class GeoserviceLidarApplication {

    public static void main(String[] args) {
        SpringApplication.run(GeoserviceLidarApplication.class, args);
    }
}
