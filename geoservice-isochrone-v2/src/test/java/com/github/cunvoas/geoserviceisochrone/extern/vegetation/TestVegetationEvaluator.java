package com.github.cunvoas.geoserviceisochrone.extern.vegetation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationStatistics;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationEvaluator;
import com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationEvaluator.VegetationEvaluation;

class TestVegetationEvaluator {

	private static VegetationStatistics.IndexStatistics index(Double mean, Double min, Double max, Double std) {
		return new VegetationStatistics.IndexStatistics(dec(mean), dec(min), dec(max), dec(std));
	}

	private static BigDecimal dec(Double value) {
		return value == null ? null : BigDecimal.valueOf(value);
	}

	private static VegetationStatistics stats(
			VegetationStatistics.IndexStatistics savi,
			VegetationStatistics.IndexStatistics ndvi,
			VegetationStatistics.IndexStatistics ndre,
			VegetationStatistics.IndexStatistics gndvi) {
		return stats(savi, ndvi, ndre, gndvi, 100);
	}

	private static VegetationStatistics stats(
			VegetationStatistics.IndexStatistics savi,
			VegetationStatistics.IndexStatistics ndvi,
			VegetationStatistics.IndexStatistics ndre,
			VegetationStatistics.IndexStatistics gndvi,
			Integer sampleCount) {
		return new VegetationStatistics(ndvi, ndre, gndvi, savi, new Date(3000L), new Date(2000L), sampleCount);
	}

