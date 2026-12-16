# Cadrage d'évolution algorithmique — `VegetationEvaluator` enrichi par LiDAR MNH

**Epic parent :** Intégration des données LiDAR MNH par parc (`integration-lidar-parc`)
**Tâche associée :** `US09` / `CA08` / `D07` (livrable de proposition préalable à toute modification de `VegetationEvaluator.java`)
**Product Owner :** cunvoas · **Statut :** Proposition algorithmique à valider avant implémentation

---

## 1. Objet et périmètre du livrable

Ce document formalise la proposition d'évolution de `VegetationEvaluator` pour croiser les statistiques spectrales 2D issues de Sentinel-2 (`SAVI`, `NDVI`, `NDRE`, `GNDVI`) avec les métriques verticales 3D issues d'IGN LiDAR HD (`lidar_result` : `mnh_mean`, `mnh_min`, `mnh_max`, `mnh_stddev`, 5 tranches de hauteur et indicateur `building_masked`).

Conformément à `D07` et `US09` (`Scenario 09.2`), **aucune modification du code de `VegetationEvaluator.java` n'est réalisée avant validation de cette proposition**.

---

## 2. Limites actuelles de l'évaluation 100 % Sentinel-2

L'implémentation actuelle de `VegetationEvaluator` (décrite dans `../evaluation-vegetale-framing.md`) repose exclusivement sur des réflectances 2D à 10 m de résolution :

1. **Confusion pelouse dense / strate arborée** : un parc composé d'une pelouse irriguée et tondue peut dépasser `SAVI >= 0,42` (`Couvert dense / Strate arborée ou parc mature`) alors qu'il ne possède aucun arbre ni îlot de fraîcheur vertical.
2. **Silence sur la stratification** : l'écart-type spectral (`SAVI_stddev`) reflète l'hétérogénéité horizontale des couleurs/sols, mais ne distingue pas un parc mono-strate d'un boisement multi-strates (herbacé + arbustif + arboré).
3. **Asymétrie géométrique historique** : `NdviBatchJobService` interroge Sentinel-2 sur `park_area.polygon` (isochrone ou zone élargie) là où `LidarBatchJobService` mesure le MNH sur `parc_jardin.contour` (emprise réelle du parc). Toute fusion des scores doit explicitement documenter ou harmoniser l'emprise mesurée.

---

## 3. Apports du MNH et des 5 tranches de hauteur (`lidar_result`)

| Métrique `lidar_result` | Signification physique | Rôle dans la proposition |
|---|---|---|
| `pct_under_0_5` (`< 0,5 m`) | Sol nu, revêtement minéral ou pelouse rase | Mesure la part sans volume végétal vertical |
| `pct_0_5_to_2` (`0,5–2 m`) | Strate arbustive basse, haies | Indicateur de sous-bois / diversité basse |
| `pct_2_to_5` (`2–5 m`) | Arbustif haut, jeunes plantations | Indicateur de renouvellement arboré |
| `pct_5_to_15` (`5–15 m`) | Strate arborée intermédiaire | Canopée active d'ombrage |
| `pct_above_15` (`> 15 m`) | Grands arbres matures | Cœur d'îlot de fraîcheur et biomasse haute |
| `mnh_mean`, `mnh_stddev` | Hauteur moyenne et hétérogénéité verticale | Complexité architecturale 3D |
| `building_masked` | Masquage des hauteurs de bâti (`false` par défaut) | Garde-fou contre les faux positifs bâtis |

Indicateur agrégé dérivé proposé :

$$\text{tauxCanopeeArboree} = \text{pct\_5\_to\_15} + \text{pct\_above\_15}$$

$$\text{tauxStrateLigneuse} = \text{pct\_2\_to\_5} + \text{pct\_5\_to\_15} + \text{pct\_above\_15}$$

$$\text{indiceDiversiteStrates} = \text{nb de tranches} \ge 10\,\% \text{ (de } 1 \text{ à } 5\text{)}$$

