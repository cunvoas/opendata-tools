# Framing — Application dédiée LiDAR MNH (`geoservice-lidar`)

**Epic :** Application dédiée LiDAR MNH (slug : `lidar-app`)
**Product Owner :** cunvoas · **Trimestre cible :** 2027-Q1 · **Statut :** Framing v1.0 — toutes couches validées
**Source amont :** `evolution-vegetation-evaluator-lidar-framing.md` (cadrage algorithmique). L'implémentation LiDAR non commitée a été retirée de `geoservice-isochrone-v2` et `geoservice-map-vue3` ; les impacts en sont déduits en Appendix.

## SCOPE

### In scope

- **S01 — Application Spring Boot dédiée `geoservice-lidar`** : même stack que `geoservice-isochrone-v2` (Spring Boot 4.2.0, Java 21, PostgreSQL + PostGIS, Hibernate Spatial, Flyway, Lombok), déployée sur le **LAN uniquement**, sans endpoint public.
- **S02 — Schéma `lidar` isolé sur la base partagée** : migrations Flyway dédiées, aucune écriture dans le schéma `public` ni dans le schéma `bati`.
- **S03 — Acquisition IGN LiDAR HD MNH** : WFS métadonnées `IGNF_LIDAR-HD_METADONNEE:metadata`, vérification de couverture, WMS-R `IGNF_LIDAR-HD_MNH_ELEVATION.ELEVATIONGRIDCOVERAGE.LAMB93` en `image/x-bil;bits=32`, agrégation zonale en mémoire sur le polygone du parc (reprise du code non commité), sans stockage raster sur disque.
- **S04 — File `lidar_job` par parc et batch résilient** : statuts `TO_PROCESS` → `IN_PROCESS` → `PROCESSED` / `IN_ERROR` / `NOT_COVERED`, idempotence par `park_area_id`, recyclage des `IN_PROCESS` bloqués, reprise des `IN_ERROR`, `NOT_COVERED` jamais rejoué.
- **S05 — API REST de gestion de batch par périmètre** : dépôt par parc, ville ou EPCI (patron carre / Copernicus), jeton + rôle `ADMINISTRATOR`, compteurs d'avancement, écran de suivi.
- **S06 — Résultats `lidar_result` dans le schéma `lidar`** : statistiques MNH, 5 tranches de hauteur, métadonnées de mission IGN, indicateur `building_masked = false`.
- **S07 — API de lecture LAN des mesures LiDAR** : endpoint versionné par parc/territoire distinguant `COVERED` / `NOT_COVERED` / `NOT_COMPUTED`.
- **S08 — Référentiel isochrone en lecture seule** : lecture de `park_area`, `parc_jardin`, `park_area_computed`, `city`, `adm_com2commune` du schéma `public`, sans clé étrangère ni écriture.
- **S09 — Retrait du LiDAR de l'isochrone et du front** : le code LiDAR non commité est retiré de `geoservice-isochrone-v2` et `geoservice-map-vue3` (fichiers dédiés supprimés, modifications des fichiers partagés annulées) ; seules les nouvelles apps `geoservice-bati`, `geoservice-lidar` et les framing docs conservent l'implémentation.

### Out of scope (avec raison)

| # | Hors périmètre | Raison |
|---|---|---|
| OOS1 | Conservation du code LiDAR dans `geoservice-isochrone-v2` / `geoservice-map-vue3` | Décision PO : retrait complet, retour à l'implémentation sans LiDAR |
| OOS2 | Évolution V2 de `VegetationEvaluator` | Objet du cadrage `evolution-vegetation-evaluator-lidar-framing.md` (US09/CA08 parent), à valider séparément |
| OOS3 | Exposition publique / front `geoservice-map-vue3` | Décision PO : app LAN, segmentation du risque |
| OOS4 | Écriture dans le schéma `public` (`lidar_job` / `lidar_result` existants) ou dans `bati` | Schéma dédié `lidar`, base partagée mais modèle cloisonné |
| OOS5 | Stockage durable de dalles raster GeoTIFF / LAZ | Seules les statistiques agrégées par parc sont persistées |
| OOS6 | Masquage des hauteurs de bâtiment (`building_masked = true`) | Source bâti non raccordée ; le champ est préparé à `false` |
| OOS7 | Points de story | Règle framing : pas d'estimation de charge |

