package com.github.cunvoas.geoservicebati.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository;
import com.github.cunvoas.geoservicebati.repo.BatiBuildingRepository.BuildingRow;

import lombok.RequiredArgsConstructor;

/**
 * Persistance massive du bâti par lots (JdbcTemplate batchUpdate), sans insert ligne à ligne JPA.
 */
@Service
@RequiredArgsConstructor
public class BatiImportService {

    private final BatiBuildingRepository buildingRepository;

    public void saveBatch(List<BuildingRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        buildingRepository.saveBatch(records);
    }

    public List<BuildingRow> findByLot(String lot, String millesime) {
        return buildingRepository.findByLot(lot, millesime);
    }

    public boolean hasAny(String lot) {
        return buildingRepository.hasAny(lot);
    }

    public record BuildingRecord(String source, String idSource, String lot, String millesime,
            String wkt, BigDecimal heightM, Integer levels,
            com.github.cunvoas.geoservicebati.model.HeightSourceEnum heightSource,
            BigDecimal rawBdnbHeight, Integer rawBdnbLevels,
            BigDecimal rawOsmHeight, Integer rawOsmLevels) {
    }

    /**
     * Découpe une liste en lots bornés pour l'écriture par batch.
     */
    public static <T> List<List<T>> chunks(List<T> items, int size) {
        List<List<T>> result = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) {
            result.add(new ArrayList<>(items.subList(i, Math.min(items.size(), i + size))));
        }
        return result;
    }
}