	@Test
	void donnees_insuffisantes_sans_savi_ni_ndvi() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(null, null,
				index(0.4, 0.2, 0.6, 0.02), index(0.5, 0.2, 0.7, 0.02)));

		assertEquals("Données insuffisantes (SAVI et NDVI manquants)", result.recouvrement());
		assertNull(result.scoreSante());
		assertEquals("Nulle", result.confiance());
		assertEquals("Évaluation impossible", result.diagnosticPhysiologique());
		assertNull(result.anomalieLocaleDetectee());
	}

	@Test
	void stats_null_renvoie_une_evaluation_indisponible() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(null);

		assertEquals("Nulle", result.confiance());
		assertNull(result.scoreSante());
	}

	@Test
	void sol_nu_avec_confiance_elevee() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.10, 0.0, 0.2, 0.03),
				index(0.40, 0.2, 0.6, 0.05),
				index(0.30, 0.1, 0.5, 0.04),
				index(0.45, 0.2, 0.7, 0.05)));

		assertEquals("Minéral, bâti, ombre dense ou sol nu", result.recouvrement());
		assertEquals(0.0, result.scoreSante());
		assertEquals("Élevée", result.confiance());
		assertEquals("Absence de couvert végétal actif", result.diagnosticPhysiologique());
		assertEquals("Non applicable", result.homogeneite());
	}

	@Test
	void couvert_faible_pondere_savi_et_ndvi() {
		// norm(SAVI 0,30)=0,12/0,57, norm(NDVI 0,50)=0,28/0,63 → vigueur=0,2924 → 29,24 - 0,4 = 28,8
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.1, 0.5, 0.02),
				index(0.50, 0.2, 0.8, 0.02),
				index(0.30, 0.1, 0.5, 0.01),
				index(0.45, 0.2, 0.7, 0.01)));

		assertEquals("Couvert faible / Pelouse ouverte ou arbustif jeune", result.recouvrement());
		assertEquals(28.8, result.scoreSante());
		assertEquals("Élevée", result.confiance());
		assertEquals("Homogène", result.homogeneite());
		// amplitude SAVI prioritaire : 0,5 - 0,1 = 0,4 ≤ 0,5 (malgré NDVI 0,6 > 0,5)
		assertFalse(result.anomalieLocaleDetectee());
	}

	@Test
	void couvert_dense_pondere_ndre_gndvi_ndvi() {
		// norm(NDRE 0,36)=0,26/0,45, norm(GNDVI 0,55)=0,35/0,60, norm(NDVI 0,70)=0,48/0,63
		// vigueur = 0,6163 → 61,63 - 0,10*20 = 59,6
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.50, 0.2, 0.7, 0.10),
				index(0.70, 0.2, 0.8, 0.06),
				index(0.36, 0.2, 0.5, 0.06),
				index(0.55, 0.3, 0.7, 0.05)));

		assertEquals("Couvert dense / Strate arborée ou parc mature", result.recouvrement());
		assertEquals(59.6, result.scoreSante());
		assertEquals("Modérément hétérogène", result.homogeneite());
	}

	@Test
	void passage_seuil_couvert_dense_sans_chute_brutale_du_score() {
		VegetationEvaluation faible = VegetationEvaluator.evaluate(stats(
				index(0.419, 0.2, 0.6, 0.05),
				index(0.55, 0.3, 0.7, 0.05),
				index(0.34, 0.2, 0.5, 0.05),
				index(0.50, 0.3, 0.7, 0.05)));
		VegetationEvaluation dense = VegetationEvaluator.evaluate(stats(
				index(0.420, 0.2, 0.6, 0.05),
				index(0.55, 0.3, 0.7, 0.05),
				index(0.34, 0.2, 0.5, 0.05),
				index(0.50, 0.3, 0.7, 0.05)));

		assertEquals("Couvert faible / Pelouse ouverte ou arbustif jeune", faible.recouvrement());
		assertEquals("Couvert dense / Strate arborée ou parc mature", dense.recouvrement());
		assertTrue(dense.scoreSante() >= faible.scoreSante());
	}

	@Test
	void savi_absent_utilise_le_ndvi_avec_seuils_rehausses() {
		// NDVI 0,30 ≥ seuil minéral NDVI (0,22) et < seuil dense (0,55) → couvert faible
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				null,
				index(0.30, 0.2, 0.4, 0.02),
				index(0.20, 0.1, 0.3, 0.01),
				index(0.25, 0.1, 0.4, 0.01)));

		assertEquals("Couvert faible / Pelouse ouverte ou arbustif jeune", result.recouvrement());
		// vigueur = norm(NDVI 0,30) = 0,08/0,63 = 0,1270 → 12,70 - 0,4 = 12,3
		assertEquals(12.3, result.scoreSante());
		assertEquals("Moyenne", result.confiance());
	}

	@Test
	void savi_absent_sous_le_seuil_ndvi_donne_du_mineral() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				null, index(0.20, 0.1, 0.3, 0.02), null, null));

		assertEquals("Minéral, bâti, ombre dense ou sol nu", result.recouvrement());
		assertEquals(0.0, result.scoreSante());
		assertEquals("Faible", result.confiance());
	}

	@Test
	void ndre_absent_transfere_son_poids_au_gndvi() {
		// norm(GNDVI 0,50)=0,50, norm(NDVI 0,60)=0,38/0,63 → vigueur=0,5413 → 54,13 - 0,4 = 53,7
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.45, 0.2, 0.7, 0.02),
				index(0.60, 0.3, 0.8, 0.02),
				null,
				index(0.50, 0.3, 0.7, 0.02)));

		assertEquals("Couvert dense / Strate arborée ou parc mature", result.recouvrement());
		assertEquals(53.7, result.scoreSante());
		assertEquals("Moyenne", result.confiance());
	}

	@Test
	void ndre_et_gndvi_absents_limitent_le_diagnostic() {
		// dense, NDVI seul → norm(NDVI 0,70)=0,48/0,63=0,7619, aucun écart-type → pas de pénalité
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.45, 0.2, 0.7, null),
				index(0.70, null, null, null),
				null,
				null));

		assertEquals("Couvert dense / Strate arborée ou parc mature", result.recouvrement());
		assertEquals(76.2, result.scoreSante());
		assertEquals("Diagnostic limité (NDRE et GNDVI manquants pour détecter un stress précoce)",
				result.diagnosticPhysiologique());
		assertEquals("Moyenne", result.confiance());
	}

	@Test
	void savi_seul_porte_toute_la_vigueur_en_couvert_dense() {
		// SAVI ≥ 0,42 sans NDVI/NDRE/GNDVI → norm(SAVI 0,60)=0,42/0,57=0,7368 → 73,68 - 0,4 = 73,3
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.60, 0.5, 0.7, 0.02), null, null, null));

		assertEquals("Couvert dense / Strate arborée ou parc mature", result.recouvrement());
		assertEquals(73.3, result.scoreSante());
		assertEquals("Faible", result.confiance());
	}

	@Test
	void sans_ecart_type_homogeneite_non_calculable_et_aucune_penalite() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.1, 0.5, null),
				index(0.50, 0.2, 0.8, null),
				index(0.30, 0.1, 0.5, null),
				index(0.45, 0.2, 0.7, null)));

		assertEquals("Non calculable (écart-type manquant)", result.homogeneite());
		// vigueur 0,2924 → 29,2 sans pénalité
		assertEquals(29.2, result.scoreSante());
	}

	@Test
	void ecart_type_ndvi_utilise_quand_savi_sans_ecart_type() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.1, 0.5, null),
				index(0.50, 0.2, 0.8, 0.17),
				index(0.30, 0.1, 0.5, null),
				index(0.45, 0.2, 0.7, null)));

		assertEquals("Très hétérogène", result.homogeneite());
		// 29,24 - 0,17*20 = 25,8
		assertEquals(25.8, result.scoreSante());
	}

	@Test
	void anomalie_calculee_sur_ndvi_quand_savi_sans_bornes() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, null, null, 0.02),
				index(0.50, 0.05, 0.90, 0.02),
				index(0.30, 0.1, 0.5, 0.01),
				index(0.45, 0.2, 0.7, 0.01)));

		assertTrue(result.anomalieLocaleDetectee());
	}

	@Test
	void anomalie_calculee_sur_savi_en_priorite() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.05, 0.90, 0.02),
				index(0.50, 0.40, 0.60, 0.02),
				index(0.30, 0.1, 0.5, 0.01),
				index(0.45, 0.2, 0.7, 0.01)));

		assertTrue(result.anomalieLocaleDetectee());
	}

	@Test
	void anomalie_indisponible_sans_min_ni_max() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, null, null, 0.02),
				index(0.50, null, null, 0.02),
				index(0.30, null, null, 0.01),
				index(0.45, null, null, 0.01)));

		assertNull(result.anomalieLocaleDetectee());
	}

	@Test
	void alerte_stress_par_ndre_bas() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.50, 0.2, 0.7, 0.02),
				index(0.70, 0.4, 0.8, 0.02),
				index(0.30, 0.1, 0.5, 0.02),
				index(0.60, 0.4, 0.8, 0.02)));

		assertEquals("Alerte : Déficit chlorophyllien canopée (NDRE bas)", result.diagnosticPhysiologique());
	}

	@Test
	void alerte_stress_par_gndvi_bas() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.50, 0.2, 0.7, 0.02),
				index(0.70, 0.4, 0.8, 0.02),
				index(0.45, 0.2, 0.6, 0.02),
				index(0.40, 0.2, 0.6, 0.02)));

		assertEquals("Alerte : Stress hydrique ou azoté (GNDVI bas)", result.diagnosticPhysiologique());
	}

	@Test
	void alerte_stress_cumulatif_ndre_et_gndvi_bas() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.50, 0.2, 0.7, 0.02),
				index(0.70, 0.4, 0.8, 0.02),
				index(0.28, 0.1, 0.5, 0.02),
				index(0.42, 0.2, 0.6, 0.02)));

		assertEquals(
				"Alerte : Déficit chlorophyllien canopée (NDRE bas) + Stress hydrique ou azoté (GNDVI bas)",
				result.diagnosticPhysiologique());
	}

	@Test
	void score_plafonne_a_100_et_plancher_a_0() {
		VegetationEvaluation haut = VegetationEvaluator.evaluate(stats(
				index(0.60, 0.5, 0.7, 0.0),
				index(1.10, 1.0, 1.2, 0.0),
				index(1.30, 1.2, 1.4, 0.0),
				index(1.20, 1.1, 1.3, 0.0)));
		assertEquals(100.0, haut.scoreSante());

		VegetationEvaluation bas = VegetationEvaluator.evaluate(stats(
				index(0.20, 0.0, 0.4, 0.9),
				index(0.10, 0.0, 0.2, 0.9),
				index(0.10, 0.0, 0.2, 0.9),
				index(0.10, 0.0, 0.2, 0.9)));
		assertEquals(0.0, bas.scoreSante());
		assertEquals("Très hétérogène", bas.homogeneite());
	}

	@Test
	void un_seul_pixel_ne_produit_pas_de_diagnostic_d_heterogeneite() {
		// std = 0 renvoyé par l'API sur un pixel unique : ce n'est pas de l'homogénéité
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.30, 0.30, 0.0),
				index(0.50, 0.50, 0.50, 0.0),
				index(0.30, 0.30, 0.30, 0.0),
				index(0.45, 0.45, 0.45, 0.0),
				1));

		assertEquals("Non calculable (pixels insuffisants)", result.homogeneite());
		// aucune pénalité : vigueur = 0,2924 → 29,2
		assertEquals(29.2, result.scoreSante());
		assertNull(result.anomalieLocaleDetectee());
	}

	@Test
	void deux_pixels_suffisent_a_mesurer_la_dispersion() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.20, 0.80, 0.10),
				index(0.50, 0.30, 0.90, 0.10),
				index(0.30, 0.20, 0.40, 0.02),
				index(0.45, 0.30, 0.60, 0.02),
				2));

		assertEquals("Modérément hétérogène", result.homogeneite());
		assertTrue(result.anomalieLocaleDetectee());
	}

	@Test
	void nombre_de_pixels_inconnu_conserve_l_analyse() {
		VegetationEvaluation result = VegetationEvaluator.evaluate(stats(
				index(0.30, 0.1, 0.7, 0.02),
				index(0.50, 0.2, 0.8, 0.02),
				index(0.30, 0.1, 0.5, 0.01),
				index(0.45, 0.2, 0.7, 0.01),
				null));

		assertEquals("Homogène", result.homogeneite());
		assertTrue(result.anomalieLocaleDetectee());
	}
}
