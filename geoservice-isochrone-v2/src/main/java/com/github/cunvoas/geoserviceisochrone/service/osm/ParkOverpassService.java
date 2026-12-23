package com.github.cunvoas.geoserviceisochrone.service.osm;

import java.util.Date;
import java.util.List;

import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryCollection;
import org.locationtech.jts.geom.Polygon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationBatchJobService;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkArea;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcEtJardin;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcSourceEnum;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcStatusEnum;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParkOverpass;
import com.github.cunvoas.geoserviceisochrone.repo.GeometryQueryHelper;
import com.github.cunvoas.geoserviceisochrone.repo.ParkAreaRepository;
import com.github.cunvoas.geoserviceisochrone.repo.ParkTypeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.InseeCarre200mOnlyShapeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkJardinRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkOverpassRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Service de gestion des espaces verts Overpass (OpenStreetMap).
 *
 * <p>Fournit des méthodes de lecture des données brutes Overpass et d'intégration
 * dans le référentiel {@link ParcEtJardin}. L'intégration peut se faire par commune
 * (code INSEE), par EPCI ou pour les communes sans EPCI.
 * Les nouvelles entités sont créées avec {@link ParcSourceEnum#OSM_OVERPASS} et
 * {@link ParcStatusEnum#TO_QUALIFY}. Les entités existantes sont enrichies
 * (forme, surface) sans écraser les libellés saisis manuellement.</p>
 */
@Service
@Slf4j
public class ParkOverpassService {

    /** Accès aux données brutes Overpass (OSM). */
    private final ParkOverpassRepository parkOverpassRepository;

    /** Accès aux parcs et jardins du référentiel. */
    private final ParkJardinRepository parkJardinRepository;

    /** Accès aux communes pour la résidence INSEE -> City. */
    private final CityRepository cityRepository;

    /** Calcul de surface à partir d'une géométrie. */
    private final InseeCarre200mOnlyShapeRepository surfaceRepo;

    /** Accès aux zones de parc. */
    private final ParkAreaRepository parkAreaRepository;

    /** Accès aux types de parc. */
    private final ParkTypeRepository parkTypeRepository;

    /** File de végétation Copernicus. */
    private final VegetationBatchJobService vegetationBatchJobService;

    /**
     * Constructeur avec injection des dépendances.
     * @param parkOverpassRepository repository des données Overpass
     * @param parkJardinRepository    repository des parcs et jardins
     * @param cityRepository          repository des communes
     * @param surfaceRepo             repository de calcul de surface
     * @param parkAreaRepository      repository des zones de parc
     * @param parkTypeRepository      repository des types de parc
     * @param vegetationBatchJobService service de file de végétation
     */
    @Autowired
    public ParkOverpassService(ParkOverpassRepository parkOverpassRepository,
                               ParkJardinRepository parkJardinRepository,
                               CityRepository cityRepository,
                               InseeCarre200mOnlyShapeRepository surfaceRepo,
                               ParkAreaRepository parkAreaRepository,
                               ParkTypeRepository parkTypeRepository,
                               VegetationBatchJobService vegetationBatchJobService) {
        this.parkOverpassRepository = parkOverpassRepository;
        this.parkJardinRepository = parkJardinRepository;
        this.cityRepository = cityRepository;
        this.surfaceRepo = surfaceRepo;
        this.parkAreaRepository = parkAreaRepository;
        this.parkTypeRepository = parkTypeRepository;
        this.vegetationBatchJobService = vegetationBatchJobService;
    }

    /**
     * Retourne la liste des espaces Overpass pour un code INSEE donné.
     * @param inseeCode code INSEE de la commune
     * @return liste des {@link ParkOverpass} correspondants
     */
    public List<ParkOverpass> getVegetal(String inseeCode) {
        return parkOverpassRepository.findByInseeContains(inseeCode);
    }

    /**
     * Retourne les parcs Overpass intersectant un polygone géographique.
     * @param polygon polygone définissant la zone de recherche
     * @return liste des {@link ParkOverpass} dans la zone
     */
    public List<ParkOverpass> findAllParkByArea(Polygon polygon) {
        return parkOverpassRepository.findByMapArea(GeometryQueryHelper.toText(polygon));
    }

    /**
     * Intègre les données Overpass dans le référentiel pour une commune.
     *
     * <p>Pour chaque {@link ParkOverpass} de la commune :
     * <ul>
     *   <li>si un {@link ParcEtJardin} correspond spatialement existe → mise à jour (forme, surface, enrichissement)</li>
     *   <li>sinon → création d'un nouveau {@link ParcEtJardin} avec source {@link ParcSourceEnum#OSM_OVERPASS}</li>
     * </ul>
     * Les libellés existants (nom, quartier, type) sont conservés lors des mises à jour.</p>
     *
     * @param inseeCode code INSEE de la commune à traiter
     */
    @Transactional
    public IntegrationStats integrateByInsee(String inseeCode) {
        log.info("integrateByInsee: {}", inseeCode);
        City city = cityRepository.findByInseeCode(inseeCode);
        if (city == null) {
            log.warn("integrateByInsee: city not found for INSEE {}", inseeCode);
            return IntegrationStats.EMPTY;
        }

        List<ParkOverpass> overpassList = parkOverpassRepository.findByInsee(inseeCode);
        if (overpassList == null || overpassList.isEmpty()) {
            log.info("integrateByInsee: no Overpass data for INSEE {}", inseeCode);
            return IntegrationStats.EMPTY;
        }

        log.info("integrateByInsee: {} Overpass entries for INSEE {}",
                overpassList.size(), inseeCode);

        int created = 0;
        int matchedCount = 0;
        int vegetationQueued = 0;
        for (ParkOverpass overpass : overpassList) {
            ParcEtJardin matched = findMatching(overpass.getShape());
            ParcEtJardin pj;
            if (matched != null) {
                pj = updateFromOverpass(matched, overpass);
                matchedCount++;
            } else {
                pj = createFromOverpass(overpass, city);
                created++;
            }
            if (ensureParkAreaAndEnqueue(pj)) {
                vegetationQueued++;
            }
        }
        return new IntegrationStats(created, matchedCount, vegetationQueued);
    }

    /**
     * Compteurs d'une intégration de commune.
     * @param created parcs créés
     * @param matched parcs existants repris
     * @param vegetationQueued demandes de végétation déposées
     */
    public record IntegrationStats(int created, int matched, int vegetationQueued) {
        public static final IntegrationStats EMPTY = new IntegrationStats(0, 0, 0);
    }

    /**
     * Intègre les données Overpass pour toutes les communes d'un EPCI.
     * Délègue le traitement de chaque commune à {@link #integrateByInsee(String)}.
     * @param epciId identifiant de la communauté de communes (EPCI)
     */
    @Transactional
    public void integrateByEpci(Long epciId) {
        log.info("integrateByEpci: {}", epciId);
        if (Long.valueOf(1L).equals(epciId)) {
            log.info("integrateByEpci: EPCI 1 (MEL) ignoré");
            return;
        }
        List<City> cities = cityRepository.findByCommunauteCommuneId(epciId);
        for (City city : cities) {
            integrateByInsee(city.getInseeCode());
        }
    }

    /**
     * Intègre les données Overpass pour les communes sans EPCI.
     * Ces communes n'appartiennent à aucune communauté de communes.
     */
    @Transactional
    public void integrateCitiesWithoutEpci() {
        log.info("integrateCitiesWithoutEpci");
        List<City> cities = cityRepository.findByCommunauteCommuneIsNull();
        for (City city : cities) {
            integrateByInsee(city.getInseeCode());
        }
    }

    /**
     * Recherche un {@link ParcEtJardin} existant dont le contour ou le point
     * intersecte la géométrie Overpass, même si les formes diffèrent.
     * @param overpassShape géométrie de l'élément Overpass
     * @return le {@link ParcEtJardin} correspondant, ou {@code null} si aucun
     */
    private ParcEtJardin findMatching(Geometry overpassShape) {
        if (overpassShape == null) {
            return null;
        }
        List<ParcEtJardin> matches = parkJardinRepository.findByArea(overpassShape);
        if (matches == null || matches.isEmpty()) {
            return null;
        }
        return matches.get(0);
    }

    /**
     * Crée un nouveau {@link ParcEtJardin} à partir des données Overpass.
     * Les champs géométriques (contour, coordonnée) et descriptifs (nom, surface, horaires)
     * sont initialisés depuis l'entité Overpass. La source est fixée à {@link ParcSourceEnum#OSM_OVERPASS}.
     * @param overpass données source Overpass
     * @param city     commune de rattachement
     */
    private ParcEtJardin createFromOverpass(ParkOverpass overpass, City city) {
        log.info("createFromOverpass: {} in {}", overpass.getName(), city.getInseeCode());
        ParcEtJardin pj = new ParcEtJardin();
        pj.setSource(ParcSourceEnum.OSM);
        pj.setStatus(ParcStatusEnum.TO_QUALIFY);
        pj.setCommune(city);
        pj.setName(overpass.getName());
        pj.setContour(overpass.getShape());
        if (overpass.getShape() != null) {
            pj.setCoordonnee(overpass.getShape().getCentroid());
        }
        pj.setSurface(overpass.getSurface());
        if (overpass.getShape() != null) {
            Long s = surfaceRepo.getSurface(overpass.getShape());
            if (s != null) {
                pj.setSurfaceContour(s.doubleValue());
            }
        }
        if (overpass.getOpeningHours() != null) {
            pj.setEtatOuverture(overpass.getOpeningHours());
        }
        return parkJardinRepository.saveAndFlush(pj);
    }

    /**
     * Met à jour un {@link ParcEtJardin} existant avec les données Overpass.
     *
     * <p>Règles de mise à jour :
     * <ul>
     *   <li>si le parc n'a pas de contour (point seul) → recopie la forme Overpass</li>
     *   <li>si le parc n'a pas de surface → recopie la surface Overpass</li>
     *   <li>si le libellé contient "Parcs OSM (Overpass)" → passe le statut à {@link ParcStatusEnum#TO_QUALIFY}</li>
     *   <li>les autres libellés (nom, quartier, type) sont conservés</li>
     * </ul>
     * </p>
     * @param pj      le parc existant à mettre à jour
     * @param overpass les données Overpass sources
     */
    private ParcEtJardin updateFromOverpass(ParcEtJardin pj, ParkOverpass overpass) {
        boolean changed = false;

        if (pj.getContour() == null && overpass.getShape() != null) {
            log.info("updateFromOverpass: adding contour to park {}", pj.getId());
            pj.setContour(overpass.getShape());
            pj.setCoordonnee(overpass.getShape().getCentroid());
            changed = true;
        }

        if (pj.getSource() ==null ) {
        	pj.setSource(ParcSourceEnum.OSM);
        }
        
        if (pj.getSurface() == null && overpass.getSurface() != null) {
            pj.setSurface(overpass.getSurface());
            changed = true;
        }

        if (changed && pj.getContour() != null) {
            Long s = surfaceRepo.getSurface(pj.getContour());
            if (s != null) {
                pj.setSurfaceContour(s.doubleValue());
            }
        }

        if (overpass.getOpeningHours() != null && pj.getEtatOuverture() == null) {
            pj.setEtatOuverture(overpass.getOpeningHours());
            changed = true;
        }

        if (pj.getName() != null && pj.getName().contains("Parcs OSM (Overpass)")) {
            pj.setStatus(ParcStatusEnum.TO_QUALIFY);
            changed = true;
        }

        if (changed) {
            log.info("updateFromOverpass: saving updated park {}", pj.getId());
            pj = parkJardinRepository.saveAndFlush(pj);
        }
        return pj;
    }

    /**
     * Crée la zone de parc manquante à partir du contour du parc puis met la végétation en file.
     * Ne remplace jamais un polygone existant.
     * @param pj parc intégré
     * @return vrai si une demande de végétation a été déposée
     */
    private boolean ensureParkAreaAndEnqueue(ParcEtJardin pj) {
        Polygon polygon = toParkPolygon(pj.getContour());
        ParkArea area = parkAreaRepository.findByIdParcEtJardin(pj.getId());
        if (area == null) {
            if (polygon == null) {
                log.warn("ensureParkAreaAndEnqueue: no polygon for park {}", pj.getId());
                return false;
            }
            area = new ParkArea();
            area.setIdParcEtJardin(pj.getId());
            area.setName(pj.getName());
            area.setBlock(pj.getQuartier());
            Long idType = pj.getTypeId() != null ? pj.getTypeId() : 1L;
            area.setType(parkTypeRepository.getReferenceById(idType));
            area.setOmsCustom(pj.getOmsCustom());
            area.setPolygon(polygon);
            area.setPoint(pj.getCoordonnee() != null ? pj.getCoordonnee() : polygon.getCentroid());
            area.setUpdated(new Date());
            area = parkAreaRepository.saveAndFlush(area);
        } else if (area.getPolygon() == null && polygon != null) {
            area.setPolygon(polygon);
            if (area.getPoint() == null) {
                area.setPoint(pj.getCoordonnee() != null ? pj.getCoordonnee() : polygon.getCentroid());
            }
            area.setUpdated(new Date());
            area = parkAreaRepository.saveAndFlush(area);
        }

        if (pj.getContour() != null) {
            return vegetationBatchJobService.requestForParc(pj.getId());
        }
        return false;
    }

    /**
     * Convertit une géométrie en polygone unique : garde le plus grand polygone
     * d'un MultiPolygon ou d'une GeometryCollection.
     * @param geometry géométrie source
     * @return polygone ou null si aucun polygone exploitable
     */
    private Polygon toParkPolygon(Geometry geometry) {
        if (geometry == null) {
            return null;
        }
        if (geometry instanceof Polygon polygon) {
            return polygon;
        }
        if (!(geometry instanceof GeometryCollection collection)) {
            return null;
        }
        Polygon largest = null;
        for (int i = 0; i < collection.getNumGeometries(); i++) {
            Polygon candidate = toParkPolygon(collection.getGeometryN(i));
            if (candidate != null && (largest == null || candidate.getArea() > largest.getArea())) {
                largest = candidate;
            }
        }
        return largest;
    }
}
