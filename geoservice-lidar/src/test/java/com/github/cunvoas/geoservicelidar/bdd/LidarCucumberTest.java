package com.github.cunvoas.geoservicelidar.bdd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import io.cucumber.core.cli.Main;

class LidarCucumberTest {

    @Test
    void runFeatures() {
        byte exit = Main.run(new String[] {
            "classpath:features/lidar.feature",
            "--glue", "com.github.cunvoas.geoservicelidar.bdd",
            "--plugin", "pretty",
            "--monochrome"
        }, Thread.currentThread().getContextClassLoader());
        assertEquals(0, exit);
    }
}
