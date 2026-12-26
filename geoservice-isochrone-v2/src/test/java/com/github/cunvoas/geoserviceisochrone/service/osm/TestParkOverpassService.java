package com.github.cunvoas.geoserviceisochrone.service.osm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import com.github.cunvoas.geoserviceisochrone.TestBaseUnit;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationBatchJobService;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkArea;
import com.github.cunvoas.geoserviceisochrone.model.isochrone.ParkType;
import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParcEtJardin;
import com.github.cunvoas.geoserviceisochrone.model.opendata.ParkOverpass;
import com.github.cunvoas.geoserviceisochrone.repo.ParkAreaRepository;
import com.github.cunvoas.geoserviceisochrone.repo.ParkTypeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.InseeCarre200mOnlyShapeRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkJardinRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.ParkOverpassRepository;
import com.github.cunvoas.geoserviceisochrone.service.osm.ParkOverpassService;

@DisplayName("ParkOverpassService")
class TestParkOverpassService extends TestBaseUnit {

    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final String INSEE = "31555";

    @Mock private ParkOverpassRepository parkOverpassRepository;
    @Mock private ParkJardinRepository parkJardinRepository;
    @Mock private CityRepository cityRepository;
    @Mock private InseeCarre200mOnlyShapeRepository surfaceRepo;
    @Mock private ParkAreaRepository parkAreaRepository;
    @Mock private ParkTypeRepository parkTypeRepository;
    @Mock private VegetationBatchJobService vegetationBatchJobService;

    @InjectMocks private ParkOverpassService service;

    private City city() {
        City city = new City();
        city.setId(1L);
        city.setInseeCode(INSEE);
        city.setName("Toulouse");
        return city;
    }

    private ParkOverpass overpass(Polygon polygon) {
        ParkOverpass overpass = new ParkOverpass();
        overpass.setId(10L);
        overpass.setName("Jardin");
        overpass.setShape(polygon);
        return overpass;
    }

    private Polygon square(double x, double y, double size) {
        return FACTORY.createPolygon(new Coordinate[] {
                new Coordinate(x, y), new Coordinate(x + size, y),
                new Coordinate(x + size, y + size), new Coordinate(x, y + size),
                new Coordinate(x, y)
        });
    }

    private void stubSavedParkAndArea() {
        when(parkJardinRepository.saveAndFlush(any(ParcEtJardin.class))).thenAnswer(inv -> {
            ParcEtJardin pj = inv.getArgument(0);
            if (pj.getId() == null) {
                pj.setId(100L);
            }
            return pj;
        });
        when(parkAreaRepository.saveAndFlush(any(ParkArea.class))).thenAnswer(inv -> inv.getArgument(0));
        when(parkTypeRepository.getReferenceById(anyLong())).thenReturn(new ParkType());
    }

    @Test
    void integrateByInsee_createsParkAreaAndEnqueuesVegetation() {
        Polygon shape = square(1.0, 1.0, 0.1);
        when(cityRepository.findByInseeCode(INSEE)).thenReturn(city());
        when(parkOverpassRepository.findByInsee(INSEE)).thenReturn(List.of(overpass(shape)));
        when(parkJardinRepository.findByArea(any(Geometry.class))).thenReturn(List.of());
        when(surfaceRepo.getSurface(any())).thenReturn(100L);
        when(parkAreaRepository.findByIdParcEtJardin(100L)).thenReturn(null);
        stubSavedParkAndArea();

        service.integrateByInsee(INSEE);

        ArgumentCaptor<ParkArea> areaCaptor = ArgumentCaptor.forClass(ParkArea.class);
        verify(parkAreaRepository).saveAndFlush(areaCaptor.capture());
        ParkArea area = areaCaptor.getValue();
        assertEquals(100L, area.getIdParcEtJardin());
        assertEquals("Jardin", area.getName());
        assertNotNull(area.getPolygon());
        assertEquals(shape.getArea(), area.getPolygon().getArea(), 0.000001);
        verify(vegetationBatchJobService).requestForParc(100L);
    }

    @Test
    void integrateByInsee_keepsLargestPolygonFromMultiPolygon() {
        Polygon small = square(1.0, 1.0, 0.1);
        Polygon large = square(3.0, 3.0, 0.3);
        MultiPolygon multi = FACTORY.createMultiPolygon(new Polygon[] { small, large });
        ParkOverpass overpass = overpass(small);
        overpass.setShape(multi);
        when(cityRepository.findByInseeCode(INSEE)).thenReturn(city());
        when(parkOverpassRepository.findByInsee(INSEE)).thenReturn(List.of(overpass));
        when(parkJardinRepository.findByArea(any(Geometry.class))).thenReturn(List.of());
        when(surfaceRepo.getSurface(any())).thenReturn(100L);
        when(parkAreaRepository.findByIdParcEtJardin(100L)).thenReturn(null);
        stubSavedParkAndArea();

        service.integrateByInsee(INSEE);

        ArgumentCaptor<ParkArea> areaCaptor = ArgumentCaptor.forClass(ParkArea.class);
        verify(parkAreaRepository).saveAndFlush(areaCaptor.capture());
        assertEquals(large.getArea(), areaCaptor.getValue().getPolygon().getArea(), 0.000001);
    }

    @Test
    void integrateByInsee_doesNotOverwriteExistingParkAreaPolygon() {
        Polygon shape = square(1.0, 1.0, 0.1);
        ParcEtJardin existing = new ParcEtJardin();
        existing.setId(42L);
        existing.setName("Existant");
        existing.setContour(shape);
        existing.setCoordonnee(shape.getCentroid());
        existing.setSource(com.github.cunvoas.geoserviceisochrone.model.opendata.ParcSourceEnum.OSM);
        ParkArea existingArea = new ParkArea();
        existingArea.setId(7L);
        existingArea.setIdParcEtJardin(42L);
        existingArea.setPolygon(square(9.0, 9.0, 0.2));

        Polygon differentShape = square(1.05, 1.05, 0.1);
        when(cityRepository.findByInseeCode(INSEE)).thenReturn(city());
        when(parkOverpassRepository.findByInsee(INSEE)).thenReturn(List.of(overpass(differentShape)));
        when(parkJardinRepository.findByArea(any(Geometry.class))).thenReturn(List.of(existing));
        when(parkAreaRepository.findByIdParcEtJardin(42L)).thenReturn(existingArea);

        service.integrateByInsee(INSEE);

        verify(parkJardinRepository, never()).saveAndFlush(any(ParcEtJardin.class));
        verify(parkAreaRepository, never()).saveAndFlush(any(ParkArea.class));
        verify(vegetationBatchJobService).requestForParc(42L);
    }

    @Test
    void integrateByInsee_skipsParkAreaAndVegetationWhenNoGeometry() {
        ParkOverpass overpass = overpass(null);
        when(cityRepository.findByInseeCode(INSEE)).thenReturn(city());
        when(parkOverpassRepository.findByInsee(INSEE)).thenReturn(List.of(overpass));
        when(parkJardinRepository.findByArea(any(Geometry.class))).thenReturn(List.of());
        when(parkJardinRepository.saveAndFlush(any(ParcEtJardin.class))).thenAnswer(inv -> {
            ParcEtJardin pj = inv.getArgument(0);
            pj.setId(101L);
            return pj;
        });
        when(parkAreaRepository.findByIdParcEtJardin(101L)).thenReturn(null);

        service.integrateByInsee(INSEE);

        verify(parkAreaRepository, never()).saveAndFlush(any(ParkArea.class));
        verify(vegetationBatchJobService, never()).requestForParc(anyLong());
    }
}
