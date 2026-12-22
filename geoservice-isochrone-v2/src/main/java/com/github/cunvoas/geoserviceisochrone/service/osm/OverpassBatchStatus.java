package com.github.cunvoas.geoserviceisochrone.service.osm;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * Suivi en mémoire du batch Overpass, exposé à l'administration par l'API de statut.
 */
@Data
public class OverpassBatchStatus {

    public enum Phase { IDLE, RUNNING, DONE, FAILED }

    private Phase phase = Phase.IDLE;
    private boolean running;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private LocalDateTime updatedAt;
    private int totalCities;
    private int processedCities;
    private int errors;
    private String currentInsee;
    private String currentCity;
    private long parksCreated;
    private long parksMatched;
    private long vegetationQueued;
    private String message;
    private String lastError;

    /**
     * Réinitialise le statut pour un nouveau lancement.
     */
    public synchronized void start() {
        phase = Phase.RUNNING;
        running = true;
        startedAt = LocalDateTime.now();
        updatedAt = startedAt;
        finishedAt = null;
        totalCities = 0;
        processedCities = 0;
        errors = 0;
        currentInsee = null;
        currentCity = null;
        parksCreated = 0;
        parksMatched = 0;
        vegetationQueued = 0;
        lastError = null;
        message = "Préparation…";
    }

    /**
     * Définit le nombre total de communes à traiter.
     * @param total total
     */
    public synchronized void prepare(int total) {
        totalCities = total;
        message = "Traitement en cours";
        updatedAt = LocalDateTime.now();
    }

    /**
     * Signale la commune en cours.
     * @param index index courant (0-based)
     * @param total total
     * @param insee code INSEE
     * @param name nom de la commune
     */
    public synchronized void cityStarted(int index, int total, String insee, String name) {
        totalCities = total;
        processedCities = index;
        currentInsee = insee;
        currentCity = name;
        updatedAt = LocalDateTime.now();
    }

    /**
     * Signale la fin de la commune en cours.
     */
    public synchronized void cityFinished() {
        processedCities++;
        currentInsee = null;
        currentCity = null;
        updatedAt = LocalDateTime.now();
    }

    /**
     * Cumule les compteurs d'une commune.
     * @param created parcs créés
     * @param matched parcs existants repris
     * @param vegetation demandes de végétation déposées
     */
    public synchronized void addParks(long created, long matched, long vegetation) {
        parksCreated += created;
        parksMatched += matched;
        vegetationQueued += vegetation;
        updatedAt = LocalDateTime.now();
    }

    /**
     * Enregistre une erreur de commune sans arrêter le batch.
     * @param insee code INSEE
     * @param error message d'erreur
     */
    public synchronized void cityError(String insee, String error) {
        errors++;
        lastError = insee + " : " + error;
        updatedAt = LocalDateTime.now();
    }

    /**
     * Clôture le batch en succès.
     */
    public synchronized void finish() {
        running = false;
        phase = Phase.DONE;
        finishedAt = LocalDateTime.now();
        currentInsee = null;
        currentCity = null;
        message = "Terminé";
        updatedAt = finishedAt;
    }

    /**
     * Clôture le batch en échec.
     * @param error message d'erreur
     */
    public synchronized void fail(String error) {
        running = false;
        phase = Phase.FAILED;
        finishedAt = LocalDateTime.now();
        currentInsee = null;
        currentCity = null;
        lastError = error;
        message = "Échec : " + error;
        updatedAt = finishedAt;
    }

    /**
     * Copie indépendante pour la sérialisation HTTP.
     * @return copie du statut
     */
    public synchronized OverpassBatchStatus copy() {
        OverpassBatchStatus copy = new OverpassBatchStatus();
        copy.phase = phase;
        copy.running = running;
        copy.startedAt = startedAt;
        copy.finishedAt = finishedAt;
        copy.updatedAt = updatedAt;
        copy.totalCities = totalCities;
        copy.processedCities = processedCities;
        copy.errors = errors;
        copy.currentInsee = currentInsee;
        copy.currentCity = currentCity;
        copy.parksCreated = parksCreated;
        copy.parksMatched = parksMatched;
        copy.vegetationQueued = vegetationQueued;
        copy.message = message;
        copy.lastError = lastError;
        return copy;
    }
}
