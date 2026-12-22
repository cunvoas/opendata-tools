package com.github.cunvoas.geoserviceisochrone.service.osm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CommunauteCommuneRepository;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Orchestre l'intégration Overpass sur tout le référentiel : villes prioritaires,
 * puis EPCI par ordre alphabétique, puis communes sans EPCI.
 */
@Service
@Slf4j
public class ParkOverpassBatchService {

    /** Toulouse, Lyon, Nantes. */
    static final List<String> PRIORITY_INSEES = List.of("31555", "69123", "44109");

    private final ParkOverpassService parkOverpassService;
    private final CommunauteCommuneRepository communauteCommuneRepository;
    private final CityRepository cityRepository;
    private final Executor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final OverpassBatchStatus status = new OverpassBatchStatus();

    /**
     * Constructeur Spring avec exécuteur dédié pour ne pas bloquer les autres tâches asynchrones.
     */
    @Autowired
    public ParkOverpassBatchService(ParkOverpassService parkOverpassService,
                                    CommunauteCommuneRepository communauteCommuneRepository,
                                    CityRepository cityRepository) {
        this(parkOverpassService, communauteCommuneRepository, cityRepository,
                Executors.newSingleThreadExecutor(r -> {
                    Thread thread = new Thread(r, "overpass-batch");
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    ParkOverpassBatchService(ParkOverpassService parkOverpassService,
                             CommunauteCommuneRepository communauteCommuneRepository,
                             CityRepository cityRepository,
                             Executor executor) {
        this.parkOverpassService = parkOverpassService;
        this.communauteCommuneRepository = communauteCommuneRepository;
        this.cityRepository = cityRepository;
        this.executor = executor;
    }

    /**
     * Démarre le batch en tâche de fond.
     * @return true si demarré, false si un batch est déjà en cours
     */
    public boolean start() {
        if (!running.compareAndSet(false, true)) {
            log.warn("Batch Overpass déjà en cours");
            return false;
        }
        status.start();
        try {
            executor.execute(() -> {
                try {
                    run();
                } catch (RuntimeException e) {
                    log.error("Échec du batch Overpass", e);
                } finally {
                    running.set(false);
                }
            });
        } catch (RuntimeException e) {
            running.set(false);
            status.fail(e.getMessage());
            throw e;
        }
        return true;
    }

    /**
     * Retourne une copie du statut d'avancement.
     * @return statut courant
     */
    public OverpassBatchStatus getStatus() {
        return status.copy();
    }

    /**
     * Exécute le batch complet.
     */
    void run() {
        if (!status.isRunning()) {
            status.start();
        }
        log.info("Début du batch Overpass");
        try {
            List<CityTarget> targets = buildTargets();
            status.prepare(targets.size());
            for (int i = 0; i < targets.size(); i++) {
                CityTarget target = targets.get(i);
                status.cityStarted(i, targets.size(), target.inseeCode(), target.name());
                try {
                    ParkOverpassService.IntegrationStats stats =
                            parkOverpassService.integrateByInsee(target.inseeCode());
                    if (stats != null) {
                        status.addParks(stats.created(), stats.matched(), stats.vegetationQueued());
                    }
                } catch (RuntimeException e) {
                    log.error("Échec de l'intégration Overpass pour le code INSEE {}",
                            target.inseeCode(), e);
                    status.cityError(target.inseeCode(), e.getMessage());
                }
                status.cityFinished();
            }
            status.finish();
        } catch (RuntimeException e) {
            status.fail(e.getMessage());
            throw e;
        } finally {
            log.info("Fin du batch Overpass");
        }
    }

    private List<CityTarget> buildTargets() {
        List<CityTarget> targets = new ArrayList<>();
        Set<String> processed = new HashSet<>();

        
        // process ces villes en 1ers
        addPriority(targets, processed, "44109", "Nantes");
        addPriority(targets, processed, "31555", "Toulouse");
        addPriority(targets, processed, "69381", "LYON 01");
        addPriority(targets, processed, "69382", "LYON 02");
        addPriority(targets, processed, "69383", "LYON 03");
        addPriority(targets, processed, "69384", "LYON 04");
        addPriority(targets, processed, "69385", "LYON 05");
        addPriority(targets, processed, "69386", "LYON 06");
        addPriority(targets, processed, "69387", "LYON 07");
        addPriority(targets, processed, "69388", "LYON 08");

        
        List<CommunauteCommune> epcis = communauteCommuneRepository
                .findAll(Sort.by(Sort.Direction.ASC, "name"));
        for (CommunauteCommune epci : epcis) {
            if (Long.valueOf(1L).equals(epci.getId())) {
                log.info("Batch Overpass : EPCI 1 (MEL) ignoré");
                continue;
            }
            for (City city : cityRepository.findByCommunauteCommuneId(epci.getId())) {
                if (city.getInseeCode() != null && processed.add(city.getInseeCode())) {
                    targets.add(new CityTarget(city.getInseeCode(), city.getName()));
                }
            }
        }

        List<City> withoutEpci = new ArrayList<>(cityRepository.findByCommunauteCommuneIsNull());
        withoutEpci.sort(Comparator.comparing(City::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        for (City city : withoutEpci) {
            if (city.getInseeCode() != null && processed.add(city.getInseeCode())) {
                targets.add(new CityTarget(city.getInseeCode(), city.getName()));
            }
        }
        return targets;
    }

    private void addPriority(List<CityTarget> targets, Set<String> processed,
                             String inseeCode, String name) {
        City city = cityRepository.findByInseeCode(inseeCode);
        if (city == null) {
            city = cityRepository.findFirstByNameIgnoreCase(name);
        }
        String resolvedInsee = city != null && city.getInseeCode() != null ? city.getInseeCode() : inseeCode;
        if (processed.add(resolvedInsee)) {
            String resolvedName = city != null && city.getName() != null ? city.getName() : name;
            targets.add(new CityTarget(resolvedInsee, resolvedName));
        }
    }

    @PreDestroy
    public void shutdown() {
        if (executor instanceof java.util.concurrent.ExecutorService service) {
            service.shutdownNow();
        }
    }

    private record CityTarget(String inseeCode, String name) {
    }
}
