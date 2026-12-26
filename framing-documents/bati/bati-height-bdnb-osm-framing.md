# Framing — Hauteur des bâtiments : BDNB + OpenStreetMap

**Epic :** Hauteur des bâtiments : BDNB + OpenStreetMap (slug : `bati-height-bdnb-osm`)
**Product Owner :** cunvoas · **Trimestre cible :** 2027-Q1 · **Statut :** Framing v1.0 — toutes couches validées

## SCOPE

### In scope

- **S01 — Application Spring Boot dédiée `geoservice-bati`** : nouvelle app sur la même stack que `geoservice-isochrone-v2` (Spring Boot 4.2.0, Java 21, PostgreSQL + PostGIS, Hibernate Spatial, Flyway, Lombok), déployée sur le **LAN uniquement**, sans endpoint exposé publiquement.
- **S02 — Isolation du modèle dans le schéma `bati`** : instance PostgreSQL partagée avec `geoservice-isochrone-v2`, schéma applicatif distinct `bati`, migrations Flyway dédiées (`ddl-auto: none`), sans altérer les tables du schéma existant.
- **S03 — Acquisition BDNB en chargement massif** : téléchargement des fichiers BDNB (national ou par département, GeoJSON/GPKG/CSV), chargement en base par `COPY` sur le patron `massImportCarreau200mSeuls.sql`, jamais ligne à ligne via JPA.
- **S04 — Acquisition OSM/Overpass en chargement massif** : extraction `building`, `building:levels`, `building:height` par zones bornées (areas + timeout pour éviter les 504), accumulation par lots puis écriture massive.
- **S05 — Modèle de données bâti** : table(s) dédiée(s) du schéma `bati` portant géométrie, hauteur, nombre de niveaux, source (BDNB / OSM / heuristique), millésime, horodatage d'import, identifiant source.
- **S06 — File de batch `bati_job` et service planifié dédié** : même gestion que carre et Copernicus — statuts `TO_PROCESS` → `IN_PROCESS` → `PROCESSED` / `IN_ERROR`, clé d'idempotence, non-doublon en file, recyclage des jobs bloqués, reprise des erreurs, feature flipping.
- **S07 — API REST de gestion de batch par lot** : dépôt de demandes (lot national ou département + source), suivi d'avancement (compteurs `toProcess` / `inProcess` / `processed` / `inError`), jeton + droits, sur le patron `/mvc/ajax/jobs/api` (carre, NDVI, LiDAR).
- **S08 — Écran de suivi du batch** : page d'avancement dans l'app `bati`, sur le patron `computeProgress` / `vegetationProgress` / `lidarProgress`.
- **S09 — Arbitrage des hauteurs entre sources** : règle de precedence BDNB / OSM et heuristique documentée `nb_niveaux × ~3 m` quand la hauteur est absente.
- **S10 — API de lecture des hauteurs (LAN)** : contrat REST versionné par territoire, consommable ultérieurement par `geoservice-isochrone-v2`.

### Out of scope (avec raison)

| # | Hors périmètre | Raison |
|---|---|---|
| OOS1 | IGN (BD TOPO / BD Altimétrie) et profil MNT | Écarté dans le framing source pour cet epic ; ouverture ultérieure |
| OOS2 | Cerema Datafoncier | Pas de hauteur dans la source (framing source §4) |
| OOS3 | Exposition publique / front carte `geoservice-map-vue3` | Décision PO : app LAN, segmentation du risque |
| OOS4 | Modification de `geoservice-isochrone-v2` | Décision PO : app dédiée, risque isolé |
| OOS5 | Écriture dans le schéma isochrone | Schéma partagé mais cloisonné ; la base reste commune, pas le modèle |
| OOS6 | Points de story | Règle framing : pas d'estimation de charge |
| OOS7 | Intégration des hauteurs dans `geoservice-isochrone-v2` (masquage bâti, restitution carte) | Épic ultérieur ; le contrat `/api/v1/` en LAN le rend possible (AV06) |

## IMPACTS

- **IM01 — Nouvelle application Spring Boot `geoservice-bati` sur le LAN** : création d'un projet distinct de `geoservice-isochrone-v2`, même stack (Spring Boot 4.2.0, Java 21, PostgreSQL + PostGIS, Hibernate Spatial, Flyway, Lombok), déployé exclusivement sur le LAN, aucun endpoint public.
  - `raises` : IS01, IS05 · `requires` : CA01, CA09
- **IM02 — Modèle de données isolé dans le schéma `bati` d'une base PostgreSQL partagée** : migrations Flyway dédiées (`ddl-auto: none`), tables propres au schéma `bati`, zéro écriture dans le schéma de `geoservice-isochrone-v2`.
  - `raises` : IS02, IS03 · `requires` : CA01, CA04