## IMPACTS

- **IM01 — Nouvelle application Spring Boot `geoservice-lidar` LAN** : projet distinct sur la même stack, configuration par profils Spring (OpenBao non déployé), API batch protégée jeton + rôle, aucune exposition hors LAN.
  - `raises` : IS01 · `requires` : CA01, CA08
- **IM02 — Modèle isolé dans le schéma `lidar`** : migration Flyway dédiée créant `lidar.lidar_job` et `lidar.lidar_result` ; aucune table `public.lidar_*` résiduelle (code non commité retiré).
  - `raises` : IS02, IS03 · `requires` : CA01, CA02
- **IM03 — Client IGN LiDAR HD et agrégation BIL en mémoire** : reprise du protocole WFS + WMS-R `image/x-bil;bits=32`, reprojection Lambert-93 par PostGIS, limiteur de débit IGN, calcul des statistiques et des 5 tranches.
  - `raises` : IS03, IS06 · `requires` : CA03
- **IM04 — Retrait des impacts LiDAR dans isochrone et le front** : suppression des fichiers LiDAR non commités et annulation des ajouts dans les fichiers partagés (`ApplicationBusinessProperties`, contrôleurs, vues, exports, i18n, templates, `config.js`, routes, `AppCarte`, `HeaderAsso`, `Isochrone`, `vite.config.js`, `deployGhP.sh`).
  - `raises` : IS03, IS07 · `requires` : CA01, CA02
- **IM05 — File `lidar_job` et batch planifié résilient** : reprise du patron carre/Copernicus étendu au statut `NOT_COVERED`, idempotence par parc, recyclage, reprise, feature flipping `false` par défaut.
  - `raises` : IS05 · `requires` : CA04, CA08
- **IM06 — API REST batch et écran de suivi** : dépôt parc / ville / EPCI, compteurs incluant `notCovered`, page d'avancement ; consommation des identifiants de parcs depuis le référentiel isochrone en lecture seule.
  - `raises` : IS04, IS05, IS07 · `requires` : CA05, CA06
- **IM07 — API de lecture versionnée des résultats LiDAR** : restitution des mesures et de l'état de couverture en LAN, sans exposition publique.
  - `raises` : IS07 · `requires` : CA07

## ISSUES

- **IS01 — Nouvelle application = nouvelle chaîne d'exploitation** : second build, second déploiement, seconde configuration et seconde observabilité sur le LAN, en parallèle d'isochrone et de `geoservice-bati`.
  - `stems from` : IM01 · `requires` : D01
- **IS02 — Base PostgreSQL partagée, schéma `lidar` cloisonné** : cohabitation avec les schémas `public` (isochrone) et `bati` sur la même instance ; droits, migrations et `search_path` doivent éviter toute écriture croisée.
  - `stems from` : IM02 · `requires` : D02
- **IS03 — Retrait propre du code LiDAR non commité** : le retrait doit couvrir les fichiers dédiés et toutes les modifications des fichiers partagés d'isochrone et du front, sans toucher aux autres changements du dépôt ; les tests et builds existants doivent repasser sur la version sans LiDAR.
  - `stems from` : IM02, IM03, IM04 · `requires` : D02, D03- **IS04 — Dépendance de lecture au référentiel d'isochrone** : les géométries de parcs (`park_area`, `parc_jardin`, `park_area_computed`) et la hiérarchie territoriale (`city`, `adm_com2commune`) appartiennent au schéma `public` non contrôlé par cet epic ; renommage ou migration de l'app voisine casserait le batch et les filtres.
  - `stems from` : IM06 · `requires` : D06
- **IS05 — Couverture LiDAR HD IGN incomplète** : certains territoires n'ont pas de dalles publiées (constat Paris couvert, MEL/Lille non couvert au cadrage parent). Sans statut `NOT_COVERED` distinct de `IN_ERROR`, le batch rejouerait en boucle et l'API présenterait des zéros trompeurs.
  - `stems from` : IM05, IM06 · `requires` : D04, D05
- **IS06 — Limites IGN et agrégation raster en mémoire** : débit WMS-R limité (`x-ratelimit-limit-second: 1`), HTTP 429, timeouts, grille BIL plafonnée (max 5010 px, limite interne 2048), pixels `NoData`, hauteurs négatives résiduelles, polygones dégénérés ou sans contour.
  - `stems from` : IM03 · `requires` : D03
