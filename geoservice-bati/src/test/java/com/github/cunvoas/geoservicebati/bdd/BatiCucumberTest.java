package com.github.cunvoas.geoservicebati.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.cucumber.core.cli.Main;

/**
 * Lance les scénarios Gherkin du batch bâti via le moteur Cucumber.
 */
class BatiCucumberTest {

    /**
     * Exécute le fichier de fonctionnalités bati.feature et vérifie le code de sortie.
     */
    @Test
    void runFeatures() {
        byte exit = Main.run(new String[] {
            "classpath:features/bati.feature",
            "--glue", "com.github.cunvoas.geoservicebati.bdd",
            "--plugin", "pretty",
            "--monochrome"
        }, Thread.currentThread().getContextClassLoader());
        assertEquals(0, exit);
    }
}