- **IM03 — Chargement massif BDNB (32 M de bâtiments)** : ingestion de fichiers nationaux/départementaux par `COPY` vers staging puis `INSERT … SELECT`, avec réimport annuel du millésime, sans insert ligne à ligne.
  - `raises` : IS03, IS07 · `requires` : CA02
- **IM04 — Acquisition OSM/Overpass par zones bornées** : découpage du territoire en requêtes bornées (areas + timeout), accumulation par lots puis écriture massive, avec hétérogénéité de couverture et de tags.
  - `raises` : IS04, IS07 · `requires` : CA03
- **IM05 — File `bati_job` et batch planifié dédié** : mêmes statuts et même résilience que `vegetation_job` (carre/Copernicus) — idempotence, recyclage `IN_PROCESS`, reprise `IN_ERROR`, feature flipping.
  - `raises` : IS05, IS06 · `requires` : CA05, CA09
- **IM06 — API REST de gestion de batch par lot et écran de suivi** : dépôt de demandes (lot national/département + source), compteurs `toProcess` / `inProcess` / `processed` / `inError`, jeton + droits `ADMINISTRATOR`, découpage territorial en lecture seule sur le schéma isochrone (`city`, `com2co`).
  - `raises` : IS06, IS08 · `requires` : CA06, CA07, CA09
- **IM07 — Règle d'arbitrage des hauteurs entre BDNB et OSM** : table de provenance par bâtiment, precedence des sources, heuristique `nb_niveaux × ~3 m` documentée, signalement de l'absence de donnée plutôt qu'un zéro.
  - `raises` : IS07 · `requires` : CA04
- **IM08 — API de lecture des hauteurs (LAN, consommation interne)** : contrat REST de restitution par territoire, consommable ultérieurement par `geoservice-isochrone-v2`, sans exposition publique.
  - `raises` : IS08 · `requires` : CA08

## ISSUES

- **IS01 — Nouvelle application = nouvelle chaîne d'exploitation** : la segmentation du risque (app dédiée, LAN) impose un second build, un second déploiement, une seconde configuration et une seconde observabilité à maintenir en parallèle de `geoservice-isochrone-v2`, sur la même stack mais sans code partagé.
  - `stems from` : IM01 · `requires` : D01, D05
- **IS02 — Base PostgreSQL partagée, schéma cloisonné mais instance commune** : le schéma `bati` cohabite avec le schéma de l'app isochrone sur la même instance — même pool, même moteur, mêmes sauvegardes. Une migration défaillante, une table mal nommée ou un `search_path` incorrect peut impacter l'app existante.
  - `stems from` : IM02 · `requires` : D02, D03
- **IS03 — Volume BDNB : 32 M de lignes à charger et recharger annuellement** : le chargeur doit suivre le patron de masse déjà éprouvé dans le repo (`src/test/resources/sql/massImportCarreau200mSeuls.sql`, gain mesuré ×528 sur 13,7 M lignes) — `psql COPY` vers une table staging, conversion par `INSERT … SELECT` avec fonctions SQL, puis `VACUUM (FULL, ANALYZE)` / `REINDEX`. Un insert ligne à ligne via JPA est hors budget ; restent à définir l'espace staging, la fenêtre d'import, l'unicité par identifiant source et un réimport de millésime qui ne fige pas la file `bati_job` en cours.
  - `stems from` : IM02, IM03 · `requires` : D03
- **IS04 — Overpass : limites de requêtes et couverture inégale** : requêtes bornées obligatoires (areas + timeout) sous peine de 504 ; couverture dense en centre-ville, clairsemée en zone rurale — le risque est de conclure « pas de bâtiment » là où la donnée manque, et d'importer des tags hétérogènes.
  - `stems from` : IM04 · `requires` : D04
- **IS05 — Cadence, résilience et découplage du batch** : lots potentiellement longs sur une base partagée, file à idempoter, recyclage des `IN_PROCESS` bloqués, reprise des `IN_ERROR`, feature flipping, scheduler mono-thread — sans perturber les batches de l'app isochrone qui tourne sur la même instance.
  - `stems from` : IM01, IM05 · `requires` : D05, D06
- **IS06 — Dépendance de lecture au schéma d'une autre application** : le découpage territorial et les filtres des API batch lisent `city` / `com2co` du schéma isochrone. Ce schéma n'est pas contrôlé par cet epic — renommage, migration ou cycle de vie de l'app voisine casseraient silencieusement les filtres et le dépôt de lots.
  - `stems from` : IM02, IM06 · `requires` : D02, D06
- **IS07 — Valeurs de hauteur conflictuelles ou absentes entre BDNB et OSM** : même bâtiment présent dans les deux sources avec des valeurs divergentes, hauteur absente côté OSM, heuristique `nb_niveaux × ~3 m`, hauteur BDNB estimée (±1 niveau). Sans règle de precedence traçable, l'API restitue des valeurs contradictoires ou un zéro trompeur.
  - `stems from` : IM03, IM04, IM07 · `requires` : D07
