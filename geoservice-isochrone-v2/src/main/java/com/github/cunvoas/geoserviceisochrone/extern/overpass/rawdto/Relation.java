package com.github.cunvoas.geoserviceisochrone.extern.overpass.rawdto;

import java.util.List;
import java.util.Map;

import com.github.cunvoas.geoserviceisochrone.extern.overpass.common.LatLon;

/**
 * Représente une relation OSM dans la réponse Overpass JSON.
 * <p>
 * Exemple JSON :
 * <pre>
 *   {
 *     "type": "relation",
 *     "id": 789,
 *     "members": [
 *       { "type": "way", "ref": 456, "role": "outer" }
 *     ],
 *     "tags": { "type": "multipolygon" }
 *   }
 * </pre>
 */
public class Relation extends Element {
    public List<Member> members;
    public Map<String, String> tags;

    /**
     * Membre d'une relation : type, référence, rôle (outer/inner) et géométrie.
     */
    public static class Member {
        public String type;
        public Long ref;
        public String role;
        public List<LatLon> geometry;
        
    }
}