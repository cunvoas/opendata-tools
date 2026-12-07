package com.github.cunvoas.geoserviceisochrone.extern.overpass.common;

/**
 * Représente un point géographique (lat, lon) dans le champ "geometry" d'un élément Overpass.
 */
public class LatLon {
    public double lat;
    public double lon;
    
    /**
     * Constructeur vide, coordonnées à 0.
     */
    public LatLon() {
    	super();
    }
    /**
     * Construit un point à partir de sa latitude et longitude.
     * @param lat latitude
     * @param lon longitude
     */
    public LatLon(double lat, double lon) {
    	super();
        this.lat = lat;
        this.lon = lon;
    }
}