- **IS08 — Contrat d'API LAN sans exposition publique** : l'API de lecture et les API batch vivent sur le LAN, sans passerelle publique ni authentification grand public ; il faut définir le périmètre de consommation, la stabilité du contrat et la protection des endpoints sans exposer l'application.
  - `stems from` : IM06, IM08 · `requires` : D06, D08

## DECISIONS

- **D01 — Application `geoservice-bati` Spring Boot dédiée, LAN uniquement** : nouvelle app indépendante de `geoservice-isochrone-v2`, même stack et mêmes versions (Spring Boot 4.2.0, Java 21, PostgreSQL + PostGIS, Hibernate Spatial, Flyway, Lombok), aucun code partagé, aucun endpoint exposé hors LAN, feature flipping par défaut à `false`.
  - `addresses` : IS01 · `requires` : CA01, CA09
  - **D01.1 — Configuration et secrets** : OpenBao n'est pas encore déployé — pas de dépendance à `application-openbao.yml` dans cet epic. Configuration par **profils Spring** dans `src/resources` (`application.yml` + profils par environnement LAN), secrets en clé de configuration tant que l'ouverture n'arrive pas. Le mécanisme de jeton (`TokenManagement`) reste le même que l'app isochrone pour les endpoints de batch.
- **D02 — Schéma `bati` isolé sur la base partagée, migrations Flyway dédiées** : toutes les tables de l'app vivent dans le schéma `bati` (`ddl-auto: none` en prod), zéro écriture hors schéma, aucune clé étrangère vers le schéma isochrone, droits de la base applicative limités à `USAGE` + `CREATE` sur `bati` et `SELECT` sur les seules tables territoriales lues.
  - `addresses` : IS02, IS06 · `requires` : CA01, CA04, CA07
- **D03 — Chargement BDNB par script SQL de masse (`COPY`)** : sur le patron `massImportCarreau200mSeuls.sql` (gain ×528 mesuré sur 13,7 M lignes) — `psql COPY` des fichiers BDNB vers une table staging, conversion par `INSERT … SELECT`, index puis `VACUUM (FULL, ANALYZE)` / `REINDEX`. Aucun insert ligne à ligne via JPA pour ce volume.
  - `addresses` : IS02, IS03 · `requires` : CA02, CA04
  - **D03.1 — Millésime et réimport annuel** : à arbitrer au raffinement — table de millésime (historique conservé) vs remplacement en place (`TRUNCATE` + rechargement), et fenêtre d'import ne figeant pas la file `bati_job`.
  - **D03.2 — Localisation des fichiers sources** : à arbitrer au raffinement — répertoire de staging sur le LAN monté en partage vs téléchargement direct depuis `api-bdnb.opendatasoft.com` / data.gouv.
- **D04 — Acquisition OSM par zones bornées puis écriture massive** : requêtes Overpass bornées (areas + timeout, format tabulaire pour `COPY`), accumulation en mémoire par lots avant persistance, jamais une requête nationale non bornée.
  - `addresses` : IS04 · `requires` : CA03
  - **D04.1 — Taille des zones, timeout et cadence de rafraîchissement OSM** : à arbitrer au raffinement.
- **D05 — File `bati_job` et batch planifié sur le patron carre/Copernicus** : statuts `TO_PROCESS` → `IN_PROCESS` → `PROCESSED` / `IN_ERROR`, clé d'idempotence (lot + source) sans doublon en file, marquage `IN_PROCESS` avant traitement, recyclage des jobs bloqués, reprise quotidienne des `IN_ERROR`, consommation par lots planifiés, feature flipping `false` par défaut.
  - `addresses` : IS01, IS05 · `requires` : CA05, CA09
  - **D05.1 — Paramètres d'exécution** : à arbitrer au raffinement — taille de lot, intervalle de polling, timeouts, seuils de recyclage, en configuration externalisée.
- **D06 — API REST de gestion de batch par lot + écran de suivi** : dépôt de demande sur un **lot** (national ou département) et une **source** (BDNB, OSM), réponse `202` avec compteurs `toProcess` / `inProcess` / `processed` / `inError`, jeton + droits `ADMINISTRATOR`, écran sur le patron `computeProgress` / `vegetationProgress` / `lidarProgress`.
  - `addresses` : IS05, IS06, IS08 · `requires` : CA06, CA09
  - **D06.1 — Lecture territoriale sans dépendance fragile** : le découpage lit `city` / `com2co` du schéma isochrone en lecture seule, sans clé étrangère ; à arbitrer au raffinement — requêtes nommées tolérantes aux renommages vs duplication d'un référentiel minimal dans `bati`.
    - `requires` : CA07
