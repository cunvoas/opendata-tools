package com.github.cunvoas.geoservicelidar.extern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Date;

import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.io.WKTReader;

/**
 * Tests du parsing des métadonnées WFS IGN et des dates d'acquisition.
 */
class ClientIgnLidarTest {

    /**
     * Plusieurs dalles WFS sont fusionnées : missions, capteurs et bornes de dates.
     */
    @Test
    void parseWfsMetadataAggregatesMissionDatesAndSensor() throws Exception {
        Geometry polygon = new WKTReader().read("POLYGON((0 0, 1 0, 1 1, 0 1, 0 0))");
        String json = """
                {"features":[
                  {"geometry":null,"properties":{
                    "code_mission":"M1","capteur":"CAP1",
                    "date_debut_acquisition":"2024-01-10Z","date_fin_acquisition":"2024-02-20Z"}},
                  {"geometry":null,"properties":{
                    "code_mission":"M2","capteur":"CAP2",
                    "date_debut_acquisition":"2023-12-01Z","date_fin_acquisition":"2024-03-01Z"}}
                ]}""";
        ClientIgnLidar.WfsMetadata m = ClientIgnLidar.parseWfsMetadata(json, polygon);
        assertNotNull(m);
        assertEquals("M1,M2", m.missionCode());
        assertEquals("CAP1,CAP2", m.sensor());
        assertEquals(ClientIgnLidar.parseIgnDate("2023-12-01Z"), m.startDate());
        assertEquals(ClientIgnLidar.parseIgnDate("2024-03-01Z"), m.endDate());
    }

    /**
     * Une réponse WFS vide ou sans features retourne null (territoire non couvert).
     */
    @Test
    void parseWfsMetadataReturnsNullWhenNoFeatures() throws Exception {
        Geometry polygon = new WKTReader().read("POLYGON((0 0, 1 0, 1 1, 0 1, 0 0))");
        assertNull(ClientIgnLidar.parseWfsMetadata("{\"features\":[]}", polygon));
        assertNull(ClientIgnLidar.parseWfsMetadata("{}", polygon));
    }

    /**
     * Les formats de date IGN UTC et date seule sont supportés ; une valeur invalide donne null.
     */
    @Test
    void parseIgnDateSupportsIsoZuluAndDateOnly() {
        Date d1 = ClientIgnLidar.parseIgnDate("2024-05-17Z");
        Date d2 = ClientIgnLidar.parseIgnDate("2024-05-17T00:00:00Z");
        Date d3 = ClientIgnLidar.parseIgnDate("2024-05-17");
        assertNotNull(d1);
        assertEquals(d1, d2);
        assertEquals(d1, d3);
        assertNull(ClientIgnLidar.parseIgnDate("not-a-date"));
        assertNull(ClientIgnLidar.parseIgnDate(""));
    }
}
