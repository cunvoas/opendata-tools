# Séquence végétation — de `VegetationController` à la base

Flux de lecture de `GET /map/vegetation/summaries` (aussi appelé en interne par
`MvcVegetationControler` pour `/mvc/vegetation` et par `ServicePublicationExporter`
pour les JSON statiques `data/ndvi/...`). Les résumés sont **sans année** : la mesure
porte sa date d'acquisition, pas de millésime.

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant C as VegetationController
    participant R as VegetationResultsRepository
    participant DB as PostgreSQL
    participant EV as VegetationEvaluator

    Client->>C: GET /map/vegetation/summaries<br/>(com2co?, city?)
    activate C

    alt city fourni (commune prioritaire sur EPCI)
        C->>R: findSummariesByCity(inseeCode)
        R->>DB: SELECT pj.identifiant AS "parkId", pj.nom_parc, pj.surface,<br/>m.ndvi/ndre/gndvi/savi (mean, min, max, stddev),<br/>m.ndvi_acquisition_date AS "acquisitionDate"<br/>FROM vegetation_results m<br/>JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id<br/>JOIN city ci ON ci.id = pj.id_city<br/>WHERE m.type_objet = 'PARC_ET_JARDIN'<br/>AND ci.insee_code = :inseeCode<br/>AND m.ndvi_mean IS NOT NULL<br/>ORDER BY m.ndvi_mean DESC
        DB-->>R: List<VegetationSummaryProjection>
        C->>R: countParksByCity(inseeCode)
        R->>DB: SELECT count(1) FROM vegetation_results m<br/>JOIN parc_jardin pj / city ci<br/>WHERE m.type_objet = 'PARC_ET_JARDIN'<br/>AND ci.insee_code = :inseeCode
        DB-->>R: total
        R-->>C: total
    else com2co fourni (EPCI)
        C->>R: findSummariesByCom2co(com2coId)
        R->>DB: même requête + JOIN parc_jardin / city<br/>AND ci.id_comm2co = :com2coId
        DB-->>R: List<VegetationSummaryProjection>
        C->>R: countParksByCom2co(com2coId)
        R->>DB: SELECT count(1) FROM vegetation_results m<br/>JOIN parc_jardin pj / city ci<br/>WHERE m.type_objet = 'PARC_ET_JARDIN'<br/>AND ci.id_comm2co = :com2coId
        DB-->>R: total
        R-->>C: total
    else aucun filtre territorial
        C->>R: findSummaries()
        R->>DB: SELECT ... FROM vegetation_results m<br/>JOIN parc_jardin pj ON pj.identifiant = m.parc_et_jardin_id<br/>WHERE m.type_objet = 'PARC_ET_JARDIN'<br/>AND m.ndvi_mean IS NOT NULL<br/>ORDER BY m.ndvi_mean DESC
        DB-->>R: List<VegetationSummaryProjection>
        C->>R: countParks()
        R->>DB: SELECT count(1) FROM vegetation_results m<br/>WHERE m.type_objet = 'PARC_ET_JARDIN'
        DB-->>R: total
        R-->>C: total
    end
    deactivate C

    Note over R,DB: 1 ligne par parc : l'index unique partiel<br/>uq_vegetation_results_parc garantit une mesure par parc.<br/>Colonnes : parkId, name, surface,<br/>ndvi/ndre/gndvi/savi (mean, min, max, stddev),<br/>acquisitionDate (= ndvi_acquisition_date)

    loop pour chaque projection (parc)
        C->>C: toSummary(projection)
        C->>C: toStatistics(projection)
        Note over C: 4 IndexStatistics(mean, min, max, stdDev)<br/>null si les 4 valeurs de l'indice sont absentes<br/>acquisitionDate = ndvi_acquisition_date,<br/>periodStart = null, sampleCount = null
        C->>EV: evaluate(VegetationStatistics)
        activate EV
        Note over EV: 1. Indices présents (moyenne non nulle)<br/>SAVI prioritaire, NDVI en repli
        alt ni SAVI ni NDVI
            EV-->>C: recouvrement="Données insuffisantes (SAVI et NDVI manquants)"<br/>scoreSante=null, confiance="Nulle"<br/>diagnostic="Évaluation impossible", homogeneite="Non applicable"<br/>anomalieLocaleDetectee=null
        else SAVI ou NDVI présent
            Note over EV: Confiance : 4 indices="Élevée", ≥2="Moyenne", 1="Faible"
            alt refCouvert inférieur à seuilMineral (SAVI 0.18 / NDVI 0.22)
                Note over EV: recouvrement="Minéral, bâti, ombre dense ou sol nu"<br/>scoreSante=0.0, diagnostic="Absence de couvert végétal actif"<br/>homogeneite="Non applicable", anomalieLocaleDetectee=null
            else refCouvert inférieur à seuilDense (SAVI 0.42 / NDVI 0.55)
                Note over EV: recouvrement="Couvert faible / Pelouse ouverte ou arbustif jeune"<br/>vigueur = SAVI normalisé [0.18..0.75] × 0.65<br/>+ NDVI normalisé [0.22..0.85] × 0.35
            else couvert dense
                Note over EV: recouvrement="Couvert dense / Strate arborée ou parc mature"<br/>vigueur = NDRE normalisé [0.10..0.55] × 0.50<br/>+ GNDVI normalisé [0.20..0.80] × 0.30<br/>+ NDVI normalisé [0.22..0.85] × 0.20<br/>(SAVI seul : poids 1.0)
            end
            Note over EV: Diagnostic physiologique : si NDVI > 0.60<br/>NDRE < 0.32 → déficit chlorophyllien<br/>GNDVI < 0.48 → stress hydrique/azoté<br/>(cumulables, sinon "Diagnostic limité" ou "Normal")
            Note over EV: Hétérogénéité : std SAVI sinon NDVI<br/>> 0.16 → "Très hétérogène"<br/>> 0.09 → "Modérément hétérogène"<br/>sinon "Homogène"<br/>pénalité = std × 20<br/>(sampleCount null : analyse conservée)
            Note over EV: Anomalie locale : (max - min) SAVI sinon NDVI > 0.50
            Note over EV: scoreSante = arrondi( clamp(vigueur × 100 - pénalité, 0, 100), 1 décimale )
            EV-->>C: VegetationEvaluation(recouvrement, scoreSante, confiance,<br/>diagnosticPhysiologique, homogeneite, anomalieLocaleDetectee)
        end
        deactivate EV
        C->>C: formatDate(acquisitionDate) → "yyyy-MM-dd"
        Note over C: VegetationSummary(parkId, name, surface,<br/>4 × (mean, min, max, stddev),<br/>evaluation, acquisitionDate)
    end

    C->>C: latestAcquisitionDate = max(acquisitionDate) des parcs
    C-->>Client: 200 VegetationSummaries {<br/>total: count des parcs du périmètre,<br/>withNdvi: nombre de parcs retournés,<br/>latestAcquisitionDate,<br/>parks: List<VegetationSummary><br/>}
