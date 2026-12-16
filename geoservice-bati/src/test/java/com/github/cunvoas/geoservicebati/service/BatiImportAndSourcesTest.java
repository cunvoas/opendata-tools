package com.github.cunvoas.geoservicebati.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository;
import com.github.cunvoas.geoservicebati.repo.TerritoireRepository;
import com.github.cunvoas.geoservicebati.service.BatiImportService.BuildingRecord;

/**
 * Tests des garde-fous de chargement (lot vide, découpage, sources BDNB et OSM).
 */
class BatiImportAndSourcesTest {

    /**
     * Un lot vide n'écrit rien et le découpage respecte la taille demandée.
     */
    @Test
    void emptyBatchIsIgnoredAndChunksAreBounded() {
        BatiBuildingRepository repo = mock(BatiBuildingRepository.class);
        BatiImportService service = new BatiImportService(repo);
        service.saveBatch(List.of());
        verify(repo, never()).saveBatch(org.mockito.ArgumentMatchers.anyList());

        List<Integer> items = List.of(1, 2, 3, 4, 5);
        List<List<Integer>> chunks = BatiImportService.chunks(items, 2);
        assertEquals(3, chunks.size());
        assertEquals(List.of(1, 2), chunks.get(0));
        assertEquals(List.of(5), chunks.get(2));
    }

    /**
     * Le chargement BDNB exige un répertoire configuré et un fichier présent.
     */
    @Test
    void bdnbImportRequiresConfiguredDirectoryAndExistingFile(@TempDir java.nio.file.Path dir) {
        BdnbImportService service = new BdnbImportService(mock(DataSource.class));
        ReflectionTestUtils.setField(service, "sourceDir", "");
        assertThrows(IllegalStateException.class, () -> service.importLot("75", "2026"));

        ReflectionTestUtils.setField(service, "sourceDir", dir.toString());
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.importLot("75", "2026"));
        assertTrue(ex.getMessage().contains("75.geojson"));
    }

    /**
     * L'acquisition OSM échoue explicitement si aucun département n'est trouvé.
     */
    @Test
    void osmAcquireFailsWhenNoDepartmentFound() {
        BatiProperties props = new BatiProperties();
        TerritoireRepository territoire = mock(TerritoireRepository.class);
        when(territoire.findDepartments("75")).thenReturn(List.of());
        OsmAcquisitionService service = new OsmAcquisitionService(props, territoire,
                mock(BatiImportService.class), mock(BatiBuildingRepository.class),
                org.springframework.web.client.RestClient.builder(),
                new tools.jackson.databind.ObjectMapper(),
                new HeightArbitrator("BDNB", 3.0));
        assertThrows(IllegalStateException.class, () -> service.acquireLot(1L, "75", "2026"));
    }
}