- **IS07 — Contrat de lecture LAN et cohabitation de deux API LiDAR** : deux contrats coexistent temporairement (`/map/lidar/summaries` dans isochrone, `/api/v1/lidar/...` dans la nouvelle app) ; les consommateurs internes doivent savoir lequel fait foi.
  - `stems from` : IM04, IM06, IM07 · `requires` : D07, D08

## DECISIONS

- **D01 — Application `geoservice-lidar` Spring Boot dédiée, LAN uniquement** : même stack et versions qu'isochrone, aucun code partagé, configuration par profils Spring (OpenBao non déployé), filtre réseau sur l'adresse distante, feature flipping `false` par défaut.
  - `addresses` : IS01 · `requires` : CA01, CA08
- **D02 — Schéma `lidar` isolé, LiDAR retiré d'isochrone et du front** : toutes les tables de la nouvelle app vivent dans le schéma `lidar` (`ddl-auto: none` en prod, Flyway dédié) ; aucune table `public.*` n'est créée ni modifiée ; le code LiDAR et la migration `v2.2.5_lidar_tables.sql` d'isochrone sont supprimés, les modifications des fichiers partagés annulées.
  - `addresses` : IS02, IS03 · `requires` : CA01, CA02
  - **D02.1 — Retrait sans perte hors LiDAR** : seuls les fichiers et hunks LiDAR d'isochrone et de `geoservice-map-vue3` sont retirés ; les nouveaux projets `geoservice-bati`, `geoservice-lidar` et les documents de framing sont conservés.
- **D03 — Acquisition IGN WFS + WMS-R BIL 32 bits et agrégation zonale en mémoire** : vérification WFS des dalles puis requête WMS-R `image/x-bil;bits=32` en `EPSG:2154`, reprojection via `ST_Transform` PostGIS, grille plafonnée, exclusion `NoData`, bornage des hauteurs négatives résiduelles, 5 tranches, aucune écriture disque, limiteur de débit et retry unique sur HTTP 429.
  - `addresses` : IS03, IS06 · `requires` : CA03
  - **D03.1 — Paramètres de grille et de débit** : à ajuster au raffinement en configuration (`resolution-m`, `max-grid-size`, `rate-limit-per-second`, timeout).
- **D04 — File `lidar_job` par parc sur le patron carre/Copernicus étendu** : unicité par `park_area_id`, statuts `TO_PROCESS` / `IN_PROCESS` / `PROCESSED` / `IN_ERROR` / `NOT_COVERED`, marquage `IN_PROCESS` avant appel IGN, recyclage des `IN_PROCESS` bloqués, reprise quotidienne des `IN_ERROR`, jamais de reprise des `NOT_COVERED`, booléen `force`.
  - `addresses` : IS05 · `requires` : CA04
  - **D04.1 — Paramètres d'exécution du batch** : à arbitrer au raffinement — taille de lot, cadence, seuils de recyclage.
- **D05 — API REST de gestion de batch par périmètre + écran de suivi** : dépôt par parc (`parkId`), ville (`cityId`) ou EPCI (`com2coId`) avec année facultative et `force`, répond `202` avec le nombre de parcs mis en file, compteurs incluant `notCovered`, jeton + rôle `ADMINISTRATOR`, écran de suivi sur le patron carre/NDVI.
  - `addresses` : IS05 · `requires` : CA05
- **D06 — Référentiel isochrone en lecture seule, sans clé étrangère** : requêtes `SELECT` sur `public.park_area`, `public.parc_jardin`, `public.park_area_computed`, `public.city`, `public.adm_com2commune`, reprojection `ST_Transform` ; aucune écriture, aucune FK, erreur explicite si le référentiel est illisible.
  - `addresses` : IS04 · `requires` : CA06
- **D07 — Résultats `lidar_result` dans le schéma `lidar`** : colonnes équivalentes à la migration parente (métadonnées mission, statistiques MNH, 5 tranches, `building_masked = false`), insertion d'une mesure par calcul, pas de modification du schéma `public.lidar_result`.
  - `addresses` : IS07 · `requires` : CA02, CA04
