package com.github.cunvoas.geoservicebati.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.cucumber.core.cli.Main;

class BatiCucumberTest {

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
