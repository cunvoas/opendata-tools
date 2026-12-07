package com.github.cunvoas.geoserviceisochrone.extern.ign.isochrone.client.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonFormat.Shape;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * Coordonnée d'un point (latitude, longitude), sérialisée sous forme de tableau.
 */
@JsonFormat(shape = Shape.ARRAY)
@JsonPropertyOrder({"lat", "lon"})
public class DtoCoordinate {
    public Double lat;
    public Double lon;

    /**
     * Constructeur vide pour la désérialisation JSON.
     */
    public DtoCoordinate() {}

    /**
     * Construit une coordonnée.
     * @param lat latitude
     * @param lon longitude
     */
    public DtoCoordinate(Double lat, Double lon) {
        this.lat = lat;
        this.lon = lon;
    }

}