- **D07 — Provenance traçable et règle d'arbitrage des hauteurs** : chaque valeur persistée porte sa source (`BDNB`, `OSM`, `HEURISTIQUE`) et son horodatage ; jamais de hauteur à `0` en remplacement d'une donnée absente (null explicite).
  - `addresses` : IS07 · `requires` : CA04
  - **D07.1 — Précedence BDNB vs OSM** : à arbitrer par le PO — valeur BDNB prioritaire (couverture nationale, estimation ±1 niveau) vs valeur OSM prioritaire (fraîcheur communautaire) vs fusion par date de mise à jour.
  - **D07.2 — Heuristique `nb_niveaux × ~3 m`** : à arbitrer au raffinement — coefficient exact et seuil d'application (uniquement si hauteur absente).
- **D08 — API de lecture des hauteurs versionnée sur le LAN** : contrat REST `/api/v1/...` par territoire, consommable par `geoservice-isochrone-v2` ultérieurement, aucune exposition publique ni CORS large.
  - `addresses` : IS08 · `requires` : CA08

## CAPABILITIES

- **CA01 — Socle applicatif LAN et schéma `bati`** : projet `geoservice-bati` sur la stack isochrone (Spring Boot 4.2.0, Java 21, PostGIS, Flyway, Lombok), aucun code partagé avec `geoservice-isochrone-v2`, configuration par profils Spring, aucune exposition hors LAN.
  - `implements` : IM01, IM02, D01, D01.1, D02 · `is realized by` : AV03, AV04
- **CA02 — Pipeline de chargement massif BDNB** : script SQL dédié sur le patron `massImportCarreau200mSeuls.sql` — `psql COPY` des fichiers vers la table staging du schéma `bati`, conversion `INSERT … SELECT`, index, `VACUUM (FULL, ANALYZE)` / `REINDEX`, gestion du millésime et du réimport sans JPA.
  - `implements` : IM03, D03, D03.1, D03.2 · `is realized by` : AV01, AV04
- **CA03 — Acquisition OSM bornée et écriture par lots** : découpage en requêtes Overpass bornées (areas + timeout), accumulation mémoire par lot puis persistance massive, jamais de requête nationale non bornée.
  - `implements` : IM04, D04, D04.1 · `is realized by` : AV02
- **CA04 — Modèle de données bâti avec provenance** : table(s) du schéma `bati` portant géométrie, hauteur, niveaux, source (`BDNB` / `OSM` / `HEURISTIQUE`), horodatage d'import, unicité par identifiant source, valeur absente = `null` explicite.
  - `implements` : IM02, IM07, D02, D03, D07, D07.1, D07.2 · `is realized by` : AV01, AV02, AV05
- **CA05 — File `bati_job` et batch planifié résilient** : service planifié consommant la file par lots avec idempotence (lot + source), marquage `IN_PROCESS` avant traitement, recyclage des jobs bloqués, reprise quotidienne des `IN_ERROR`, découplé des batches de l'app isochrone qui tourne sur la même instance.
  - `implements` : IM05, D05, D05.1 · `is realized by` : AV03, AV04
- **CA06 — API REST de gestion de batch et écran de suivi** : dépôt de demande par lot + source avec jeton et droits `ADMINISTRATOR`, réponse `202` avec compteurs `toProcess` / `inProcess` / `processed` / `inError`, page d'avancement sur le patron `computeProgress` / `vegetationProgress` / `lidarProgress`.
  - `implements` : IM06, D06, D06.1 · `is realized by` : AV03
- **CA07 — Lecture territoriale en lecture seule sur le schéma isochrone** : requêtes `SELECT` vers `city` / `com2co` du schéma voisin, sans clé étrangère ni écriture, tolérance explicite aux changements du schéma non contrôlé par cet epic.
  - `implements` : IM06, D02, D06.1 · `is realized by` : AV06
- **CA08 — API de lecture des hauteurs versionnée** : contrat REST `/api/v1/` par territoire restituant hauteur, niveaux, source et provenance, consommable en LAN par `geoservice-isochrone-v2`, sans exposition publique.
  - `implements` : IM08, D08 · `is realized by` : AV01, AV05, AV06
- **CA09 — Feature flipping du batch bâti** : propriété `false` par défaut conditionnant la consommation de `bati_job`, l'accès au lancement/suivi et l'exposition des API de batch.
  - `implements` : IM01, IM05, IM06, D01, D05, D06 · `is realized by` : AV03

## ADDED VALUES

- **AV01 — Couverture nationale de la hauteur du bâti disponible en interne** : les 32 M de bâtiments BDNB chargés en schéma `bati` donnent une hauteur/niveaux sans appel externe au moment de la lecture, sur le territoire entier.
  - `realizes` : CA02, CA04, CA08 · `is implemented by` : US02, US07
- **AV02 — Fraîcheur communautaire en complément** : OSM apporte les mises à jour continues là où BDNB a un millésime annuel, en signalant explicitement les zones clairsemées plutôt que de conclure à l'absence de bâtiment.
  - `realizes` : CA03, CA04, CA08 · `is implemented by` : US03, US06