- **D08 — API de lecture des mesures LiDAR versionnée** : contrat REST `/api/v1/lidar/...` en LAN par parc/territoire, états explicites `COVERED` / `NOT_COVERED` / `NOT_COMPUTED`, aucune valeur `0` fictive ; `/map/lidar/summaries` de l'app isochrone reste en place hors de cet epic (contrat concurrent documenté).
  - `addresses` : IS07 · `requires` : CA07

## CAPABILITIES

- **CA01 — Socle applicatif LAN et schéma `lidar`** : projet `geoservice-lidar` sur la stack isochrone, profils Spring, filtre LAN, Flyway dédié au schéma `lidar`, aucun code partagé, aucune écriture hors schéma.
  - `implements` : IM01, IM02, IM04, D01, D02, D02.1 · `is realized by` : AV03, AV04
- **CA02 — Modèle `lidar_job` / `lidar_result` dans le schéma `lidar`** : file par parc avec contrainte d'unicité et statuts dont `NOT_COVERED`, résultats MNH avec 5 tranches, métadonnées mission et `building_masked`.
  - `implements` : IM02, IM04, D02, D07 · `is realized by` : AV01, AV03, AV05
- **CA03 — Client IGN LiDAR HD et agrégateur zonal BIL** : WFS métadonnées + WMS-R `image/x-bil;bits=32`, PostGIS `ST_Transform`, limiteur de débit/429, grille plafonnée, agrégation en mémoire avec exclusion `NoData` et bornage des négatifs résiduels.
  - `implements` : IM03, D03, D03.1 · `is realized by` : AV01, AV02
- **CA04 — Batch `lidar_job` résilient par parc** : service planifié, idempotence, statut `NOT_COVERED` non rejoué, recyclage `IN_PROCESS`, reprise `IN_ERROR`, reprise/recalcul forcé, feature flipping.
  - `implements` : IM05, D04, D04.1, D07 · `is realized by` : AV03, AV05
- **CA05 — API REST batch par parc / ville / EPCI et écran de suivi** : dépôt contrôlé jeton + rôle, réponse `202`, compteurs dont `notCovered`, page d'avancement.
  - `implements` : IM06, D05 · `is realized by` : AV03, AV04
- **CA06 — Lecture seule du référentiel isochrone** : requêtes `SELECT` sans FK sur parcs, territoires et calculs, aucune écriture, gestion explicite du référentiel indisponible.
  - `implements` : IM06, D06 · `is realized by` : AV04, AV05
- **CA07 — API de lecture LiDAR versionnée et états de couverture** : endpoint `/api/v1/lidar/...` restituant mesures et statut `COVERED` / `NOT_COVERED` / `NOT_COMPUTED`, sans exposition publique.
  - `implements` : IM07, D08 · `is realized by` : AV02, AV05, AV06
- **CA08 — Feature flipping LiDAR (`application.lidar.batch.enabled`)** : propriété `false` par défaut conditionnant batch, dépôt de lots et écran.
  - `implements` : IM01, IM05, D01 · `is realized by` : AV03

## ADDED VALUES

- **AV01 — Acquisition MNH officielle sans stockage raster** : le WFS + WMS-R BIL IGN et l'agrégation en mémoire produisent les statistiques verticales (moyenne, min, max, écart-type) et les 5 tranches de hauteur sans stocker de dalles.
  - `realizes` : CA02, CA03 · `is implemented by` : US02
- **AV02 — Lecture fiable de la couverture LiDAR** : distinction explicite entre territoire couvert, non couvert par l'IGN et non calculé — pas de zéros fictifs, pas de boucle d'erreur sur les zones non publiées.
  - `realizes` : CA03, CA07 · `is implemented by` : US02, US05
- **AV03 — Exploitation isolée, pilotable et réversible** : app dédiée LAN, file idempotente, reprise, feature flipping `false` par défaut, écran de suivi, sans impact sur isochrone ni sur `geoservice-bati`.
  - `realizes` : CA01, CA02, CA04, CA05, CA08 · `is implemented by` : US01, US03, US04, US06
- **AV04 — Réutilisation du référentiel existant sans duplication** : lecture seule des parcs et territoires du schéma isochrone, aucune copie ni clé étrangère cross-schema.
  - `realizes` : CA01, CA05, CA06 · `is implemented by` : US01, US04, US06
