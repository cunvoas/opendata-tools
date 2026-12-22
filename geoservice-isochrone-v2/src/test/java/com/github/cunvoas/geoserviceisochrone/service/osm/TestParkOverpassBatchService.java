package com.github.cunvoas.geoserviceisochrone.service.osm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.domain.Sort;

import com.github.cunvoas.geoserviceisochrone.model.opendata.City;
import com.github.cunvoas.geoserviceisochrone.model.opendata.CommunauteCommune;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CityRepository;
import com.github.cunvoas.geoserviceisochrone.repo.reference.CommunauteCommuneRepository;
import com.github.cunvoas.geoserviceisochrone.service.osm.OverpassBatchStatus;
import com.github.cunvoas.geoserviceisochrone.service.osm.ParkOverpassBatchService;
import com.github.cunvoas.geoserviceisochrone.service.osm.ParkOverpassService;

@DisplayName("ParkOverpassBatchService")
class TestParkOverpassBatchService {

    private City city(Long id, String name, String insee) {
        City city = new City();
        city.setId(id);
        city.setName(name);
        city.setInseeCode(insee);
        return city;
    }

    private CommunauteCommune epci(Long id, String name) {
        CommunauteCommune epci = new CommunauteCommune();
        epci.setId(id);
        epci.setName(name);
        return epci;
    }

    @Test
    void run_ordersPriorityCitiesThenEpcisThenCitiesWithoutEpci() {
        ParkOverpassService parkOverpassService = mock(ParkOverpassService.class);
        CommunauteCommuneRepository epciRepo = mock(CommunauteCommuneRepository.class);
        CityRepository cityRepo = mock(CityRepository.class);

        when(epciRepo.findAll(any(Sort.class))).thenReturn(List.of(
                epci(1L, "MEL"), epci(2L, "Alpha"), epci(3L, "Beta")));
        when(cityRepo.findByCommunauteCommuneId(1L)).thenReturn(List.of(city(9L, "Lille", "59350")));
        when(cityRepo.findByCommunauteCommuneId(2L)).thenReturn(List.of(
                city(10L, "Toulouse", "31555"),
                city(11L, "Aaa", "11111"),
                city(12L, "Bbb", "22222")));
        when(cityRepo.findByCommunauteCommuneId(3L)).thenReturn(List.of(city(20L, "Ccc", "33333")));
        when(cityRepo.findByCommunauteCommuneIsNull()).thenReturn(List.of(
                city(30L, "Zzz", "99999"),
                city(31L, "Ddd", "44444")));
        when(parkOverpassService.integrateByInsee("31555"))
                .thenReturn(new ParkOverpassService.IntegrationStats(1, 2, 3));

        ParkOverpassBatchService service =
                new ParkOverpassBatchService(parkOverpassService, epciRepo, cityRepo, Runnable::run);
        service.run();

        InOrder order = inOrder(parkOverpassService);
        order.verify(parkOverpassService).integrateByInsee("44109");
        order.verify(parkOverpassService).integrateByInsee("31555");
        order.verify(parkOverpassService).integrateByInsee("69381");
        order.verify(parkOverpassService).integrateByInsee("69382");
        order.verify(parkOverpassService).integrateByInsee("69383");
        order.verify(parkOverpassService).integrateByInsee("69384");
        order.verify(parkOverpassService).integrateByInsee("69385");
        order.verify(parkOverpassService).integrateByInsee("69386");
        order.verify(parkOverpassService).integrateByInsee("69387");
        order.verify(parkOverpassService).integrateByInsee("69388");
        order.verify(parkOverpassService).integrateByInsee("11111");
        order.verify(parkOverpassService).integrateByInsee("22222");
        order.verify(parkOverpassService).integrateByInsee("33333");
        order.verify(parkOverpassService).integrateByInsee("44444");
        order.verify(parkOverpassService).integrateByInsee("99999");
        verify(parkOverpassService, never()).integrateByInsee("59350");
        assertEquals(OverpassBatchStatus.Phase.DONE, service.getStatus().getPhase());
        assertEquals(15, service.getStatus().getProcessedCities());
        assertEquals(1, service.getStatus().getParksCreated());
        assertEquals(2, service.getStatus().getParksMatched());
        assertEquals(3, service.getStatus().getVegetationQueued());
    }

    @Test
    void run_continuesAfterCityFailure() {
        ParkOverpassService parkOverpassService = mock(ParkOverpassService.class);
        CommunauteCommuneRepository epciRepo = mock(CommunauteCommuneRepository.class);
        CityRepository cityRepo = mock(CityRepository.class);
        when(epciRepo.findAll(any(Sort.class))).thenReturn(List.of());
        when(cityRepo.findByCommunauteCommuneIsNull()).thenReturn(List.of());
        doThrow(new IllegalStateException("boom")).when(parkOverpassService).integrateByInsee("31555");

        new ParkOverpassBatchService(parkOverpassService, epciRepo, cityRepo, Runnable::run).run();

        verify(parkOverpassService).integrateByInsee("44109");
        verify(parkOverpassService).integrateByInsee("31555");
        verify(parkOverpassService).integrateByInsee("69388");
    }

    @Test
    void start_rejectsConcurrentRun() {
        ParkOverpassService parkOverpassService = mock(ParkOverpassService.class);
        CommunauteCommuneRepository epciRepo = mock(CommunauteCommuneRepository.class);
        CityRepository cityRepo = mock(CityRepository.class);
        AtomicReference<Runnable> submitted = new AtomicReference<>();
        Executor executor = submitted::set;

        ParkOverpassBatchService service =
                new ParkOverpassBatchService(parkOverpassService, epciRepo, cityRepo, executor);

        assertTrue(service.start());
        assertFalse(service.start());
    }
}
