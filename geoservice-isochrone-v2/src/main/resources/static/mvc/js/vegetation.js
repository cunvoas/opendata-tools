/**
 * Évaluation de végétation utilisée pour l'affichage public (miroir de
 * geoservice-map-vue3/src/utils/vegetation.js).
 * Exposé globalement pour la page de consultation MVC.
 */
(function (global) {
  const VEGETATION_INDICES = [
    { key: 'ndvi', label: 'NDVI', prefix: 'ndvi' },
    { key: 'ndre', label: 'NDRE', prefix: 'ndre' },
    { key: 'gndvi', label: 'GNDVI', prefix: 'gndvi' },
    { key: 'savi', label: 'SAVI', prefix: 'savi' }
  ];

  function toNumber(value) {
    if (value === null || value === undefined || value === '') return null;
    const numeric = Number.parseFloat(String(value).replace(',', '.'));
    return Number.isFinite(numeric) ? numeric : null;
  }

  function indexStats(properties, index) {
    const mean = toNumber(properties && properties[`${index.prefix}Mean`]);
    if (mean === null) return null;
    return {
      label: index.label,
      mean,
      min: toNumber(properties[`${index.prefix}Min`]),
      max: toNumber(properties[`${index.prefix}Max`]),
      std: toNumber(properties[`${index.prefix}Stddev`])
    };
  }

  function availableIndices(properties) {
    return VEGETATION_INDICES
      .map((index) => indexStats(properties, index))
      .filter((stats) => stats !== null);
  }

  function vegetationEvaluation(properties) {
    const nested = properties && properties.evaluation;
    if (nested) {
      return {
        recouvrement: nested.recouvrement ?? null,
        score: toNumber(nested.scoreSante),
        confiance: nested.confiance ?? null,
        diagnostic: nested.diagnosticPhysiologique ?? null,
        homogeneite: nested.homogeneite ?? null,
        anomalie: typeof nested.anomalieLocaleDetectee === 'boolean' ? nested.anomalieLocaleDetectee : null
      };
    }
    const score = toNumber(properties && properties.vegetationScore);
    const recouvrement = (properties && properties.vegetationRecouvrement) ?? null;
    if (score === null && recouvrement === null) return null;
    return {
      recouvrement,
      score,
      confiance: (properties && properties.vegetationConfiance) ?? null,
      diagnostic: (properties && properties.vegetationDiagnostic) ?? null,
      homogeneite: (properties && properties.vegetationHomogeneite) ?? null,
      anomalie: typeof (properties && properties.vegetationAnomalie) === 'boolean'
        ? properties.vegetationAnomalie
        : null
    };
  }

  function anomalieLabel(anomalie) {
    if (anomalie === null || anomalie === undefined) return 'non calculable';
    return anomalie ? 'oui' : 'non';
  }

  global.VegetationUtils = {
    VEGETATION_INDICES,
    indexStats,
    availableIndices,
    vegetationEvaluation,
    anomalieLabel
  };
})(window);