- **AV05 — Mesure traçable et prête pour le croisement multi-capteurs** : métadonnées de mission IGN, date d'acquisition, résolution, indicateur `building_masked` et valeurs brutes par parc, consommables par l'évolution V2 de `VegetationEvaluator`.
  - `realizes` : CA02, CA04, CA06, CA07 · `is implemented by` : US03, US05
- **AV06 — Contrat de lecture LAN prêt pour l'intégration future** : API `/api/v1/lidar/` versionnée permettant à une app consommatrice (isochrone, front futur) de lire les résultats sans couplage de code.
  - `realizes` : CA07 · `is implemented by` : US05

## USER STORIES

### US01 — Créer le socle `geoservice-lidar` isolé dans le schéma `lidar` *(Low — implements AV03, AV04)*

As mainteneur backend, je veux un projet Spring Boot dédié qui démarre sur le schéma `lidar` avec son Flyway et le flipping désactivé, afin de déployer le socle sans toucher ni au schéma `public` ni à `bati`.

```gherkin
Scenario 01.1 : démarrage sur le schéma lidar
  Given la configuration active le profil LAN et le schéma lidar
  When l'application geoservice-lidar démarre avec ddl-auto à none
  Then les migrations Flyway du schéma lidar sont appliquées
  And aucune table des schémas public ou bati n'est créée ni modifiée

Scenario 01.2 : feature flipping désactivé par défaut
  Given la propriété de flipping du batch lidar n'est pas renseignée
  When l'application démarre
  Then le batch lidar est inactif
  And aucun job lidar_job n'est consommé

Scenario 01.3 : application non exposée hors LAN
  Given le profil LAN est actif
  When une requête provient d'une adresse hors LAN
  Then l'application répond 403

Scenario 01.4 : code LiDAR non commité d'isochrone préservé
  Given le code LiDAR non commité de geoservice-isochrone-v2 est présent
  When le socle geoservice-lidar est livré
  Then ces fichiers et la migration v2.2.5_lidar_tables.sql sont inchangés
  And aucune écriture n'est faite dans public.lidar_job ni public.lidar_result
```

### US02 — Acquérir les statistiques MNH IGN par parc *(High — implements AV01, AV02)*

As service d'acquisition, je veux vérifier la couverture WFS puis agréger le BIL WMS-R en mémoire sur le polygone du parc, afin de produire les statistiques MNH et les 5 tranches sans stocker de raster.

```gherkin
Scenario 02.1 : parc couvert par des dalles LiDAR HD
  Given un parc avec un contour polygonal valide et des dalles publiées dans le WFS IGN
  When le client interroge le WMS-R en image/x-bil;bits=32 sur la grille Lambert-93 du parc
  Then les statistiques mnhMean, mnhMin, mnhMax, mnhStddev et sampleCount sont calculées
  And les 5 pourcentages par tranche de hauteur sont calculés
  And les métadonnées de mission, résolution et buildingMasked à false sont renseignées
  And aucun fichier raster n'est écrit sur disque

Scenario 02.2 : parc hors couverture LiDAR HD
  Given le WFS métadonnées ne renvoie aucune dalle intersectant le parc
  When le client vérifie la couverture
  Then l'issue est NOT_COVERED
  And aucun appel WMS-R n'est émis

Scenario 02.3 : parc sans contour polygonal
  Given le parc n'a pas de contour polygonal ou un contour vide
  When le batch traite le parc
  Then le job passe au statut NOT_COVERED
  And aucun appel IGN n'est émis

Scenario 02.4 : pixels NoData et hauteurs négatives résiduelles
  Given la grille BIL contient des valeurs NoData et des hauteurs entre -1 et 0 m
  When l'agrégateur calcule les statistiques dans le polygone
  Then les pixels NoData et aberrants sont exclus
  And les hauteurs résiduelles entre -1 et 0 m sont bornées à 0 m

Scenario 02.5 : erreur technique IGN ou limite de débit
  Given le WMS-R renvoie une erreur HTTP ou dépasse le timeout
  When le client interroge l'IGN pour le parc
  Then l'erreur technique est remontée et journalisée
  And aucun résultat partiel n'est persisté
```

### US03 — Consommer la file `lidar_job` avec reprise et statut non couvert *(Medium — implements AV03, AV05)*

As exploitant, je veux un batch planifié qui consomme `lidar_job` par lots avec idempotence, recyclage et reprise, afin de collecter les mesures sans rejouer en boucle les territoires non couverts.

