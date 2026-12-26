# Framing — Intégration des données LiDAR MNH par parc

**Epic :** Intégration des données LiDAR MNH par parc (slug : `integration-lidar-parc`)
**Product Owner :** cunvoas · **Trimestre cible :** 2027-Q1 · **Statut :** Framing v1.0 — validé couche par couche

## SCOPE

### In scope

- **S01 — Source gratuite IGN Géoplateforme LiDAR HD (MNH)** : récupération des données de Modèle Numérique de Hauteur (`MNH = MNS − MNT`, hauteur au-dessus du sol en mètres) via les API publiques gratuites `data.geopf.fr` (WFS métadonnées `IGNF_LIDAR-HD_METADONNEE:metadata` pour la disponibilité et les métadonnées de vol + WMS-Raster `IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93` pour les valeurs brutes sur l'emprise d'un parc). Aucune dalle raster brute n'est archivée durablement sur disque.
- **S02 — Objets métier LiDAR dédiés et séparés du NDVI** : entités, repositories et tables dédiés au LiDAR (`lidar_job`, `lidar_result`), ciblant uniquement les parcs (`park_area`), strictement séparés de `ndvi_job`, `ndvi_result` et `park_area_computed`, créés par migrations Flyway append-only.
- **S03 — Système de batch dédié LiDAR et pilotage administration** : service planifié indépendant (`LidarBatchJobService`), découplé du calcul OMS (`ComputeParkAreaV2`) et du batch NDVI (`NdviBatchJobService`), activé par feature flipping (`application.business.geopf.lidar`), à déclenchement manuel depuis la page dédiée existante (parc, ville ou EPCI) avec suivi d'avancement dans l'écran existant des batchs (`ComputeJobControler`).
- **S04 — Agrégation statistique MNH et tranches de hauteur par polygone de parc** : calcul en mémoire sur le polygone du parc des statistiques de base (`mnh_mean`, `mnh_min`, `mnh_max`, `mnh_stddev`, `sample_count`), des métadonnées d'acquisition IGN et des pourcentages de surface sur 5 tranches de hauteur (`< 0,5 m`, `0,5–2 m`, `2–5 m`, `5–15 m`, `> 15 m`).
- **S05 — Exposition REST et publication** : endpoint REST dédié (`GET /map/lidar/summaries`), enrichissement optionnel des vues parc (`ParkView`) et ajout des données MNH dans les exports JSON de publication (`ServicePublicationExporter`), sans altérer les contrats NDVI existants.
- **S06 — Restitution front complète (`geoservice-map-vue3`)** : restitution des statistiques MNH par parc (panneau détail au clic, mode colorimétrique MNH sur la couche Parcs, écran récapitulatif accessible `/lidar`) et ajout d'une surcouche raster WMS/WMTS d'estompage MNH IGN (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.SHADOW`) activable à la demande.
- **S07 — Proposition d'évolution algorithmique de `VegetationEvaluator` (dernière tâche)** : production d'un livrable de cadrage proposant le croisement futur des indices Sentinel-2 et des métriques MNH, sans modification du code existant de `VegetationEvaluator` dans cet epic.

### Out of scope (avec raison)

| # | Hors périmètre | Raison |
|---|---|---|
| OOS1 | Jeu de données `data.europa.eu` (`f090116f-7345-458f-9d04-37902f1cfd83`, Geological Survey Ireland) | Couvre uniquement l'Irlande (`EPSG:2157`) ; remplacé par l'API publique gratuite IGN Géoplateforme pour la France |
| OOS2 | Produits MNT, MNS et nuages de points classés (`COPC .laz`) | Le besoin porte sur le MNH ; l'exploitation du relief (MNT) ou de la classification 3D par nuage de points relève d'une évolution ultérieure |
| OOS3 | Fusion des tables, files ou batchs LiDAR avec le pipeline NDVI | Décision PO : batch dédié et objets métier séparés pour garder les deux cycles d'acquisition indépendants |
| OOS4 | Stockage local durable des dalles GeoTIFF IGN | Évite l'hébergement d'imagerie lourde ; seules les statistiques agrégées par parc sont persistées |
| OOS5 | Filtrage ou masquage par hauteurs de bâti | Source de hauteurs de bâti envisagée ultérieurement ; le modèle prépare cette ouverture (`building_masked = false`) sans implémenter le filtrage dans cet epic |
| OOS6 | Objets géographiques hors parcs (carreaux 200 m, IRIS, cadastre) | Décision PO : périmètre centré uniquement sur les parcs dans cet epic |
| OOS7 | Modification du code de `VegetationEvaluator` | La dernière tâche porte sur un livrable de cadrage à valider avant toute implémentation |

## IMPACTS

- **IM01 — Schéma PostgreSQL étendu par des objets LiDAR dédiés** : création de tables dédiées (`lidar_job`, `lidar_result`) via des migrations Flyway append-only obligatoires en production (`ddl-auto: none`). Les tables `park_area_computed`, `ndvi_job` et `ndvi_result` restent intactes.
  - `raises` : IS03, IS04 · `requires` : CA01
- **IM02 — Nouveau traitement raster et batch dédié côté backend** : `geoservice-isochrone-v2` reçoit un client IGN Géoplateforme, un calcul d'agrégation zonale par polygone (lecture raster MNH + masquage géométrique absent du `pom.xml` actuel), un service planifié dédié (`LidarBatchJobService`) et un feature flipping (`application.business.geopf.lidar`), indépendants du calcul OMS et du batch NDVI.
  - `raises` : IS01, IS02, IS03, IS05 · `requires` : CA02, CA03, CA09
- **IM03 — Nouvelle dépendance externe runtime vers IGN Géoplateforme (`data.geopf.fr`)** : le backend (WFS métadonnées + WMS-R MNH) et le front (WMS/WMTS estompage MNH) dépendent d'un service tiers gratuit sans clé d'API, soumis aux conditions d'usage/attribution IGN et à une couverture nationale progressive (certains territoires comme la MEL n'ont pas encore de dalles publiées à date du cadrage).
  - `raises` : IS01, IS02, IS05, IS06 · `requires` : CA02, CA03, CA07
- **IM04 — Contrats REST et batch de publication étendus** : ajout d'un endpoint REST dédié aux résumés MNH par parc, enrichissement optionnel des vues parc (`ParkView`) et ajout des données MNH dans les exports JSON de publication (`ServicePublicationExporter`), conditionnés par le feature flipping et sans rupture des contrats NDVI existants.
  - `raises` : IS06 · `requires` : CA05, CA09
- **IM05 — Frontend carte publique (`geoservice-map-vue3`) enrichi** : ajout des indicateurs MNH dans le panneau détail au clic, d'un mode colorimétrique MNH sur la couche Parcs, d'un écran récapitulatif dédié `/lidar` et d'une surcouche raster WMS/WMTS d'estompage MNH dans le contrôleur de calques.
  - `raises` : IS06 · `requires` : CA06, CA07
- **IM06 — Perception utilisateur et limite du MNH brut** : le MNH mesure la hauteur de tout sursol (arbres, arbustes et bâtiments éventuels présents dans le parc). Sans masque bâti (prévu ultérieurement), la restitution doit expliciter cette limite ainsi que l'absence de couverture sur les territoires non publiés.
  - `raises` : IS02, IS03, IS06, IS07 · `requires` : CA06, CA07, CA08
- **IM07 — Proposition d'évolution de `VegetationEvaluator` (dernière tâche)** : conception d'un livrable de cadrage algorithmique croisant indices Sentinel-2 et métriques MNH (hauteur et strates), devant prévoir la dégradation gracieuse lorsque le MNH est absent pour un parc.
  - `raises` : IS07 · `requires` : CA08
- **IM08 — Back-office MVC d'administration étendu** : ajout du suivi d'avancement du batch LiDAR dans l'écran existant (`ComputeJobControler`, sur le modèle de NDVI et des carrés) et d'un bouton de lancement manuel du calcul LiDAR sur la page dédiée existante (`ComputeJobRestControler`, mêmes droits `ADMINISTRATOR` / `ASSO_MANAGER`), conditionnés par le feature flipping.
  - `raises` : IS02, IS05 · `requires` : CA04, CA09

## ISSUES

- **IS01 — Aucune API de statistiques zonales côté IGN : calcul raster requis côté Java** : contrairement à Copernicus Statistical API (JSON agrégé par polygone), `data.geopf.fr/wms-r` renvoie un raster brut (`image/geotiff` ou `image/x-bil;bits=32`, max 5010×5010 px) sur une BBOX en `EPSG:2154`. `pom.xml` ne contient aucune librairie GeoTIFF à ce jour ; la reprojection (WGS84 ↔ Lambert-93), la taille des grands parcs et le masquage par polygone doivent être maîtrisés sans surconsommation mémoire.
  - `stems from` : IM02, IM03 · `requires` : D01
- **IS02 — Couverture nationale LiDAR HD incomplète et évolutive** : le programme LiDAR HD IGN est publié progressivement (ex. Paris couvert, MEL/Lille sans dalle publiée à date sur `IGNF_LIDAR-HD_METADONNEE:metadata`). Sans statut distinct distinguant « territoire non couvert par l'IGN », « erreur technique temporaire » et « mesure disponible », le batch rejouerait en boucle des parcs hors couverture et les écrans afficheraient des résultats trompeurs.
  - `stems from` : IM02, IM03, IM06, IM08 · `requires` : D02
- **IS03 — Tranches de hauteur MNH et biais du bâti à formaliser** : le MNH mesure la hauteur de tout sursol (végétation et bâti présent dans le polygone du parc). Les tranches de hauteur, le traitement des pixels `NoData`/négatifs et la mention du biais bâti (en attendant un filtrage futur) doivent être définis explicitement pour éviter toute ambiguïté.
  - `stems from` : IM01, IM02, IM06 · `requires` : D03
- **IS04 — Migrations Flyway append-only et isolation du modèle LiDAR** : en production (`ddl-auto: none`), les nouvelles tables dédiées (`lidar_job`, `lidar_result`), leurs clés, index et contraintes doivent être créés par scripts Flyway append-only, sans altérer `park_area_computed`, `ndvi_job` ou `ndvi_result`, tout en préparant un futur masquage bâti.
  - `stems from` : IM01 · `requires` : D04
- **IS05 — Cadence, résilience, feature flipping et pilotage du batch dédié** : le batch interroge deux services externes gratuits IGN sans clé d'API mais soumis aux limites d'usage et aux aléas réseau. Il faut définir l'activation par feature flipping, le déclenchement manuel depuis l'administration, la cadence, les timeouts et la reprise sur erreur ou blocage.
  - `stems from` : IM02, IM03, IM08 · `requires` : D05
- **IS06 — Exposition REST/publication et lisibilité front sans surcharge de la carte** : la carte `geoservice-map-vue3` compte déjà 6 calques et le mode colorimétrique NDVI. Ajouter les restitutions MNH (panneau détail, mode colorimétrique, écran dédié) et une surcouche raster WMS/WMTS d'estompage MNH IGN expose à une surcharge visuelle, à des échecs de tuiles et impose l'attribution officielle IGN.
  - `stems from` : IM03, IM04, IM05, IM06 · `requires` : D06
- **IS07 — Cadrage d'évolution de `VegetationEvaluator` sans régression ni surinterprétation** : la dernière tâche doit proposer une évolution algorithmique combinant Sentinel-2 et MNH. Le MNH pouvant être absent, contenir du bâti et dater d'une autre période que Sentinel-2, la proposition doit formaliser la dégradation gracieuse, séparer les valeurs de travail de la calibration terrain et préserver le code existant.
  - `stems from` : IM06, IM07 · `requires` : D07

## DECISIONS

- **D01 — Acquisition MNH via les API publiques gratuites IGN Géoplateforme (`data.geopf.fr`) et calcul zonal côté backend** : aucune API payante ni clé d'API. Pour chaque parc, le client Java interroge d'abord le WFS métadonnées (`https://data.geopf.fr/wfs/ows`, `IGNF_LIDAR-HD_METADONNEE:metadata`) pour vérifier la disponibilité et lire les métadonnées de vol, puis le WMS-Raster (`https://data.geopf.fr/wms-r`, `IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93`, `EPSG:2154`) pour extraire la grille brute MNH sur l'emprise du parc et calculer les statistiques en mémoire dans le polygone. Aucune dalle raster n'est conservée sur disque.
  - `addresses` : IS01 · `requires` : CA02
  - **D01.1 — Reprojection géométrique** : conversion WGS84 (`EPSG:4326`) → Lambert-93 (`EPSG:2154`) assurée via PostGIS existant (`ST_Transform`), afin d'éviter d'alourdir `pom.xml` avec une pile SIG lourde.
  - **D01.2 — Format raster WMS-R et plafonnement de grille** : à arbitrer au raffinement — choix entre `image/x-bil;bits=32` (grille flottante 32 bits sans dépendance lourde) et `image/geotiff`, et règle d'adaptation du pas d'échantillonnage lorsque l'emprise d'un grand parc dépasse la limite IGN (5010×5010 px à 0,50 m).
- **D02 — Gestion explicite de la couverture LiDAR HD incomplète** : si le WFS métadonnées ne renvoie aucune dalle publiée pour un parc, le job bascule dans un statut distinct de non-couverture (distinct de `IN_ERROR`) et n'est pas rejoué par la reprise automatique des erreurs techniques.
  - `addresses` : IS02 · `requires` : CA03, CA04, CA05, CA06
  - **D02.1 — Trois états explicites en restitution** : les API, écrans et panneaux distinguent « MNH présent », « Territoire non couvert par LiDAR HD IGN » et « Pas encore calculé ».
- **D03 — Métriques MNH, 5 tranches de hauteur et transparence sur le bâti** : chaque mesure persistée stocke `mnh_mean`, `mnh_min`, `mnh_max`, `mnh_stddev`, `sample_count`, les métadonnées de mission (dates de vol, code mission) et 5 pourcentages de surface par tranche de hauteur :
  - `< 0,5 m` (sol / herbacé),
  - `0,5 – 2 m` (arbustif bas),
  - `2 – 5 m` (arbustif haut / jeune arbre),
  - `5 – 15 m` (strate arborée),
  - `> 15 m` (grands arbres).
  - `addresses` : IS03 · `requires` : CA01, CA02, CA05, CA06
  - **D03.1 — Nettoyage des pixels bruts** : à arbitrer au raffinement — exclusion des valeurs `NoData` IGN et règle unique pour les hauteurs négatives résiduelles (bornage à 0 ou exclusion).
  - **D03.2 — Traçabilité du biais bâti et ouverture future** : le résultat porte un indicateur `building_masked` (`false` par défaut) et la restitution précise que le MNH brut inclut le bâti présent dans le polygone, préparant un filtrage ultérieur dès que les hauteurs de bâti seront disponibles.
- **D04 — Modèle de données LiDAR isolé et migrations Flyway append-only** : deux tables dédiées (`lidar_job`, `lidar_result`), strictement séparées de `park_area_computed`, `ndvi_job` et `ndvi_result`, ciblant uniquement les parcs (`park_area_id`). Création par scripts Flyway append-only versionnés (`ddl-auto: none` en prod ; cohérence `ddl-auto: update` en dev).
  - `addresses` : IS04 · `requires` : CA01
  - **D04.1 — Clé et unicité de `lidar_job`** : clé technique `job_id`, contrainte d'unicité sans NULL sur `park_area_id` et booléen `force` pour les relances forcées.
- **D05 — Batch LiDAR dédié à déclenchement manuel, feature flipping et résilience autonome** : aucun couplage automatique dans `ComputeParkAreaV2`. La mise en file est uniquement manuelle via un bouton dédié sur la page existante (parc, ville ou EPCI, via `ComputeJobRestControler`, droits `ADMINISTRATOR` / `ASSO_MANAGER`), avec suivi d'avancement dans l'écran existant (`ComputeJobControler`). `LidarBatchJobService` consomme la file par lots avec idempotence, recyclage des jobs bloqués `IN_PROCESS` et reprise des erreurs techniques `IN_ERROR`.
  - `addresses` : IS05 · `requires` : CA03, CA04, CA09
  - **D05.1 — Feature flipping et paramètres externalisés** : interrupteur booléen `application.business.geopf.lidar` dans `ApplicationBusinessProperties` (`false` par défaut). Taille de lot, cadence de polling, timeout HTTP, limiteur de débit vis-à-vis de `data.geopf.fr` et seuils de recyclage à fixer au raffinement en configuration externalisée.
- **D06 — Double restitution front résiliente (statistiques + surcouche WMS/WMTS) et publication** : exposition REST dédiée (`GET /map/lidar/summaries`), enrichissement optionnel des vues parc (`ParkView`) et des exports JSON de publication (`ServicePublicationExporter`) sans altérer les contrats NDVI. Côté `geoservice-map-vue3` :
  1. **Statistiques par parc** : panneau détail au clic (statistiques, 5 tranches, date mission, limite bâti, état de couverture), mode colorimétrique MNH sur la couche Parcs existante et écran récapitulatif accessible `/lidar` sur le patron `/stats` / `/ndvi`.
  2. **Surcouche raster IGN** : couche WMS/WMTS d'estompage MNH (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.SHADOW`) dans le contrôleur de calques, OFF par défaut, configurable par environnement (masquée si config absente), échec de tuiles silencieux et attribution officielle IGN visible quand active.
  - `addresses` : IS06 · `requires` : CA05, CA06, CA07, CA09
  - **D06.1 — Rampe colorimétrique MNH et cohabitation visuelle** : à arbitrer au raffinement — cohérence avec le mode NDVI et le mode daltonien existants.
- **D07 — Dernière tâche : livrable de cadrage d'évolution algorithmique de `VegetationEvaluator`** : aucune modification du code de `VegetationEvaluator` dans cet epic. La dernière tâche produit un document de cadrage dédié proposant l'évolution algorithmique (croisement indices Sentinel-2 × hauteur et strates MNH, dégradation gracieuse sans MNH, gestion du biais bâti et protocole de calibration terrain), à valider avant implémentation.
  - `addresses` : IS07 · `requires` : CA08

## CAPABILITIES

- **CA01 — Persistance LiDAR isolée et migrations Flyway** : tables et entités dédiées `lidar_job` (clé technique `job_id`, unicité `park_area_id` sans NULL, statuts incluant non-couverture, booléen `force`) et `lidar_result` (`park_area_id`, statistiques MNH, 5 pourcentages par tranche de hauteur, métadonnées de mission IGN, indicateur `building_masked`), créées par scripts Flyway append-only sans toucher aux tables NDVI ni OMS.
  - `implements` : IM01, D03, D04 · `is realized by` : AV01, AV02, AV03
- **CA02 — Client IGN Géoplateforme et agrégation zonale MNH** : client Java configuré (timeout, limiteur de débit) interrogeant le WFS métadonnées IGN (`IGNF_LIDAR-HD_METADONNEE:metadata`) puis le WMS-Raster MNH (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93`, `EPSG:2154` via reprojection PostGIS), calculant en mémoire dans le polygone du parc les statistiques MNH et les 5 tranches de hauteur (exclusion `NoData`), sans archiver de dalle raster sur disque.
  - `implements` : IM02, IM03, D01, D03 · `is realized by` : AV01, AV02
- **CA03 — Batch dédié LiDAR avec gestion de couverture et résilience** : service planifié autonome (`LidarBatchJobService`), découplé de `ComputeParkAreaV2` et de `NdviBatchJobService`, consommant `lidar_job` par lots, gérant l'idempotence, la non-couverture IGN (statut distinct non rejoué en boucle), le recyclage des jobs bloqués `IN_PROCESS` et la reprise des erreurs techniques `IN_ERROR`.
  - `implements` : IM02, IM03, D02, D05 · `is realized by` : AV03, AV04
- **CA04 — Pilotage et suivi du batch LiDAR en back-office MVC** : ajout du suivi d'avancement du batch LiDAR dans l'écran existant (`ComputeJobControler`) et d'un bouton de lancement manuel (parc, ville ou EPCI, avec relance forcée) sur la page dédiée existante via `ComputeJobRestControler`, soumis aux droits existants (`ADMINISTRATOR` / `ASSO_MANAGER`).
  - `implements` : IM08, D02, D05 · `is realized by` : AV03, AV04
- **CA05 — Exposition REST MNH et export de publication** : endpoint REST dédié (`GET /map/lidar/summaries`), enrichissement optionnel des vues parc (`ParkView`) et ajout des données MNH dans les JSON générés par `ServicePublicationExporter`, avec distinction explicite des trois états (« MNH présent », « Territoire non couvert », « Pas encore calculé ») et sans rupture des contrats NDVI.
  - `implements` : IM04, D02, D03, D06 · `is realized by` : AV01, AV04, AV05
- **CA06 — Restitution front des statistiques MNH par parc** : dans `geoservice-map-vue3`, affichage des statistiques MNH et des 5 tranches dans le panneau détail au clic (avec date de mission, état de couverture et mention de la limite bâti), mode colorimétrique MNH sur la couche Parcs existante et écran récapitulatif accessible `/lidar` fondé sur le patron existant (`/stats` / `/ndvi`).
  - `implements` : IM05, IM06, D02, D03, D06 · `is realized by` : AV01, AV04, AV05
- **CA07 — Surcouche raster front WMS/WMTS d'estompage MNH IGN** : couche raster IGN (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.SHADOW`) dans le contrôleur de calques de `geoservice-map-vue3`, OFF par défaut, paramétrée par environnement (masquée si absente), avec échec de tuiles silencieux et attribution officielle IGN visible lorsqu'elle est active.
  - `implements` : IM03, IM05, IM06, D06 · `is realized by` : AV02, AV04, AV05
- **CA08 — Document de cadrage d'évolution algorithmique de `VegetationEvaluator`** : livraison en dernière tâche d'un document de proposition algorithmique décrivant le croisement indices Sentinel-2 × métriques MNH (hauteur moyenne, strates arborées, dispersion verticale), la dégradation gracieuse sans MNH, la gestion du biais bâti et le protocole de calibration terrain, sans modification du code existant de `VegetationEvaluator`.
  - `implements` : IM06, IM07, D07 · `is realized by` : AV06
- **CA09 — Feature flipping LiDAR (`application.business.geopf.lidar`)** : propriété booléenne dans `ApplicationBusinessProperties` (`false` par défaut) conditionnant l'exécution de `LidarBatchJobService`, l'affichage/accès au lancement et suivi back-office, l'exposition REST `/map/lidar/summaries` et l'export JSON LiDAR.
  - `implements` : IM02, IM04, IM08, D05, D06 · `is realized by` : AV03

## ADDED VALUES

- **AV01 — Caractérisation verticale objective des parcs** : les statistiques MNH (moyenne, min, max, écart-type) et les 5 tranches de hauteur apportent la dimension verticale (herbacé, arbustif, arboré, grands arbres) absente de la surface OMS et du NDVI 2D, tout en documentant la limite du bâti.
  - `realizes` : CA01, CA02, CA05, CA06 · `is implemented by` : US01, US02, US05, US06, US07
- **AV02 — Accès gratuit sans stockage raster lourd** : les API publiques IGN Géoplateforme (sans clé ni facturation) et l'agrégation zonale en mémoire évitent tout stockage durable de dalles GeoTIFF massives tout en persistant des indicateurs exploitables par parc.
  - `realizes` : CA01, CA02, CA07 · `is implemented by` : US01, US02, US08
- **AV03 — Exploitation isolée, pilotable et réversible** : le batch dédié (sans couplage OMS ni NDVI), le lancement manuel depuis l'administration, le suivi d'avancement et le feature flipping (`application.business.geopf.lidar`) garantissent un déploiement progressif, maîtrisé et réversible sans impact sur les traitements existants.
  - `realizes` : CA01, CA03, CA04, CA09 · `is implemented by` : US01, US03, US04
- **AV04 — Transparence et résilience face à la couverture nationale évolutive** : la gestion dédiée des territoires non couverts par LiDAR HD IGN et l'échec silencieux de la surcouche WMS/WMTS préservent la fiabilité de la carte publique et évitent les faux zéros comme les boucles d'erreur.
  - `realizes` : CA03, CA04, CA05, CA06, CA07 · `is implemented by` : US03, US04, US05, US06, US07, US08
- **AV05 — Restitution enrichie et accessible pour le grand public** : panneau détail au clic, mode colorimétrique MNH, écran récapitulatif accessible `/lidar` et surcouche d'estompage IGN (activable à la demande) offrent une lecture claire du volume végétal sans alourdir l'ouverture de la carte.
  - `realizes` : CA05, CA06, CA07 · `is implemented by` : US05, US06, US07, US08
- **AV06 — Trajectoire rigoureuse vers un diagnostic végétal multi-capteurs** : le livrable de cadrage sur `VegetationEvaluator` prépare le croisement futur Sentinel-2 × MNH (et un futur masquage du bâti) sans régression ni mise en production de seuils non calibrés.
  - `realizes` : CA08 · `is implemented by` : US09

## USER STORIES

### US01 — Persister le modèle LiDAR isolé et activer le feature flipping *(Low — implements AV01, AV02, AV03)*

As mainteneur backend, je veux créer les tables dédiées `lidar_job` et `lidar_result` par migration Flyway et contrôler la fonctionnalité par `application.business.geopf.lidar`, afin de déployer le socle LiDAR sans impacter les données OMS ni NDVI.

```gherkin
Scenario 01.1 : création des tables LiDAR en production par Flyway
  Given les scripts Flyway append-only créant lidar_job et lidar_result sont présents
  When l'application démarre en production avec ddl-auto à none
  Then la table lidar_job est créée avec sa clé technique job_id, son unicité sans NULL sur park_area_id et son statut
  And la table lidar_result est créée avec les colonnes statistiques MNH, les 5 tranches de hauteur, les métadonnées de mission et l'indicateur building_masked
  And les tables park_area_computed, vegetation_job et vegetation_results restent inchangées

Scenario 01.2 : cohérence du schéma en développement
  Given la configuration de développement active ddl-auto à update
  When l'application démarre en local
  Then les tables lidar_job et lidar_result sont créées avec le même nommage et les mêmes contraintes que les scripts Flyway

Scenario 01.3 : feature flipping désactivé par défaut
  Given la propriété application.business.geopf.lidar n'est pas activée
  When l'application démarre
  Then la fonctionnalité LiDAR est inactive
  And aucun traitement LiDAR ne s'exécute automatiquement
```

### US02 — Extraire et agréger les métriques MNH IGN par polygone de parc *(High — implements AV01, AV02)*

As service d'acquisition backend, je veux interroger les API gratuites IGN Géoplateforme (WFS métadonnées + WMS-Raster MNH) et calculer en mémoire les statistiques et 5 tranches de hauteur sur le polygone d'un parc, afin de caractériser sa structure verticale sans archiver de dalles raster.

```gherkin
Scenario 02.1 : extraction réussie pour un parc couvert par LiDAR HD IGN
  Given le parc possède un polygone valide couvert par une ou plusieurs dalles publiées dans IGNF_LIDAR-HD_METADONNEE:metadata
  And le service WMS-Raster IGN renvoie la grille MNH pour l'emprise Lambert-93 du parc
  When le client LiDAR calcule les métriques du parc
  Then les statistiques mnh_mean, mnh_min, mnh_max, mnh_stddev et sample_count sont produites à partir des pixels situés dans le polygone
  And les 5 pourcentages par tranche de hauteur (<0,5 m, 0,5-2 m, 2-5 m, 5-15 m, >15 m) sont calculés
  And les métadonnées de mission IGN et building_masked à false sont renseignées
  And aucun fichier raster brut n'est conservé sur disque

Scenario 02.2 : territoire non couvert par LiDAR HD IGN
  Given le parc possède un polygone valide sur un territoire sans dalle publiée dans le WFS métadonnées IGN
  When le client LiDAR vérifie la disponibilité des données pour ce parc
  Then le service retourne un état explicite de non-couverture
  And aucun appel WMS-Raster inutile n'est émis

Scenario 02.3 : exclusion des pixels NoData
  Given la grille MNH renvoyée par l'IGN contient des pixels NoData à l'intérieur de l'emprise
  When le client LiDAR agrège les valeurs sur le polygone du parc
  Then les pixels NoData sont exclus du calcul des statistiques, des 5 tranches et de sample_count

Scenario 02.4 : erreur technique ou dépassement de délai de l'API IGN
  Given l'API WFS ou WMS-Raster IGN répond en erreur HTTP ou dépasse le timeout configuré
  When le client LiDAR interroge l'IGN pour le parc
  Then l'échec technique est remonté avec journalisation
  And aucun résultat partiel ou erroné n'est persisté
```

### US03 — Exécuter le batch dédié LiDAR avec gestion de couverture et reprise *(Medium — implements AV03, AV04)*

As exploitant, je veux un batch planifié dédié qui consomme la file `lidar_job` par lots indépendamment de l'OMS et du NDVI, afin de collecter les données MNH de manière résiliente et sans perturber les autres calculs.

```gherkin
Scenario 03.1 : traitement nominal d'un lot de jobs LiDAR
  Given application.business.geopf.lidar est activé
  And des jobs TO_PROCESS existent dans lidar_job pour des parcs couverts par l'IGN
  When LidarBatchJobService exécute un cycle de traitement
  Then les jobs du lot sont traités via le client IGN
  And une ligne lidar_result est enregistrée pour chaque parc couvert
  And chaque job traité passe au statut PROCESSED
  But aucun job vegetation_job ni aucun calcul OMS n'est déclenché

Scenario 03.2 : parc non couvert classé sans boucle d'erreur
  Given application.business.geopf.lidar est activé
  And un job TO_PROCESS cible un parc hors couverture LiDAR HD IGN
  When LidarBatchJobService traite ce job
  Then le job passe dans le statut dédié de non-couverture
  And la tâche de reprise des erreurs techniques ne remet pas ce job en TO_PROCESS

Scenario 03.3 : reprise après erreur technique IN_ERROR
  Given un job lidar_job est en statut IN_ERROR au-delà du délai de reprise configuré
  When la tâche de reprise des erreurs LiDAR s'exécute
  Then le job repasse en TO_PROCESS pour être rejoué au cycle suivant

Scenario 03.4 : recyclage d'un job bloqué IN_PROCESS
  Given un job lidar_job reste en statut IN_PROCESS au-delà du seuil de blocage configuré
  When la tâche de recyclage LiDAR s'exécute
  Then le job repasse en TO_PROCESS pour être repris au cycle suivant

Scenario 03.5 : aucun traitement lorsque le feature flipping est désactivé
  Given application.business.geopf.lidar est à false
  And des jobs TO_PROCESS sont présents dans lidar_job
  When la planification de LidarBatchJobService se déclenche
  Then aucun job n'est consommé et aucun appel externe vers data.geopf.fr n'est émis
```

### US04 — Déclencher manuellement et suivre le batch LiDAR depuis l'administration *(Medium — implements AV03, AV04)*

As administrateur ou responsable associatif, je veux lancer manuellement le calcul LiDAR depuis la page dédiée existante et suivre son avancement dans l'écran de suivi des batchs, afin de piloter les campagnes LiDAR sur les territoires souhaités.

```gherkin
Scenario 04.1 : lancement manuel réussi sur un périmètre autorisé
  Given application.business.geopf.lidar est activé
  And l'utilisateur est authentifié avec un rôle ADMINISTRATOR ou ASSO_MANAGER autorisé sur le périmètre
  When il déclenche le calcul LiDAR pour un parc, une ville ou un EPCI depuis la page dédiée
  Then l'API répond 202 Accepted
  And les jobs correspondants sont déposés en TO_PROCESS dans lidar_job

Scenario 04.2 : demande en doublon idempotente sans relance forcée
  Given un job lidar_job existe déjà en TO_PROCESS ou IN_PROCESS pour un parc
  When une nouvelle demande manuelle non forcée est soumise pour ce parc
  Then aucun doublon n'est créé dans lidar_job

Scenario 04.3 : rejet d'une demande invalide, hors droits ou sur objet inexistant
  Given application.business.geopf.lidar est activé
  When une demande est soumise avec plusieurs périmètres simultanés, un identifiant inexistant ou un rôle non autorisé
  Then l'API rejette la demande avec le statut HTTP approprié (400, 404 ou 403)
  And aucun job n'est créé dans lidar_job

Scenario 04.4 : bouton masqué lorsque le feature flipping est désactivé
  Given application.business.geopf.lidar est à false
  And l'utilisateur est authentifié avec un rôle ADMINISTRATOR ou ASSO_MANAGER
  When il ouvre la page dédiée de lancement des calculs
  Then le bouton de lancement du calcul LiDAR n'est pas affiché

Scenario 04.5 : appel API de lancement refusé lorsque le feature flipping est désactivé
  Given application.business.geopf.lidar est à false
  And l'utilisateur est authentifié avec un rôle ADMINISTRATOR ou ASSO_MANAGER
  When il appelle directement l'endpoint de lancement du calcul LiDAR
  Then l'API refuse la demande
  And aucun job n'est créé dans lidar_job

Scenario 04.6 : suivi d'avancement dans l'écran existant des batchs
  Given application.business.geopf.lidar est activé
  And des jobs lidar_job existent dans différents statuts (TO_PROCESS, IN_PROCESS, PROCESSED, non couvert, IN_ERROR)
  When l'administrateur consulte l'écran de suivi des batchs
  Then les compteurs d'avancement du batch LiDAR sont affichés au même titre que ceux des carrés et du NDVI
```

### US05 — Exposer les mesures MNH via API REST et exports de publication *(Medium — implements AV01, AV04, AV05)*

As consommateur de l'API publique et processus de publication, je veux récupérer les résumés MNH des parcs via un endpoint REST dédié, les vues parc et les JSON de publication, afin d'alimenter les écrans publics sans altérer les contrats NDVI.

```gherkin
Scenario 05.1 : lecture nominale des résumés MNH d'un territoire
  Given application.business.geopf.lidar est activé
  And des mesures lidar_result existent pour des parcs du territoire demandé
  When le client appelle GET /map/lidar/summaries pour ce territoire
  Then l'API répond 200 OK avec pour chaque parc les statistiques MNH, les 5 tranches de hauteur, la date de mission, l'indicateur building_masked et l'état de couverture
  And les compteurs de synthèse (total, couverts, non couverts, non calculés) sont fournis

Scenario 05.2 : territoire partiellement couvert ou sans donnée MNH
  Given application.business.geopf.lidar est activé
  And le territoire contient des parcs non couverts par l'IGN et des parcs pas encore calculés
  When le client appelle GET /map/lidar/summaries pour ce territoire
  Then l'API répond 200 OK en distinguant explicitement « Territoire non couvert » et « Pas encore calculé »
  And aucune valeur zéro fictive n'est renvoyée pour les métriques absentes

Scenario 05.3 : paramètre de territoire invalide ou inexistant
  Given application.business.geopf.lidar est activé
  When le client appelle GET /map/lidar/summaries avec un identifiant de territoire invalide ou inexistant
  Then l'API renvoie une réponse d'erreur adaptée (400 ou 404) sans données fallacieuses

Scenario 05.4 : export de publication lorsque le feature flipping est activé
  Given application.business.geopf.lidar est activé
  And des mesures lidar_result existent pour le territoire
  When le batch de publication génère les fichiers JSON du territoire
  Then les données MNH sont publiées pour ce territoire
  And les fichiers JSON NDVI et leurs schémas restent strictement inchangés

Scenario 05.5 : export de publication lorsque le feature flipping est désactivé
  Given application.business.geopf.lidar est à false
  When le batch de publication génère les fichiers JSON du territoire
  Then aucune donnée MNH n'est publiée
  And les fichiers JSON NDVI et leurs schémas restent strictement inchangés
```

### US06 — Consulter les statistiques MNH d'un parc sur la carte *(Medium — implements AV01, AV04, AV05)*

As visiteur public, je veux lire les statistiques MNH et les 5 tranches de hauteur au clic d'un parc et colorer la couche Parcs selon le MNH, afin de visualiser la hauteur de canopée directement sur la carte.

```gherkin
Scenario 06.1 : consultation du détail MNH au clic d'un parc mesuré
  Given la carte publique affiche un parc disposant d'une mesure MNH
  When le visiteur clique sur ce parc
  Then le panneau « Détail des données » affiche les statistiques MNH (moyenne, min, max, écart-type), la répartition sur les 5 tranches de hauteur et la date d'acquisition IGN
  And une mention explicite indique que le MNH brut inclut le bâti présent dans le parc

Scenario 06.2 : clic sur un parc non couvert ou pas encore calculé
  Given la carte publique affiche un parc sans mesure MNH
  When le visiteur clique sur ce parc
  Then le panneau affiche explicitement « Territoire non couvert par LiDAR HD IGN » ou « MNH pas encore calculé » selon l'état du parc
  And aucune hauteur simulée ou nulle par défaut n'est affichée

Scenario 06.3 : activation du mode colorimétrique MNH
  Given la couche Parcs est affichée sur la carte publique
  And le mode colorimétrique MNH est désactivé
  When le visiteur active le mode colorimétrique MNH
  Then les parcs mesurés sont recolorés selon la rampe MNH
  And les parcs sans mesure gardent une couleur neutre distincte
  And le nombre de calques dans le contrôleur de calques n'augmente pas

Scenario 06.4 : désactivation du mode colorimétrique MNH
  Given le mode colorimétrique MNH est activé sur la couche Parcs
  When le visiteur désactive le mode colorimétrique MNH
  Then la couche Parcs retrouve sa coloration d'origine
```

### US07 — Consulter l'écran récapitulatif accessible `/lidar` *(Medium — implements AV01, AV04, AV05)*

As visiteur public, je veux consulter un écran récapitulatif accessible des mesures MNH par parc, afin de comparer la structure verticale des parcs d'un territoire.

```gherkin
Scenario 07.1 : affichage nominal de l'écran /lidar
  Given la fonctionnalité LiDAR est active et le territoire possède des mesures MNH
  When le visiteur accède à /lidar
  Then une table accessible liste les parcs avec statistiques MNH, 5 tranches de hauteur, date de mission et état de couverture
  And les compteurs de couverture et la mention sur la limite du bâti sont visibles

Scenario 07.2 : territoire non couvert ou sans mesure MNH
  Given le territoire sélectionné ne dispose d'aucune mesure MNH
  When le visiteur accède à /lidar pour ce territoire
  Then un message clair indique l'absence de couverture ou de calcul MNH
  And aucune valeur trompeuse à zéro n'est affichée

Scenario 07.3 : erreur de chargement de l'API REST LiDAR
  Given l'API /map/lidar/summaries répond en erreur ou est indisponible
  When le visiteur accède à /lidar
  Then un message d'erreur accessible est affiché
  And aucune donnée erronée n'est rendue
```

### US08 — Activer la surcouche cartographique WMS/WMTS d'estompage MNH IGN *(Low — implements AV02, AV04, AV05)*

As visiteur public, je veux activer ou désactiver la surcouche d'estompage MNH IGN dans le contrôleur de calques, afin d'observer le relief de la canopée sans ralentir l'ouverture de la carte.

```gherkin
Scenario 08.1 : surcouche MNH inactive par défaut à l'ouverture
  Given la configuration front de la couche WMS/WMTS MNH IGN est renseignée
  When le visiteur ouvre la carte publique
  Then la surcouche d'estompage MNH est désactivée par défaut
  And aucune requête de tuiles MNH n'est émise vers data.geopf.fr avant activation

Scenario 08.2 : activation de la surcouche avec attribution IGN
  Given la carte publique est chargée avec une configuration MNH valide
  When le visiteur active la surcouche d'estompage MNH IGN dans le contrôleur de calques
  Then les tuiles d'estompage s'affichent au-dessus du fond de carte
  And le calque Parcs reste intact
  And l'attribution officielle IGN est visible

Scenario 08.3 : échec silencieux des tuiles IGN
  Given la surcouche d'estompage MNH IGN est activée
  When une ou plusieurs tuiles échouent ou sont absentes sur une zone non couverte
  Then l'échec reste silencieux sans message bloquant
  And le fond de carte et la couche Parcs demeurent pleinement utilisables

Scenario 08.4 : surcouche masquée si la configuration front est absente
  Given la configuration front de la couche WMS/WMTS MNH IGN est absente ou incomplète
  When le visiteur ouvre la carte publique
  Then la surcouche d'estompage MNH n'apparaît pas dans le contrôleur de calques
  And aucun appel de tuiles MNH n'est déclenché
```

### US09 — Produire le cadrage d'évolution algorithmique de `VegetationEvaluator` (dernière tâche) *(Medium — implements AV06)*

As Product Owner, je veux disposer d'un document de cadrage proposant l'intégration des métriques MNH dans `VegetationEvaluator`, afin de valider scientifiquement l'évolution avant toute modification du code d'évaluation végétale.

```gherkin
Scenario 09.1 : livraison d'une proposition algorithmique complète
  Given les indicateurs MNH et les 5 tranches de hauteur sont définis dans cet epic
  When la dernière tâche de cadrage est réalisée
  Then un document de proposition formalise le croisement des indices Sentinel-2 avec la hauteur et les strates MNH
  And il précise les règles de dégradation gracieuse en l'absence de MNH
  And il documente la gestion du biais bâti (avec piste d'intégration future des hauteurs de bâti) et le protocole de calibration terrain requis

Scenario 09.2 : préservation du code existant de VegetationEvaluator
  Given cet epic concerne la proposition d'évolution en dernière tâche
  When la livraison de l'epic est terminée
  Then le code et les scores produits par VegetationEvaluator restent strictement inchangés
```

## DEPENDENCIES

### Hard

- **DH1 — Migrations Flyway append-only écrites et appliquées en production** : création des tables `lidar_job` et `lidar_result` (colonnes MNH, 5 tranches, métadonnées de mission, `building_masked`, contraintes d'unicité et index ; `ddl-auto: none` en prod — D04).
- **DH2 — Accessibilité des API publiques gratuites IGN Géoplateforme (`data.geopf.fr`)** : flux sortant backend vers le WFS métadonnées (`IGNF_LIDAR-HD_METADONNEE:metadata`) et le WMS-Raster MNH (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93`), et flux navigateur vers le WMS/WMTS d'estompage MNH (`IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.SHADOW`).
- **DH3 — PostGIS opérationnel pour la reprojection `EPSG:4326` → `EPSG:2154`** : `ST_Transform` requis pour projeter les polygones de parcs en Lambert-93 lors des requêtes WMS-Raster IGN (D01.1).
- **DH4 — Déploiement backend `geoservice-isochrone-v2` avec planification et feature flipping** : `@EnableScheduling` actif (`SchedulerConfig`) et propriété `application.business.geopf.lidar` portée par `ApplicationBusinessProperties` (`false` par défaut, activable par environnement).
- **DH5 — Déploiement front `geoservice-map-vue3`** : intégration du panneau détail MNH, du mode colorimétrique MNH, de la route `/lidar` et de la surcouche WMS/WMTS d'estompage MNH configurée par environnement.
- **DH6 — Arbitrages techniques de raffinement avant codage du client raster** : choix du format raster WMS-R (`image/x-bil;bits=32` vs `image/geotiff`) avec règle de plafonnement de grille (D01.2), et règle unique de traitement des hauteurs négatives résiduelles (D03.1).

### Soft

- **DS1 — Déploiement progressif de la couverture LiDAR HD IGN** : l'absence de dalles publiées sur certains territoires (ex. MEL/Lille constatée au cadrage) ne bloque pas la livraison ; le développement et la validation peuvent s'appuyer sur des territoires déjà publiés (ex. Paris) et le statut de non-couverture protège les autres.
- **DS2 — Calibrage fin des paramètres d'exécution du batch (`D05.1`)** : taille de lot, intervalle de polling, timeout HTTP, limiteur de débit vis-à-vis de `data.geopf.fr` et seuils de recyclage ajustables en configuration après essais réels.
- **DS3 — Arbitrage de la rampe colorimétrique MNH (`D06.1`)** : harmonisation avec le mode NDVI et le mode daltonien existants, recommandée avant la mise en production front mais non bloquante pour le socle backend.
- **DS4 — Mise à jour de la page méthodologie publique (`/information`)** : pédagogie sur le MNH, les 5 tranches de hauteur et l'inclusion du bâti dans le MNH brut ; recommandée mais non bloquante.
- **DS5 — Disponibilité future d'une source de hauteurs de bâti** : hors périmètre immédiat (`OOS5`), identifiée comme levier ultérieur pour activer le masquage bâti (`building_masked`) et affiner l'évolution de `VegetationEvaluator` (`US09`).

## APPENDIX

### Vérification des sources externes (2026-12-14)

- **Source initiale écartée (`OOS1`)** : `https://data.europa.eu/data/datasets/f090116f-7345-458f-9d04-37902f1cfd83` (*Open Topographic Lidar Data*, Geological Survey Ireland, `data.gov.ie`) — couvre uniquement l'Irlande (`EPSG:2157`, 2015–2021).
- **Source retenue (IGN Géoplateforme, Licence Ouverte 2.0, sans clé d'API)** :
  - WFS métadonnées : `https://data.geopf.fr/wfs/ows` · couche `IGNF_LIDAR-HD_METADONNEE:metadata` (expose `date_debut_acquisition`, `date_fin_acquisition`, `code_mission`, `capteur`, `url_mnh`, `url_mns`, `url_mnt`, `url_npl`).
  - WMS-Raster MNH brut (`EPSG:2154`, résolution native 0,50 m, max 5010×5010 px, formats `image/geotiff`, `image/x-bil;bits=32`, `image/png`) : `https://data.geopf.fr/wms-r` · couche `IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93`.
  - WMS/WMTS estompage MNH (front) : `https://data.geopf.fr/wms-r/wms` ou `https://data.geopf.fr/wmts` · couche `IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.SHADOW`.
  - Constat de couverture vérifié au 2026-12-14 : dalles publiées présentes sur Paris (`BBOX=651000,6861000,653000,6863000,EPSG:2154`), aucune dalle publiée sur l'emprise Lille/MEL (`BBOX=690000,7050000,715000,7075000,EPSG:2154`).

### Ancrage code vérifié (`geoservice-isochrone-v2`)

- Configuration métier : `config/property/ApplicationBusinessProperties.java` (future propriété `application.business.geopf.lidar`).
- Appels Géoplateforme déjà présents : `extern/ign/isochrone/client/ClientIsoChroneApiV2.java` (`https://data.geopf.fr/navigation/isochrone`) et fonds WMTS IGN dans les templates Leaflet.
- Modèles et patrons végétation de référence (conservés intacts) : `extern/vegetation/VegetationBatchJobService.java`, `model/admin/VegetationJob.java`, `model/vegetation/VegetationResults.java`, `controller/geojson/VegetationController.java`, `extern/vegetation/VegetationEvaluator.java`.
- Pilotage et suivi back-office existants : `controller/mvc/admin/ComputeJobControler.java` et `controller/rest/ComputeJobRestControler.java` (`/mvc/ajax/jobs/api`).
- Publication et cartes : `service/export/ServicePublicationExporter.java`, `service/map/GeoMapServiceV2.java`.
- Dépendances `pom.xml` : Spring Boot 4.2.0, Java 21, `spring-boot-starter-restclient`, PostgreSQL + Hibernate Spatial + JTS 1.20.0, Flyway 13.13.0, aucune dépendance GeoTIFF/GDAL présente à date.

## DOCUMENT METADATA

| Champ | Valeur |
|---|---|
| Epic | Intégration des données LiDAR MNH par parc |
| Slug | `integration-lidar-parc` |
| Product Owner | cunvoas |
| Trimestre cible | 2027-Q1 |
| Statut | Framing v1.0 — toutes couches validées, Quality Gate passé (2026-12-14) |
| Date | 2026-12-14 |
| Base code | repo `cunvoas/opendata-tools`, branche `feat/vege3` @ `60de178` (`geoservice-isochrone-v2` + front `geoservice-map-vue3`) |
| Feature flipping | `application.business.geopf.lidar` (`false` par défaut) |
| Décisions ouvertes (raffinement) | D01.2 (format raster WMS-R et plafonnement grille), D03.1 (traitement hauteurs négatives résiduelles), D05.1 (paramètres d'exécution batch), D06.1 (rampe colorimétrique MNH) |
| Documents liés | `ndvi-par-parc-park-area-computed-framing.md`, `ndvi-parc-restitution-framing.md`, `recuperation-ndvi-parc-framing.md`, `../evaluation-vegetale-framing.md` |
| Version | 1.0 |