---

## 4. Architecture de décision proposée (V2 multi-capteurs)

### 4.1 Signature et rétrocompatibilité

- Conserver `VegetationEvaluator.evaluate(NdviStatistics)` inchangé pour la rétrocompatibilité stricte.
- Ajouter une surcharge dédiée :
  `VegetationEvaluator.evaluate(NdviStatistics ndviStats, LidarMnhStatistics lidarStats)` (ou DTO `LidarSummary` optionnel, `null` si absent / non couvert).
- Enrichir `VegetationEvaluation` (ou introduire `VegetationEvaluationV2`) par trois champs optionnels :
  - `structureVerticale` (libellé de stratification réelle, `null` ou `"Non mesurée (LiDAR indisponible)"` sans MNH),
  - `tauxCanopeeArboree` (`Double`, `null` sans MNH),
  - `alerteBiaisBati` (`Boolean`, `null` si `buildingMasked == true` ou sans MNH).

### 4.2 Matrice de croisement Sentinel-2 × LiDAR MNH

```mermaid
flowchart TD
    S2["Sentinel-2 : recouvrement + vigueur + stress"] --> HAS{"MNH disponible et valide ?<br/>(COVERED, sampleCount >= 1)"}
    HAS -- Non --> DEG["Dégradation gracieuse :<br/>score = score Sentinel-2 inchangé<br/>structureVerticale = Non mesurée"]
    HAS -- Oui --> BATI{"buildingMasked == false ?<br/>ET refCouvert < seuilMineral<br/>ET tauxCanopeeArboree > seuil ?"}
    BATI -- Oui --> WARN_BATI["Signalement biais bâti probable<br/>(hauteur élevée sur zone minérale)<br/>Aucune bonification verticale"]
    BATI -- Non --> STRAT["Qualification 3D :<br/>• Pelouse / herbacé (SAVI haut, canopée < 15 %)<br/>• Parc arbustif / mixte<br/>• Parc arboré mature / multi-strates"]
    STRAT --> SCORE2["Score structurel / composite proposé<br/>(vigueur spectrale + bonus/malus vertical borné)"]
```

#### Règles de lecture proposées