```gherkin
Scenario 03.1 : traitement nominal d'un job parc
  Given le flipping du batch lidar est activé
  And un job lidar_job est en statut TO_PROCESS
  When le service planifié exécute un cycle
  Then le job passe par IN_PROCESS puis PROCESSED
  And une ligne lidar_result est enregistrée dans le schéma lidar

Scenario 03.2 : job non couvert jamais rejoué automatiquement
  Given un job lidar_job est en statut NOT_COVERED
  When les tâches de recyclage et de reprise s'exécutent
  Then le job reste en NOT_COVERED

Scenario 03.3 : demande idempotente et relance forcée
  Given un job existe déjà en TO_PROCESS pour un parc
  When une demande non forcée est soumise pour ce parc
  Then aucun doublon n'est créé
  And une demande forcée remet le job en TO_PROCESS si aucune mesure n'est attendue en cours

Scenario 03.4 : recyclage IN_PROCESS et reprise IN_ERROR
  Given un job est bloqué IN_PROCESS au-delà du seuil ou en IN_ERROR depuis plus de 24 heures
  When les tâches planifiées de recyclage et de reprise s'exécutent
  Then les jobs concernés repassent en TO_PROCESS

Scenario 03.5 : batch inactif quand le flipping est désactivé
  Given le flipping du batch lidar est à false
  When la planification se déclenche
  Then aucun job n'est consommé et aucun appel IGN n'est émis
```

### US04 — Déclencher et suivre les lots depuis l'API batch et l'écran *(Medium — implements AV03, AV04)*

As administrateur, je veux lancer un calcul LiDAR pour un parc, une ville ou un EPCI et suivre les compteurs dont `notCovered`, afin de piloter les campagnes.

```gherkin
Scenario 04.1 : lancement par périmètre valide
  Given l'utilisateur est authentifié ADMINISTRATOR et possède un jeton valide
  And le flipping du batch lidar est activé
  When il soumet une demande pour un parc, une ville ou un EPCI
  Then l'API répond 202 Accepted avec le nombre de parcs mis en file
  And les jobs correspondants sont créés en TO_PROCESS

Scenario 04.2 : demande invalide
  Given une demande sans périmètre unique ou avec une année non configurée
  When elle est soumise
  Then l'API répond 400
  And aucun job n'est créé

Scenario 04.3 : demande non authentifiée ou sans rôle
  Given la demande porte un jeton invalide ou un utilisateur non autorisé
  When elle est soumise
  Then l'API répond 401 ou 403
  And aucun job n'est créé

Scenario 04.4 : périmètre absents du référentiel isochrone
  Given le parc, la ville ou l'EPCI demandé n'existe pas dans le schéma public
  When la demande est soumise
  Then l'API répond 404
  And aucun job n'est créé

Scenario 04.5 : suivi d'avancement
  Given des jobs existent dans TO_PROCESS, IN_PROCESS, PROCESSED, IN_ERROR et NOT_COVERED
  When l'administrateur consulte l'écran ou l'API de progression
  Then les cinq compteurs sont affichés

Scenario 04.6 : flipping désactivé
  Given le flipping du batch lidar est à false
  When l'administrateur appelle l'API batch
  Then l'API refuse la demande
```

### US05 — Restituer les mesures LiDAR via l'API `/api/v1/lidar/` *(Medium — implements AV02, AV05, AV06)*

As consommateur interne, je veux lire les mesures MNH et l'état de couverture d'un parc en LAN, afin d'alimenter un futur croisement multi-capteurs sans exposition publique.

```gherkin
Scenario 05.1 : lecture d'un parc couvert
  Given une mesure lidar_result existe pour le parc demandé
  When le client appelle l'API v1 LiDAR pour ce parc
  Then l'API répond 200 avec les statistiques MNH, les 5 tranches, les métadonnées de mission et buildingMasked
  And l'état de couverture vaut COVERED

Scenario 05.2 : parc non couvert ou non calculé
  Given le parc n'a aucune mesure et aucun job traité
  When le client appelle l'API v1 LiDAR pour ce parc
  Then l'API distingue NOT_COMPUTED de NOT_COVERED
  And aucune valeur zéro fictive n'est renvoyée

Scenario 05.3 : identifiant de parc invalide ou absent
  When le client appelle l'API v1 LiDAR avec un identifiant invalide ou inexistant
  Then l'API répond 400 ou 404 sans donnée fallacieuse

Scenario 05.4 : appel hors LAN
  Given le client provient d'une adresse hors LAN
  When il appelle l'API v1 LiDAR
  Then la requête n'est pas servie

Scenario 05.5 : référentiel isochrone illisible
  Given le schéma public ou la table des parcs est indisponible
  When le client appelle l'API v1 LiDAR
  Then l'API répond en erreur explicite sans inventer d'état
```

