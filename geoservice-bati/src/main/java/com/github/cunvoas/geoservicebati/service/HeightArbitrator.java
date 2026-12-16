package com.github.cunvoas.geoservicebati.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.github.cunvoas.geoservicebati.config.BatiProperties;
import com.github.cunvoas.geoservicebati.model.HeightSourceEnum;

/**
 * Arbitrage des hauteurs entre sources (D07) :
 * précédence configurable BDNB/OSM, heuristique {@code niveaux × ~3 m} documentée,
 * absence = {@code null} + {@link HeightSourceEnum#ABSENT}, jamais 0 m.
 */
@Service
public class HeightArbitrator {

    private final HeightSourceEnum precedence;
    private final double metersPerLevel;

    /**
     * Construit l'arbitre à partir de la configuration applicative.
     *
     * @param properties propriétés de hauteur (précédence et coefficient heuristique)
     */
    @Autowired
    public HeightArbitrator(BatiProperties properties) {
        this.precedence = "OSM".equalsIgnoreCase(properties.getHeight().getPrecedence())
                ? HeightSourceEnum.OSM : HeightSourceEnum.BDNB;
        this.metersPerLevel = properties.getHeight().getHeuristicMetersPerLevel();
    }

    /**
     * Construit l'arbitre avec une précédence et un coefficient explicites (tests).
     *
     * @param precedence {@code BDNB} ou {@code OSM}
     * @param metersPerLevel mètres par niveau pour l'heuristique
     */
    public HeightArbitrator(String precedence, double metersPerLevel) {
        this.precedence = "OSM".equalsIgnoreCase(precedence) ? HeightSourceEnum.OSM : HeightSourceEnum.BDNB;
        this.metersPerLevel = metersPerLevel;
    }

    /**
     * @param bdnbHeight hauteur BDNB brute (m), nullable
     * @param bdnbLevels niveaux BDNB, nullable
     * @param osmHeight hauteur OSM brute (m), nullable
     * @param osmLevels niveaux OSM, nullable
     * @return hauteur arbitrée avec provenance
     */
    public ArbitratedHeight arbitrate(Double bdnbHeight, Integer bdnbLevels,
            Double osmHeight, Integer osmLevels) {
        boolean bdnbFirst = precedence == HeightSourceEnum.BDNB;
        Double first = bdnbFirst ? bdnbHeight : osmHeight;
        Integer firstLevels = bdnbFirst ? bdnbLevels : osmLevels;
        HeightSourceEnum firstName = precedence;
        Double second = bdnbFirst ? osmHeight : bdnbHeight;
        Integer secondLevels = bdnbFirst ? osmLevels : bdnbLevels;
        HeightSourceEnum secondName = bdnbFirst ? HeightSourceEnum.OSM : HeightSourceEnum.BDNB;

        Integer levels = positiveLevels(firstLevels) != null ? firstLevels
                : positiveLevels(secondLevels) != null ? secondLevels : null;

        Double raw = positiveHeight(first);
        if (raw != null) {
            return new ArbitratedHeight(round(raw), levels, firstName);
        }
        raw = positiveHeight(second);
        if (raw != null) {
            return new ArbitratedHeight(round(raw), levels, secondName);
        }
        Integer usableLevels = positiveLevels(levels);
        if (usableLevels != null) {
            return new ArbitratedHeight(round(usableLevels * metersPerLevel), levels,
                    HeightSourceEnum.HEURISTIQUE);
        }
        return new ArbitratedHeight(null, null, HeightSourceEnum.ABSENT);
    }

    /**
     * Retient une hauteur strictement positive, sinon null.
     *
     * @param value hauteur brute
     * @return hauteur valide ou null
     */
    private static Double positiveHeight(Double value) {
        return value != null && value > 0 ? value : null;
    }

    /**
     * Retient un nombre de niveaux strictement positif, sinon null.
     *
     * @param value niveaux bruts
     * @return niveaux valides ou null
     */
    private static Integer positiveLevels(Integer value) {
        return value != null && value > 0 ? value : null;
    }

    /**
     * Arrondit une hauteur à deux décimales.
     *
     * @param value valeur en mètres
     * @return valeur arrondie
     */
    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Résultat d'arbitrage d'une hauteur.
     *
     * @param heightM hauteur retenue en mètres (nullable si absente)
     * @param levels nombre de niveaux retenu (nullable)
     * @param source provenance retenue
     */
    public record ArbitratedHeight(BigDecimal heightM, Integer levels, HeightSourceEnum source) {
    }
}