1. **Qualification fine du couvert réel** (lève l'ambiguïté pelouse vs forêt) :
   - Si `refCouvert >= seuilDense` et `tauxCanopeeArboree < SEUIL_CANOPEE_ARBOREE` (valeur de travail à calibrer, ex. 15 %) : requalifier en *« Couvert dense herbacé / pelouse sans strate arborée dominante »*.
   - Si `refCouvert >= seuilDense` et `tauxCanopeeArboree >= SEUIL_CANOPEE_ARBOREE` : confirmer *« Strate arborée active »* et caractériser la maturité selon `pct_above_15` et `indiceDiversiteStrates`.
   - Si `refCouvert < seuilMineral` et `mnh_mean > SEUIL_HAUTEUR_SUSPECTE` (ex. 3 m) avec `building_masked == false` : identifier explicitement une possible emprise bâtie (*« Hauteur MNH sur surface minérale : probable bâti non masqué »*).

2. **Pondération du score composite (uniquement lorsque MNH valide et `building_masked == true`, ou avec poids modéré et plafonné tant que `building_masked == false`)** :
   - Tant que `building_masked == false` : **ne pas pénaliser ni sur-bonifier fortement** un parc sur la seule base du MNH brut, afin de ne pas transformer un kiosque ou un bâtiment annexe en score de canopée. Utiliser un facteur d'ajustement borné (ex. `80 % vigueur spectrale + 20 % indice vertical` lorsque `refCouvert >= seuilMineral`, puis désactivé en zone suspecte minérale).
   - Une fois les hauteurs de bâti intégrées (`building_masked == true`, chantier futur `OOS5`) : l'indice vertical peut porter une part plus structurante (ex. `65 % vigueur spectrale + 35 % indice de canopée multi-strates`), combinant :
     - la part arborée (`pct_5_to_15 + pct_above_15`),
     - la stratification (`indiceDiversiteStrates / 5`),
     - l'écart-type vertical modéré (`mnh_stddev` non nul traduisant plusieurs hauteurs).

---

## 5. Règles strictes de dégradation gracieuse

| Situation LiDAR | Comportement de l'algorithme | Effet sur le score et la confiance |
|---|---|---|
| `lidarStats == null` ou `NOT_COMPUTED` | Repli complet sur l'algorithme Sentinel-2 actuel | **Identique** à `VegetationEvaluator.evaluate(ndviStats)` |
| `NOT_COVERED` (dalle IGN absente) | Repli complet sur Sentinel-2 + mention explicite « LiDAR HD IGN non publié » | Aucune pénalité, confiance inchangée |
| `sampleCount < 2` ou parc sans contour | Statistiques MNH non interprétées pour la dispersion verticale | Pas de faux diagnostic d'homogénéité verticale |
| `building_masked == false` et suspicion bâti (`SAVI < 0,18` et `mnhMean > 3 m`) | Neutralisation de l'apport vertical + alerte biais bâti | Évite les faux positifs bâtis |
| Décalage temporel Sentinel-2 / LiDAR | Exposition des deux dates d'acquisition côte à côte | Traçabilité sans interpolation artificielle |

---

## 6. Gestion du biais bâti et trajectoire `building_masked = true`

1. **État actuel (`building_masked = false`)** :
   - Les parcs contenant des bâtiments (serres, pavillons, équipements sportifs, écoles intégrées à l'emprise) voient leurs pixels bâtis inclus dans les tranches `5–15 m` / `> 15 m` et dans `mnh_mean` / `mnh_max`.
   - Le champ `building_masked` de `lidar_result` garde explicitement cette information en base et dans les API.
2. **Intégration future des hauteurs de bâti** :
   - Lorsque la couche vectorielle des emprises et hauteurs de bâti (BD TOPO Bâtiment / cadastre / jeu de données dédié) sera raccordée :
     - **Option A (masquage géométrique prioritaire)** : soustraire géométriquement les polygones de bâtiments (`ST_Difference`) avant l'agrégation BIL dans `ClientIgnLidar` / `LidarZonalAggregator`, et passer `building_masked = true`.
     - **Option B (classification complémentaire)** : comparer la hauteur MNH pixel à la hauteur bâti connue ; tout pixel inclus dans un polygone bâti est exclu des tranches végétales et enregistré à part si utile.
   - Aucune modification de schéma sur `lidar_result` n'est nécessaire : la colonne `building_masked` existe déjà dès `v2.2.5_lidar_tables.sql`.

---

## 7. Protocole de calibration terrain requis avant passage en code

Les seuils évoqués dans cette proposition (ex. `SEUIL_CANOPEE_ARBOREE`, `SEUIL_HAUTEUR_SUSPECTE`, pondération `80/20` puis `65/35`) sont des **constantes de travail** et ne doivent pas être présentés comme des seuils validés par la littérature. Avant de coder la V2 de `VegetationEvaluator` :

1. **Échantillon témoin multi-typologie** : sélectionner 20 à 30 parcs sur un territoire couvert par LiDAR HD (ex. Paris dans un premier temps, puis la MEL dès publication des dalles) couvrant 4 profils : square minéral, pelouse ouverte, parc arboré mature, parc boisé avec bâti.
2. **Vérité terrain** : relever ou croiser le taux de couvert arboré réel (orthophoto + inventaire arboré) et la présence de bâti.
3. **Calibrage et non-régression** : mesurer l'écart entre le score Sentinel-2 seul et le score V2 sur cet échantillon, fixer les constantes finales dans `VegetationEvaluator`, et conserver le flag/versionnage permettant de comparer V1 et V2 sans casser les exports existants.