### US06 — Isoler les impacts de la double implémentation LiDAR *(Low — implements AV03, AV04)*

As mainteneur, je veux que la nouvelle app et le code non commité d'isochrone restent indépendants, afin de livrer sans régression ni confusion de schéma.

```gherkin
Scenario 06.1 : tables distinctes entre les deux implémentations
  Given la migration lidar de la nouvelle app crée lidar.lidar_job et lidar.lidar_result
  When le code non commité d'isochrone reste en place avec ses tables public.lidar_job et public.lidar_result
  Then aucune migration de la nouvelle app ne référence ni ne modifie public.lidar_job ou public.lidar_result
  And la nouvelle app n'écrit que dans le schéma lidar

Scenario 06.2 : lectures du référentiel sans écriture
  Given la nouvelle app lit park_area, parc_jardin, park_area_computed, city et adm_com2commune
  When des jobs sont déposés et traités
  Then aucune de ces tables n'est modifiée
  And aucune clé étrangère ne relie le schéma lidar au schéma public

Scenario 06.3 : documentation des impacts du code non commité
  Given le code LiDAR non commité modifie des fichiers partagés d'isochrone
  When la livraison est contrôlée
  Then les impacts (schéma public, endpoints concurrents, configuration) sont documentés dans le document de framing
  And aucun fichier du code non commité n'est supprimé
```

## DEPENDENCIES

### Hard

- **DH1 — Nouvelle application `geoservice-lidar` construite et déployée sur le LAN** : profils Spring, `@EnableScheduling`, flipping `false` par défaut, compte ADMINISTRATOR et jeton HMAC configurés.
- **DH2 — Instance PostgreSQL partagée avec schéma `lidar`** : droits `USAGE` + `CREATE` sur le schéma `lidar`, `SELECT` seul sur `public` (parcs, territoires, calculs), `ddl-auto: none` en production.
- **DH3 — Migrations Flyway du schéma `lidar`** : `lidar_job`, `lidar_result`, append-only.
- **DH4 — PostGIS opérationnel pour la reprojection `EPSG:4326` → `EPSG:2154`** : `ST_Transform` nécessaire à l'agrégation WMS-R.
- **DH5 — Sortie réseau LAN vers IGN Géoplateforme** : `data.geopf.fr/wfs/ows` et `data.geopf.fr/wms-r`, limiteur de débit et timeout configurés.
- **DH6 — Référentiel isochrone disponible** : tables `public.park_area`, `parc_jardin`, `park_area_computed`, `city`, `adm_com2commune` lisibles.
- **DH7 — Arbitrages de raffinement** : D03.1 (résolution/grille/débit IGN), D04.1 (taille de lot, cadence, seuils de recyclage).

### Soft

- **DS1 — Couverture LiDAR HD IGN progressive** : les territoires non couverts sont classés `NOT_COVERED`, la livraison n'est pas bloquée.
- **DS2 — Déploiement futur d'OpenBao** : secrets par configuration/profils en attendant, bascule ultérieure non bloquante.
- **DS3 — Retrait ultérieur du code LiDAR non commité d'isochrone** : hors périmètre (OOS1), à planifier après validation de la nouvelle app.
- **DS4 — Évolution V2 de `VegetationEvaluator`** : hors périmètre (OOS2), l'API `/api/v1/lidar/` fournit les données nécessaires.
- **DS5 — Intégration front/public** : hors périmètre (OOS3), contrat LAN prêt.

## APPENDIX

### Impacts du code LiDAR non commité (retiré de `geoservice-isochrone-v2` et `geoservice-map-vue3`)