- **AV03 — Exploitation isolée, pilotable et réversible** : app dédiée sur le LAN, file `bati_job` idempotente avec reprise et recyclage, feature flipping `false` par défaut, écran de suivi — déploiement maîtrisé sans impact sur les batches isochrone.
  - `realizes` : CA01, CA05, CA06, CA09 · `is implemented by` : US01, US04, US05
- **AV04 — Chargement massif rapide et réimport annuel maîtrisé** : le patron `COPY` (×528 mesuré sur 13,7 M lignes) rend le chargement de 32 M de lignes et son réimport de millésime réalistes en fenêtre contrôlée, sans figer l'exploitation.
  - `realizes` : CA01, CA02, CA05 · `is implemented by` : US01, US02, US04
- **AV05 — Valeur de hauteur lisible et traçable** : chaque restitution porte sa source et son horodatage, l'heuristique `nb_niveaux × ~3 m` est documentée, et l'absence de donnée reste `null` — pas de zéro trompeur.
  - `realizes` : CA04, CA08 · `is implemented by` : US06, US07
- **AV06 — Contrat de lecture prêt pour l'intégration future** : l'API `/api/v1/` en LAN permet d'alimenter `geoservice-isochrone-v2` (masquage bâti, restitution) dans un epic ultérieur sans couplage de code.
  - `realizes` : CA07, CA08 · `is implemented by` : US07

## USER STORIES

### US01 — Créer le socle `geoservice-bati` isolé dans le schéma `bati` *(Low — implements AV03, AV04)*

As mainteneur backend, je veux un projet Spring Boot dédié qui démarre sur le schéma `bati` avec son Flyway et le feature flipping désactivé, afin de déployer le socle sans toucher à `geoservice-isochrone-v2`.

```gherkin
Scenario 01.1 : démarrage sur le schéma dédié
  Given la configuration active le profil LAN et le schéma bati
  When l'application geoservice-bati démarre avec ddl-auto à none
  Then les migrations Flyway du schéma bati sont appliquées
  And aucune table du schéma isochrone n'est créée ni modifiée

Scenario 01.2 : feature flipping désactivé par défaut
  Given la propriété de flipping du batch bâti n'est pas renseignée
  When l'application démarre
  Then le batch bâti est inactif
  And aucun job bati_job n'est consommé

Scenario 01.3 : application non exposée hors LAN
  Given le profil LAN est actif
  When l'application démarre
  Then aucun endpoint n'est accessible depuis une adresse hors LAN

Scenario 01.4 : échec d'une migration sans impact sur l'app voisine
  Given une migration Flyway du schéma bati est en erreur
  When l'application tente de démarrer
  Then le démarrage échoue avant toute écriture
  And le schéma isochrone reste inchangé
```

### US02 — Charger le millésime BDNB en masse par `COPY` *(High — implements AV01, AV04)*

As exploitant, je veux charger un millésime BDNB complet via un script SQL `COPY` sur le patron `massImportCarreau200mSeuls.sql`, afin d'insérer 32 M de lignes sans passer par JPA.

```gherkin
Scenario 02.1 : chargement local d'un millésime de test
  Given un fichier BDNB de test est présent sur le poste
  And le script de chargement COPY cible le schéma bati
  When l'exploitant exécute le script en local
  Then les lignes sont chargées dans la table staging par COPY
  And la table définitive est alimentée par un INSERT SELECT
  And les index sont créés après le chargement

Scenario 02.2 : exécution sur l'environnement LAN
  Given les fichiers BDNB du millésime sont disponibles sur le LAN
  And l'application geoservice-bati tourne avec le flipping batch désactivé
  When l'exploitant exécute le script de chargement
  Then le chargement se termine avec les compteurs de lignes attendus
  And l'analyse VACUUM ANALYZE est exécutée sur la table chargée

Scenario 02.3 : refus du chargement en production sans millésime explicite
  Given l'environnement cible est la production
  When le script est lancé sans millésime explicite
  Then le script s'arrête avant toute écriture
  And la table existante reste intacte

Scenario 02.4 : échec du chargement sans laisser de données partielles
  Given le fichier source est tronqué ou mal formaté
  When le script de chargement échoue pendant la conversion
  Then la table définitive ne contient pas de données partielles du millésime fautif
  And le message d'erreur identifie l'étape en échec

Scenario 02.5 : réimport d'un millésime sans interrompre le batch
  Given des jobs bati_job sont en statut TO_PROCESS
  When le chargement d'un nouveau millésime est exécuté
  Then la file bati_job reste cohérente après le chargement
  And aucun job n'est traité contre une table à moitié rechargée

Scenario 02.6 : rejeu déterministe du même fichier
  Given le même fichier BDNB est chargé deux fois
  When le script de chargement est réexécuté
  Then le nombre de lignes finales est identique entre les deux exécutions
```