```

## Détail des indicateurs et de l'état de végétation

### Indices lus dans `vegetation_results` (table `vegetation_results`, alias `m`)

Chaque indice porte 4 statistiques `NUMERIC(6,4)` : `*_mean`, `*_min`, `*_max`, `*_stddev`.

| Indice | Bandes | Ce qu'il mesure |
|--------|--------|-----------------|
| NDVI | B08/B04 | Vigueur et biomasse globale |
| NDRE | B08/B05 | Chlorophylle des couverts denses (sature moins que NDVI) |
| GNDVI | B08/B03 | Concentration en chlorophylle, stress hydrique/azoté |
| SAVI | B08/B04 (L = 0,5) | NDVI corrigé de la réflectance du sol |

Colonnes complémentaires : `type_objet`, `parc_et_jardin_id`, `iris_fid`, `cadastre_id`,
`ndvi_acquisition_date` (→ `acquisitionDate`), `ndvi_request_date`.

### Jointures et filtres

- `vegetation_results m` → `parc_jardin pj` (`m.parc_et_jardin_id = pj.identifiant`) → `city ci` (`pj.id_city`) pour les filtres `com2co` (`ci.id_comm2co`) et `city` (`ci.insee_code`).
- Filtres fixes : `m.type_objet = 'PARC_ET_JARDIN'`, `m.ndvi_mean IS NOT NULL`.
- Une seule mesure par parc : l'index unique partiel `uq_vegetation_results_parc` porte sur `parc_et_jardin_id WHERE type_objet = 'PARC_ET_JARDIN'`.
- Tri final : `ORDER BY m.ndvi_mean DESC`.
- `total` = nombre de lignes `vegetation_results` de type parc dans le périmètre (avec ou sans NDVI) ; `withNdvi` = nombre de parcs effectivement retournés (mesure avec `ndvi_mean` non nul).

### État de végétation retourné (`VegetationSummary.evaluation`)

| Champ | Valeurs |
|-------|---------|
| `recouvrement` | « Minéral, bâti, ombre dense ou sol nu » · « Couvert faible / Pelouse ouverte ou arbustif jeune » · « Couvert dense / Strate arborée ou parc mature » · « Données insuffisantes (SAVI et NDVI manquants) » |
| `scoreSante` | 0,0 à 100,0 (arrondi 1 décimale), `null` si inévaluable |
| `confiance` | « Élevée » (4 indices) · « Moyenne » (2–3) · « Faible » (1) · « Nulle » |
| `diagnosticPhysiologique` | « Normal » · alertes NDRE bas / GNDVI bas (cumulables) · « Diagnostic limité (NDRE et GNDVI manquants…) » · « Absence de couvert végétal actif » · « Évaluation impossible » |
| `homogeneite` | « Homogène » · « Modérément hétérogène » · « Très hétérogène » · « Non calculable (écart-type manquant) » · « Non calculable (pixels insuffisants) » · « Non applicable » |
| `anomalieLocaleDetectee` | `true`/`false` si amplitude SAVI (ou NDVI) > 0,50, `null` sinon |