- **État après retrait** : tous les fichiers listés ci-dessous ainsi que les hunks LiDAR des fichiers partagés ont été retirés de `geoservice-isochrone-v2` et `geoservice-map-vue3` (retour à l'implémentation sans LiDAR) ; les nouvelles apps `geoservice-bati` et `geoservice-lidar` restent en place.

- **Fichiers créés (non commités, laissés intacts)** : `extern/lidar/ClientIgnLidar.java`, `LidarBatchJobService.java`, `LidarFetchOutcome.java`, `LidarMnhStatistics.java`, `LidarRateLimitingInterceptor.java`, `LidarZonalAggregator.java`, `model/admin/LidarJob.java`, `LidarJobStatusEnum.java`, `model/isochrone/LidarResult.java`, `LidarCoverageStatus.java`, `repo/LidarResultRepository.java`, `repo/admin/LidarJobRepository.java`, `controller/geojson/LidarController.java`, `templates/lidarProgress.html`, `db/migration/v2.2.5_lidar_tables.sql`, tests associés.
- **Schéma `public` touché** : `public.lidar_job` et `public.lidar_result` créées par `v2.2.5_lidar_tables.sql` — la nouvelle app utilise `lidar.*`, les deux coexistent sans écriture croisée (IS03, D02).
- **Fichiers partagés modifiés par le code non commité** : `config/property/ApplicationBusinessProperties.java` (flag `geopf.lidar`), `controller/rest/ComputeJobRestControler.java` (endpoints `/mvc/ajax/jobs/api/lidar/*`), `controller/mvc/admin/ComputeJobControler.java` (écran `lidarProgress`), `controller/geojson/view/ParkView.java`, `ParkGardenView.java`, `service/export/PublishService.java`, `ServicePublicationExporter.java`, `service/map/GeoMapServiceV2.java`, `application.yml` (`application.lidar.*`), templates et i18n. Impacts : double contrat (`/map/lidar/summaries`, `/mvc/ajax/jobs/api/lidar/*`) et double configuration (`application.lidar.*` vs `application.bati`/`application.lidar` de la nouvelle app) ; aucune modification n'est apportée par cet epic.
- **Réutilisation ciblée** : protocole WFS/WMS-R BIL 32 bits, règles d'agrégation (NoData `<= -999`, négatifs résiduels bornés à 0 entre -1 et 0, plafond 150 m), 5 tranches, test d'intersection WFS, limiteur de débit, statut `NOT_COVERED` (repris/adaptés dans `geoservice-lidar`).

### Ancrage code vérifié

- Implémentation non commitée isochrone : `extern/lidar/`, `controller/geojson/LidarController.java`, `controller/rest/ComputeJobRestControler.java` (`/lidar/request`), `controller/mvc/admin/ComputeJobControler.java` (`lidarProgress`), `db/migration/v2.2.5_lidar_tables.sql`.
- Patrons batch et API : `extern/vegetation/VegetationBatchJobService.java`, `service/compute/BatchJobService.java`, `controller/rest/ComputeJobRestControler.java` (`/mvc/ajax/jobs/api`).
- Référentiel territorial lu : `public.park_area`, `public.parc_jardin`, `public.park_area_computed`, `public.city`, `public.adm_com2commune` ; reprojection `ST_Transform` (`ParkJardinRepository.toLambert93Wkt`).
- Stack : Spring Boot 4.2.0, Java 21, PostgreSQL + PostGIS, Hibernate Spatial, JTS 1.20.0, Flyway, Guava `RateLimiter`.

## DOCUMENT METADATA

| Champ | Valeur |
|---|---|
| Epic | Application dédiée LiDAR MNH |
| Slug | `lidar-app` |
| Product Owner | cunvoas |
| Trimestre cible | 2027-Q1 |
| Statut | Framing v1.0 — toutes couches validées (2026-12-15) |
| Date | 2026-12-15 |
| Application cible | nouvelle app Spring Boot `geoservice-lidar`, LAN uniquement |
| Base | instance PostgreSQL partagée, schéma applicatif `lidar` |
| Feature flipping | `application.lidar.batch.enabled` (`false` par défaut) |
| Impacts du code non commité | code LiDAR retiré de isochrone et map-vue3 ; implémentation portée par `geoservice-lidar` |
| Décisions ouvertes (raffinement) | D03.1 (grille/débit IGN), D04.1 (paramètres batch) |
| Documents liés | `evolution-vegetation-evaluator-lidar-framing.md`, `../vegetalisation/integration-lidar-parc-framing.md` |
| Version | 1.0 |