### US03 — Acquérir OSM par zones bornées avec écriture par lots *(Medium — implements AV02)*

As service d'acquisition, je veux découper l'acquisition OSM en requêtes Overpass bornées et persister par lots, afin de couvrir le territoire sans 504 ni insert ligne à ligne.

```gherkin
Scenario 03.1 : acquisition nominale d'une zone bornée
  Given une zone géographique bornée avec un timeout configuré
  When le service interroge Overpass pour building, building:levels et building:height
  Then les entités remontées sont accumulées par lot
  And le lot est persisté en une seule écriture massive
  And la requête nationale non bornée n'est jamais émise

Scenario 03.2 : dépassement de délai Overpass
  Given la requête Overpass dépasse le timeout configuré
  When le service traite la zone
  Then la zone est marquée en erreur avec le détail du dépassement
  And aucun lot partiel n'est persisté

Scenario 03.3 : zone sans donnée OSM
  Given une zone rurale sans bâtiment tagué dans OSM
  When le service traite la zone
  Then le service termine sans erreur
  And aucune ligne de bâti n'est créée pour cette zone
  And l'absence de couverture est distinguée de l'erreur technique

Scenario 03.4 : tags hétérogènes normalisés
  Given des bâtiments avec building:levels seul, building:height seul ou les deux
  When le service normalise les entités importées
  Then chaque bâtiment conserve sa source OSM et ses valeurs brutes
  And aucune hauteur n'est inventée lorsqu'aucun tag n'est présent
```

### US04 — Consommer la file `bati_job` en batch résilient *(Medium — implements AV03, AV04)*

As exploitant, je veux un batch planifié qui consomme `bati_job` par lots avec idempotence, recyclage et reprise des erreurs, afin de traiter les lots sans bloquer ni les autres batches de l'instance partagée.

```gherkin
Scenario 04.1 : traitement nominal d'un lot
  Given la propriété de flipping du batch bâti est activée
  And des jobs bati_job sont en statut TO_PROCESS
  When le service planifié exécute un cycle
  Then les jobs du lot passent par IN_PROCESS puis PROCESSED
  And un seul cycle ne consomme qu'un lot à la fois

Scenario 04.2 : demande en doublon idempotente
  Given un job existe déjà en TO_PROCESS pour une clé lot et source
  When une nouvelle demande est soumise pour cette même clé
  Then aucun doublon n'est créé dans bati_job

Scenario 04.3 : recyclage d'un job bloqué IN_PROCESS
  Given un job reste en IN_PROCESS au-delà du seuil configuré
  When la tâche de recyclage s'exécute
  Then le job repasse en TO_PROCESS

Scenario 04.4 : reprise quotidienne des jobs IN_ERROR
  Given un job est en IN_ERROR depuis plus de 24 heures
  When la tâche de reprise s'exécute
  Then le job repasse en TO_PROCESS
  But un job bloqué par refus de traitement explicite n'est pas rejoué

Scenario 04.5 : batch inactif quand le flipping est désactivé
  Given la propriété de flipping du batch bâti est à false
  And des jobs TO_PROCESS sont présents
  When la planification se déclenche
  Then aucun job n'est consommé

Scenario 04.6 : aucun conflit avec les batches de l'app isochrone
  Given les batches carre et NDVI de geoservice-isochrone-v2 s'exécutent sur la même instance
  When le batch bâti consomme ses jobs
  Then aucun job des autres fichiers n'est modifié
  And la base partagée reste disponible pour les deux applications
```

### US05 — Déclencher et suivre les lots via l'API batch et l'écran de suivi *(Medium — implements AV03)*

As administrateur, je veux lancer un lot (national ou département, source BDNB ou OSM) depuis l'API batch et suivre les compteurs d'avancement, afin de piloter les campagnes de chargement.

```gherkin
Scenario 05.1 : lancement d'un lot valide
  Given l'utilisateur est authentifié avec un rôle ADMINISTRATOR
  And le flipping du batch bâti est activé
  When il soumet une demande de lot avec source et périmètre
  Then l'API répond 202 Accepted
  And les jobs correspondants sont créés en TO_PROCESS

Scenario 05.2 : demande invalide ou périmètre manquant
  Given l'utilisateur est authentifié avec un rôle ADMINISTRATOR
  When il soumet une demande sans périmètre, avec plusieurs sources ou un millésime inconnu
  Then l'API rejette la demande avec le statut 400
  And aucun job n'est créé

Scenario 05.3 : demande interdite sans jeton ou sans rôle
  Given la demande porte un jeton invalide ou un rôle non autorisé
  When elle est soumise à l'API batch
  Then l'API répond 401 ou 403
  And aucun job n'est créé

Scenario 05.4 : suivi d'avancement par compteurs
  Given des jobs existent dans TO_PROCESS, IN_PROCESS, PROCESSED et IN_ERROR
  When l'administrateur ouvre l'écran de suivi
  Then les quatre compteurs du périmètre sélectionné sont affichés

Scenario 05.5 : périmètre territorial absent du schéma voisin
  Given la table territoriale du schéma isochrone ne contient pas le périmètre demandé
  When l'administrateur soumet la demande
  Then l'API répond 404
  And aucun job n'est créé

Scenario 05.6 : flipping désactivé
  Given la propriété de flipping du batch bâti est à false
  When l'administrateur appelle l'API batch
  Then l'API refuse la demande
  And le bouton de lancement n'est pas affiché sur l'écran de suivi
```

