package com.github.cunvoas.geoservicebati;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * Application LAN de hauteurs de bâtiments (BDNB + OpenStreetMap), schéma PostgreSQL dédié {@code bati}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@EnableMethodSecurity
public class GeoserviceBatiApplication {

    public static void main(String[] args) {
        SpringApplication.run(GeoserviceBatiApplication.class, args);
    }
}