### US06 — Restituer la hauteur avec sa provenance *(Medium — implements AV02, AV05)*

As consommateur, je veux que chaque hauteur restituée porte sa source et que l'absence de donnée reste nulle en valeur mais explicite en nature, afin de ne jamais confondre « inconnu » et « 0 m ».

```gherkin
Scenario 06.1 : bâtiment présent dans les deux sources
  Given un bâtiment dispose d'une valeur BDNB et d'une valeur OSM divergentes
  When l'arbitrage de provenance s'applique
  Then la valeur retenue respecte la règle de precedence en vigueur
  And les deux valeurs brutes restent consultables avec leur source

Scenario 06.2 : hauteur absente, niveaux présents
  Given un bâtiment n'a ni hauteur BDNB ni hauteur OSM
  And son nombre de niveaux est renseigné
  When la valeur dérivée est calculée
  Then la source est enregistrée comme heuristique
  And le coefficient appliqué est documenté

Scenario 06.3 : donnée totalement absente
  Given un bâtiment n'a ni hauteur ni nombre de niveaux
  When la restitution s'effectue
  Then la hauteur restituée est nulle en valeur et explicitement absente en provenance
  But aucune valeur 0 m n'est présentée comme une mesure

Scenario 06.4 : chargement OSM échoué pour une zone
  Given une zone est en erreur technique après l'acquisition OSM
  When la restitution s'effectue pour cette zone
  Then les valeurs BDNB restent servies
  And l'état d'erreur de la zone OSM reste identifiable
```

### US07 — Exposer l'API de lecture `/api/v1/` sur le LAN *(Medium — implements AV01, AV05, AV06)*

As consommateur interne, je veux interroger les hauteurs par territoire via un contrat versionné en LAN, afin d'alimenter ultérieurement `geoservice-isochrone-v2` sans exposition publique.

```gherkin
Scenario 07.1 : lecture nominale par territoire
  Given des bâtiments chargés existent pour le périmètre demandé
  When le client appelle l'API v1 pour ce périmètre
  Then l'API répond 200 avec hauteur, niveaux, source et horodatage pour chaque bâtiment

Scenario 07.2 : territoire vide
  Given le périmètre demandé ne contient aucun bâtiment chargé
  When le client appelle l'API v1
  Then l'API répond 200 avec une liste vide
  And aucun objet factice n'est retourné

Scenario 07.3 : périmètre invalide ou inexistant
  When le client appelle l'API v1 avec un périmètre invalide ou absent du référentiel
  Then l'API répond 400 ou 404 sans donnée fallacieuse

Scenario 07.4 : appel hors LAN
  Given le client provient d'une adresse hors LAN
  When il appelle l'API v1
  Then la requête n'est pas servie

Scenario 07.5 : millésime absente
  Given aucun millésime n'est chargé pour le périmètre
  When le client appelle l'API v1
  Then l'API distingue explicitement « non chargé » de « bâtiment sans hauteur »
```

## DEPENDENCIES

### Hard

- **DH1 — Nouvelle application `geoservice-bati` construite et déployée sur le LAN** : chaîne de build/déploy autonome, profils Spring par environnement, `@EnableScheduling` actif, propriété de flipping présente (`false` par défaut).
- **DH2 — Instance PostgreSQL partagée opérationnelle avec schéma `bati` créé** : droits applicatifs `USAGE` + `CREATE` sur le schéma `bati`, `ddl-auto: none` en production, sauvegardes couvrant le schéma ajouté.
- **DH3 — Migrations Flyway du schéma `bati` écrites et appliquées** : tables de la file `bati_job`, table(s) de bâti avec provenance et staging de chargement, append-only.
- **DH4 — Sortie réseau LAN vers les sources** : accès à `api-bdnb.opendatasoft.com` / data.gouv (fichiers BDNB) et à l'API Overpass pour l'acquisition OSM.
- **DH5 — `psql` avec `COPY` disponible sur le poste d'exploitation** : exécution du script de masse sur le patron `massImportCarreau200mSeuls.sql`, répertoire de staging accessible en écriture.
- **DH6 — Lecture seule des tables territoriales du schéma isochrone** : droit `SELECT` sur `city` / `com2co`, requêtes nommées documentées (cassure silencieuse possible — IS06).
- **DH7 — Arbitrages ouverts avant codage** : D03.1 (millésime : historique vs remplacement), D03.2 (localisation des fichiers sources), D04.1 (zones/timeout/cadence OSM), D05.1 (paramètres de batch), D06.1 (lecture territoriale vs référentiel propre), D07.1 (précédence BDNB vs OSM — décision PO), D07.2 (coefficient de l'heuristique niveaux).

### Soft

- **DS1 — Disponibilité et limites d'Overpass** : 504 et rate limits possibles — le découpage borné et la reprise en `IN_ERROR` protègent le chargement sans bloquer la livraison.
- **DS2 — Calendrier de mise à jour annuelle BDNB** (v0.7 nov. 2026) : le réimport est saisonnier, le chargement reste utilisable entre deux millésimes.
- **DS3 — Couverture OSM inégale** : dense en centre-ville, clairsemée en zone rurale — n'est pas bloquante car BDNB porte la couverture nationale.
- **DS4 — Déploiement futur d'OpenBao** : non déployé à date (D01.1) ; la bascule des secrets vers les profils OpenBao sera une évolution ultérieure, non bloquante.
- **DS5 — Intégration future de `geoservice-isochrone-v2` sur l'API `/api/v1/`** : hors epic (OOS7), le contrat LAN est conçu pour la rendre possible.
- **DS6 — Calibrage après essais réels** : tailles de lots, cadence de polling et seuils de recyclage ajustables en configuration (D05.1).

## APPENDIX

### Sources externes (framing source)

- **BDNB retenue** : https://bdnb.io/ · https://docs.bdnb.io/ · https://www.data.gouv.fr/datasets/base-de-donnees-nationale-des-batiments — Licence Ouverte 2.0, 32 M de bâtiments, champs `nb_floors`, `h_max`, `surface`, téléchargement national/départemental (GeoJSON, GPKG, SHP, CSV) + API ODS `https://api-bdnb.opendatasoft.com`, mise à jour annuelle (v0.7 : nov. 2026).
- **OSM retenue** (implémentation Overpass déjà existante) : tags `building`, `building:levels`, `building:height`, `building:min_level` ; requêtes bornées areas + timeout ; heuristique `nb_niveaux × ~3 m` à documenter ; couverture inégale (framing source §3).
- **Écartés** : IGN BD TOPO / BD Altimétrie et Cerema Datafoncier (framing source §2, §4) — OOS1, OOS2.

### Ancrage code vérifié (`geoservice-isochrone-v2`)

- Patron de chargement massif : `src/test/resources/sql/massImportCarreau200mSeuls.sql` — `COPY` (13,7 M lignes / 38 s), `INSERT … SELECT` de conversion, `VACUUM (FULL, ANALYZE)`, `REINDEX`, gain ×528 vs `MassGeoJsonIntegratorParser`.
- Patron batch file : `extern/vegetation/VegetationBatchJobService.java` (`vegetation_job`, statuts, idempotence, `@Scheduled`, `recycleUndoneJobs`, `recycleErrorJobs`) et `service/compute/BatchJobService.java` (carre).
- API batch : `controller/rest/ComputeJobRestControler.java` (`/mvc/ajax/jobs/api`, `/vegetation/request`, `/lidar/request`, jeton `TokenManagement`, droits `ADMINISTRATOR` / `ASSO_MANAGER`).
- Écrans de suivi : `controller/mvc/admin/ComputeJobControler.java` (`computeProgress`, `vegetationProgress`, `lidarProgress`).
- Client externe : `extern/vegetation/VegetationClientCopernicus.java` (Spring `RestClient`, configuration par propriétés).
- Stack : Spring Boot 4.2.0, Java 21, PostgreSQL + Hibernate Spatial + JTS, Flyway, `ddl-auto: none` en prod.

## DOCUMENT METADATA

| Champ | Valeur |
|---|---|
| Epic | Hauteur des bâtiments : BDNB + OpenStreetMap |
| Slug | `bati-height-bdnb-osm` |
| Product Owner | cunvoas |
| Trimestre cible | 2027-Q1 |
| Statut | Framing v1.0 — toutes couches validées, Quality Gate passé (2026-12-15) |
| Date | 2026-12-15 |
| Application cible | nouvelle app Spring Boot `geoservice-bati`, LAN uniquement |
| Base | instance PostgreSQL partagée, schéma applicatif `bati` |
| Feature flipping | batch bâti `false` par défaut |
| Patterns batch | carre (`BatchJobService`) + Copernicus (`VegetationBatchJobService`) |
| Charge | chargement massif privilégié (`COPY`, patron `massImportCarreau200mSeuls.sql`) |
| Décisions ouvertes (raffinement) | D01.1 (profils, OpenBao non déployé), D03.1, D03.2, D04.1, D05.1, D06.1, D07.1 (PO), D07.2 |
| Documents liés | `building-height-data-sources-framing.md` (source amont) |
| Version | 1.0 |
