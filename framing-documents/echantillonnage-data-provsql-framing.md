# Framing — Échantillonnage de données pour provsql

**Epic :** Jeu de test déterministe pour exercer les moteurs provsql (semirings, probabilités, knowledge compilation) et le pont vers les moteurs du dépôt `opendata-tools` (slug : `echantillonnage-data-provsql`)
**Product Owner :** cunvoas · **Trimestre cible :** T2 2027 · **Statut :** cadrage en cours

## SCOPE

### In scope

- S01 — Schéma synthétique déterministe : script SQL unique `provsql/seed.sql` créant un mini-domaine cohérent avec le dépôt (territoire → parc → relevé → observation, plus un référentiel partagé), remplissage déterministe (`setseed(0.42)` + `generate_series` bornés), sans aucune donnée réelle ni donnée personnelle.
- S02 — Activation de la provenance sur le jeu : `provsql/enable.sql` — `CREATE EXTENSION provsql`, `provenance()` sur les tables sources, probabilités d'entrée posées explicitement (jamais NULL), table de *provenance mapping* sur le référentiel partagé.
- S03 — Jeu de requêtes de test par moteur : `provsql/queries/Q01..Q14` couvrant semirings booléen/comptage/why/which/tropical, agrégats (`GROUP BY`, `HAVING`, `DISTINCT`), probabilités (exacte, Monte Carlo, knowledge compilation d-DNNF/WMC), Shapley/Banzhaf, where-provenance, DML (`INSERT…SELECT`, `UPDATE`, `DELETE`), NULL/valeurs annotées à 0, export (`provenance()`, PROV-XML, circuit).
- S04 — Vérification de non-régression : `provsql/verify.sql` — assertions SQL sur les sorties attendues (probabilités, tokens, formules) avec échec explicite ; cible smoke test < 60 s sur le profil S.
- S05 — Profils de volume : `provsql/profiles/` (S ≈ 10² lignes cumulées, M ≈ 10⁴, L ≈ 10⁵) générés par les mêmes scripts bornés, pour mesurer le passage à l'échelle des moteurs sans changer le schéma.
- S06 — Environnement lançable : `provsql/docker-compose.yml` (PostgreSQL + extension provsql + ProvSQL Studio) démarrant en une commande, `search_path` / `setup_search_path()` correctement configurés.
- S07 — Pont vers les moteurs du dépôt : jeu de vues SQL reproduisant les tables attendues par `geoservice-isochrone-v2` (EPCI, parcs, stats agrégées) pour que le backend puisse pointer dessus sans modifier son code.

### Out of scope (avec raison)

| # | Hors périmètre | Raison |
|---|---|---|
| OOS1 | Utilisation de données réelles du dépôt (dumps MEL, GeoJSON publiés, données NDVI) | Objectif : jeu déterministe, sans dépendance à des dumps externes ni à des données opérationnelles |
| OOS2 | Modification du code backend `geoservice-isochrone-v2` | S07 fournit des vues ; brancher le backend est un autre epic |
| OOS3 | Benchmark long ou campagne de perf automatisée en CI | On livre un jeu testable vite (S04), pas une campagne de mesure |
| OOS4 | Fork ou patch de l'extension provsql | Outil tierce, versionnée par son dépôt ; on ne fait que l'appeler |
| OOS5 | Écriture de données de production (parcs réels, stats publiées) | Séparation stricte test / prod, évite toute fuite de données opérationnelles |
| OOS6 | ProvSQL Studio déployé en production | Studio limité à l'environnement de test local (S06) |
| OOS7 | Persistances, sauvegardes et réplication de la base de test | La base de test est jetable et reconstruite en une commande |

### Références techniques mobilisées

1. `https://provsql.org/docs/` — User Guide : *Adding Provenance to a Table*, *Querying with Provenance*, *Semiring Evaluation*, *Probabilities*, *Knowledge Compilation*, *Where-Provenance*, *Data Modification Tracking*, *Provenance Export*, *ProvSQL Studio*, *Configuration Reference* (`setup_search_path()`).
2. `https://provsql.org/docs/` — Case Studies 1 à 9 (notamment *Intelligence Agency*, *Open Science Database*, *City Air-Quality Sensor Network*) : formes de jeu de test déjà éprouvées par les auteurs de l'extension.
3. Contenu existant du dépôt : `README.md` (domaine EPCI / parcs jardins, MEL), `docker/docker-compose.yml` (patterns compose du dépôt), `geoservice-isochrone-v2` (schéma backend attendu pour S07).

## IMPACTS

- **IM01 — Nouveau dossier `provsql/` dans le dépôt** : le repo gagne un artefact autonome (`seed.sql`, `enable.sql`, `queries/`, `verify.sql`, `profiles/`, `docker-compose.yml`) qui n'existe pas aujourd'hui ; premier usage de l'extension provsql dans `opendata-tools`.
  - *raises* : IS01, IS02 · *requires* : CA01, CA02
- **IM02 — Dépendance à une extension PostgreSQL tierce** : exiger provsql installée (PGXN, build source ou image Docker) sur l'environnement qui exécute le jeu ; sans elle, aucun script n'est jouable.
  - *raises* : IS03 · *requires* : CA03
- **IM03 — Nouvelle surface de test pour les moteurs du dépôt** : S07 expose des vues au format des tables backend → risque de divergence si le schéma backend évolue sans mise à jour des vues.
  - *raises* : IS04 · *requires* : CA04
- **IM04 — Valeurs attendues figées dans `verify.sql`** : toute évolution de provsql (version de l'extension, méthode d'évaluation par défaut, canonisation des formules) peut faire échouer le smoke test alors que le jeu reste valide.
  - *raises* : IS05 · *requires* : CA05
- **IM05 — Ressources locales consommées** : compose + profil L (≈10⁵ lignes avec provenance activée) mobilisent RAM/CPU du poste de dev ; sans borne et sans opt-in, un run L peut rendre le poste inutilisable.
  - *raises* : IS06 · *requires* : CA06
- **IM06 — Aucune donnée publique ni donnée existante modifiée** : l'epic n'écrit ni ne lit les GeoJSON publiés, ni la base PostGIS de prod, ni les exports GitHub Pages ; impact neutre, aucune issue qui lui soit rattachée.
  - *raises* : (aucune) · *requires* : CA01

> Traçabilité — `raises` : IM01 → IS01, IS02 · IM02 → IS03 · IM03 → IS04 · IM04 → IS05 · IM05 → IS06 · IM06 → (aucune issue). `requires` : IM01 → CA01, CA02 · IM02 → CA03 · IM03 → CA04 · IM04 → CA05 · IM05 → CA06 · IM06 → CA01.

## ISSUES

- **IS01 — Aucune assise provsql dans le dépôt aujourd'hui** : ni script, ni extension, ni jeu de test. Impossible de valider un comportement des moteurs (semiring, probabilité, compiler) sans reconstruire un jeu à la main à chaque fois ; les résultats ne sont pas comparables d'une exécution à l'autre.
  - *stems from* : IM01 · *requires* : D01
- **IS02 — Le jeu doit rester déterministe et rejouable** : un seed aléatoire non borné produit des tokens et des probabilités différents à chaque run → `verify.sql` devient intenable et aucun comparatif inter-runs n'est possible.
  - *stems from* : IM01 · *requires* : D02
- **IS03 — Environnement non disponible en un geste** : provsql est une extension C à installer ; sans cible unique, chaque dev reconstruit son environnement à sa manière et « ça marche chez moi » devient la norme.
  - *stems from* : IM02 · *requires* : D03
- **IS04 — Divergence schéma backend / vues de test** : les vues S07 calquent les tables `geoservice-isochrone-v2` (EPCI, parcs, stats) ; une migration Flyway du backend rend le jeu inutilisable pour les moteurs du dépôt sans signal visible.
  - *stems from* : IM03 · *requires* : D04
- **IS05 — Attends fragiles face aux évolutions de provsql** : probabilités évaluées par des méthodes différentes selon la version, formules symboliques canonisées différemment → faux échecs du smoke test alors que le jeu est correct.
  - *stems from* : IM04 · *requires* : D05
- **IS06 — Profil L coûteux sur poste de dev** : un profil 10⁵ lignes avec provenance activée peut saturer RAM/CPU si le run n'est ni borné ni optionnel.
  - *stems from* : IM05 · *requires* : D06

## DECISIONS

- **D01 — Livrer le jeu dans un dossier autonome `provsql/`** : `seed.sql` (schéma + données), `enable.sql` (extension + probabilités + mappings), `queries/Q01..Q14`, `verify.sql`, `profiles/`, `README.md` d'exécution. Aucun fichier hors `provsql/`, aucune modification backend.
  - *addresses* : IS01 · *requires* : CA01
  - **D01.1 — Schéma minimal à 4 tables** : `ref_territoire(territoire_id, nom, type)` (référentiel partagé), `parc(parc_id, territoire_id, nom, surface_m2, ouverture)`, `releve(releve_id, parc_id, date_releve, ndvi, source, fiabilite)`, `observation(observation_id, releve_id, espece, nb)`. Assez pour joins, agrégats et agrégats imbriqués ; pas de géométrie (PostGIS hors périmètre : OOS2).
  - **D01.2 — Couverture des moteurs par requête** : Q01 booléen · Q02 comptage (m-semiring) · Q03 why-provenance (`sr_formula`) · Q04 which-provenance (tokens) · Q05 tropical/coût minimal · Q06 agrégats `GROUP BY`+`HAVING`+`DISTINCT` · Q07 probabilité exacte · Q08 probabilité Monte Carlo · Q09 knowledge compilation (d-DNNF / `wmc`) · Q10 Shapley/Banzhaf (`shapley_all_vars`, `banzhaf_all_vars`) · Q11 where-provenance · Q12 DML (`INSERT…SELECT`, `UPDATE`, `DELETE`) · Q13 export (`provenance()`, PROV-XML, circuit) · Q14 NULL et lignes annotées à 0.
- **D02 — Déterminisme par construction** : `SELECT setseed(0.42)` avant tout remplissage, génération par `generate_series` borné, valeurs de probabilité d'entrée écrites en dur, dates figées (pas de `now()`), clés primaires dérivées de l'index de génération (jamais `random()`).
  - *addresses* : IS02 · *requires* : CA02
- **D03 — Un seul chemin d'environnement : Docker Compose** : `provsql/docker-compose.yml` fournit PostgreSQL + provsql + ProvSQL Studio, avec provision de l'extension et `setup_search_path()` exécuté au démarrage. Aucun support d'installation native documenté en parallèle (une seule voie = une seule chose à maintenir).
  - *addresses* : IS03 · *requires* : CA03
- **D04 — Pont par vues + garde de schéma** : les vues `provsql/bridge/*.sql` portent les colonnes utilisées par le backend ; `verify.sql` inclut une assertion sur la présence et le type des colonnes attendues → divergence de schéma = échec explicite du smoke test, pas un plantage silencieux côté backend.
  - *addresses* : IS04 · *requires* : CA04
- **D05 — Attends tolérants et version figée** : `verify.sql` compare les probabilités avec une tolérance (±1e-6 sur les exactes, ±1e-2 sur Monte Carlo), compare les formules après normalisation (tri des arguments) et porte la version attendue de provsql dans un commentaire ; toute révision d'attends est un changement versionné du jeu, pas un réglage tacite.
  - *addresses* : IS05 · *requires* : CA05
- **D06 — Profils S et M par défaut, L en opt-in** : `seed.sql` prend un paramètre de profil (S par défaut, 10² lignes cumulées ; M = 10⁴) ; le profil L (10⁵) n'est construit que sur commande explicite (`profiles/seed_L.sql`), avec avertissement sur la RAM attendue dans le `README.md`.
  - *addresses* : IS06 · *requires* : CA06

> Crédit de source : la forme du jeu (petit domaine relationnel + mapping de référentiel + probabilités explicites) reprend les Case Studies 1 et 2 de la documentation provsql ; le déterminisme et les profils sont des exigences propres à ce dépôt, pour que `verify.sql` tienne dans une CI plus tard.

## CAPABILITIES

- **CA01 — Dossier `provsql/` autonome et rejouable** : `CREATE/DROP` idempotents, exécution dans un ordre unique documenté, `reset.sql` ramenant la base à zéro ; aucune écriture hors du périmètre de test.
  - *implements* : D01
- **CA02 — Génération déterministe** : même seed → mêmes lignes, mêmes tokens, mêmes probabilités ; deux runs consécutifs produisent `verify.sql` vert sans réglage.
  - *implements* : D02
- **CA03 — Environnement en une commande** : `docker compose up` expose PostgreSQL (provsql chargée) + ProvSQL Studio ; premier `psql` utilisable en moins de 2 minutes après le pull de l'image.
  - *implements* : D03
- **CA04 — Pont schéma backend vérifié** : vues de format `geoservice-isochrone-v2` + assertion de colonnes dans `verify.sql` signalant toute divergence.
  - *implements* : D04
- **CA05 — Suite de vérification tolérante** : assertions à tolérance sur probabilités, formules normalisées, comptages exacts ; sortie explicite `OK/FAIL` par requête, version de provsql tracée.
  - *implements* : D05
- **CA06 — Profils bornés et opt-in** : S/M rapides et réutilisables, L explicite et documenté, aucune exécution longue par défaut.
  - *implements* : D06

### Reverse links
- IM01 *requires* CA01, CA02 · IM02 *requires* CA03 · IM03 *requires* CA04 · IM04 *requires* CA05 · IM05 *requires* CA06 · IM06 *requires* CA01
- D01 *requires* CA01 · D02 *requires* CA02 · D03 *requires* CA03 · D04 *requires* CA04 · D05 *requires* CA05 · D06 *requires* CA06
- CA01 *is realized by* AV01 · CA02 *is realized by* AV02 · CA03 *is realized by* AV01, AV03 · CA04 *is realized by* AV04 · CA05 *is realized by* AV02, AV05 · CA06 *is realized by* AV03

## ADDED VALUES

- **AV01 — Test des moteurs en minutes** : un `docker compose up` + `psql -f seed.sql` + `psql -f verify.sql` suffit ; plus de reconstruction manuelle d'un jeu entre deux tests.
  - *realizes* : CA01, CA03
- **AV02 — Résultats comparables dans le temps** : seed figé et attends tolérants → deux runs, deux versions de la machine ou deux devs produisent la même verdict.
  - *realizes* : CA02, CA05
- **AV03 — Passage à l'échelle sans surprise** : profils S/M/L bornés et opt-in, coût annoncé avant exécution.
  - *realizes* : CA03, CA06
- **AV04 — Périmètre backend protégé** : toute divergence de schéma est détectée par le smoke test plutôt que par un échec en production du backend.
  - *realizes* : CA04
- **AV05 — Base de départ pour une CI plus tard** : `verify.sql` a une sortie machine lisible (`OK/FAIL` + code retour), sans qu'il ait fallu poser de pipeline dans cet epic.
  - *realizes* : CA05

## USER STORIES

- **US01 — Monter l'environnement de test** *(High — implements AV01)*
  En tant que mainteneur, je veux démarrer un PostgreSQL avec provsql et ProvSQL Studio en une commande, afin de tester les moteurs sans installer l'extension à la main.
- **US02 — Charger le jeu déterministe** *(High — implements AV02)*
  En tant que mainteneur, je veux exécuter `seed.sql` + `enable.sql` pour obtenir le même jeu à chaque run, afin que les résultats soient comparables.
- **US03 — Exercer un moteur précis** *(High — implements AV01, AV05)*
  En tant que mainteneur, je veux une requête identifiée (Q01…Q14) pour chaque moteur, afin de tester un comportement précis sans écrire de SQL de test.
- **US04 — Vérifier le jeu en un geste** *(High — implements AV02, AV05)*
  En tant que mainteneur, je veux exécuter `verify.sql` qui affiche `OK/FAIL` par vérification avec un code retour explicite, afin de savoir en moins d'une minute si le jeu est sain.
- **US05 — Tester les moteurs du dépôt dessus** *(Medium — implements AV04)*
  En tant que mainteneur, je veux des vues au format des tables backend, afin de faire pointer les moteurs `geoservice-isochrone-v2` sur le jeu sans changer leur code.
- **US06 — Monter en volume quand je veux** *(Low — implements AV03)*
  En tant que mainteneur, je veux construire le profil L sur commande explicite, afin de ne jamais alourdir mon poste lors d'un test rapide.

### Scénarios Gherkin

#### US01 : monter l'environnement de test
```gherkin
Scenario 01.1 : démarrage en une commande
  Given Docker et docker compose sont disponibles sur la machine
  When j'exécute « docker compose -f provsql/docker-compose.yml up -d »
  Then l'extension provsql est chargée dans la base de test
  And ProvSQL Studio répond sur son port
  And setup_search_path() a été exécuté (schéma provsql atteignable)

Scenario 01.2 : image absente
  Given l'image provsql n'est pas présente en local
  When j'exécute la commande de démarrage
  Then l'image est récupérée une fois
  And le démarrage se termine sans intervention manuelle
```

#### US02 : charger le jeu déterministe
```gherkin
Scenario 02.1 : premier chargement
  Given une base de test vide avec provsql chargée
  When j'exécute « psql -f provsql/seed.sql -f provsql/enable.sql »
  Then les tables ref_territoire, parc, releve, observation existent avec le volume du profil S
  And provenance() est actif sur les tables sources
  And les probabilités d'entrée sont renseignées (jamais NULL)

Scenario 02.2 : rejeu identique
  Given un jeu déjà chargé
  When je réinitialise la base puis je réexécute seed.sql et enable.sql
  Then le hash des lignes de chaque table est identique au premier chargement
```

#### US03 : exercer un moteur précis
```gherkin
Scenario 03.1 : exécution d'une requête de la suite
  Given le jeu chargé en profil S
  When j'exécute provsql/queries/Q07.sql
  Then la requête renvoie ses probabilités attendues sans erreur d'exécution

Scenario 03.2 : couverture annoncée
  Given le dossier provsql/queries/
  When je le liste
  Then les fichiers Q01 à Q14 sont présents et chacun porte un commentaire citant le moteur qu'il exerce
```

#### US04 : vérifier le jeu en un geste
```gherkin
Scenario 04.1 : suite verte sur jeu sain
  Given le jeu chargé en profil S
  When j'exécute « psql -f provsql/verify.sql »
  Then chaque vérification affiche « OK »
  And le code retour est 0

Scenario 04.2 : divergence de schéma détectée
  Given une colonne attendue par le pont supprimée d'une vue
  When j'exécute « psql -f provsql/verify.sql »
  Then la vérification de schéma affiche « FAIL »
  And le code retour est non nul
```

#### US05 : tester les moteurs du dépôt dessus
```gherkin
Scenario 05.1 : vues au format backend
  Given le jeu chargé
  When j'exécute provsql/bridge/*.sql
  Then les vues exposent les colonnes consommées par geoservice-isochrone-v2
  And aucune table de prod n'est lue ni écrite
```

#### US06 : monter en volume quand je veux
```gherkin
Scenario 06.1 : profil L explicite
  Given une base de test vide
  When j'exécute « psql -f provsql/profiles/seed_L.sql »
  Then le jeu atteint ≈10^5 lignes cumulées
  And le README annonce la RAM attendue avant exécution

Scenario 06.2 : défaut rapide
  Given une base de test vide
  When j'exécute seed.sql sans paramètre
  Then le profil S est construit (≈10^2 lignes cumulées, smoke test < 60 s)
```

### Liens AV · US
- AV01 *is implemented by* US01, US03 · AV02 *is implemented by* US02, US04 · AV03 *is implemented by* US06 · AV04 *is implemented by* US05 · AV05 *is implemented by* US03, US04

## DEPENDENCIES

### Hard
- **DH1** — PostgreSQL joignable avec l'extension provsql installée (image Docker fournie par le compose, S06) : sans elle, aucun script du dossier `provsql/` n'est exécutable.
- **DH2** — Docker + docker compose v2 sur les postes de dev visés (voie unique documentée, D03).
- **DH3** — Lecture du schéma backend `geoservice-isochrone-v2` (migrations Flyway existantes) pour écrire et maintenir les vues du pont (S07) — lecture seule, pas de dépendance d'exécution.

### Soft
- **DS1** — Version exacte de provsql à figer (tag/commit de l'image) : nécessaire à D05, non bloquant pour le squelette du jeu.
- **DS2** — Port Studio exposé sur le compose : arbitrage à faire (défaut doc, port local non exposé publiquement) — non bloquant.
- **DS3** — PostGIS : volontairement exclu (OOS2/OOS1) ; si le backend exige plus tard des colonnes géométriques dans le pont, extension de D01.1, non bloquante ici.
- **DS4** — Intégration de `verify.sql` dans la CI du dépôt : explicitement hors périmètre (OOS3), mais la sortie machine lisible (AV05) la rend réalisable sans refonte.

## APPENDIX

### Sources
1. `https://provsql.org/docs/user/provenance-tables.html` — activation de la provenance, token, mappings.
2. `https://provsql.org/docs/user/semirings.html`, `.../probabilities.html`, `.../knowledge-compilation.html` — moteurs couverts par Q01–Q10.
3. `https://provsql.org/docs/user/where-provenance.html`, `.../data-modification.html`, `.../export.html` — Q11–Q13.
4. `https://provsql.org/docs/user/configuration.html` — `setup_search_path()`, exigence de schéma (base de CA03).
5. `https://provsql.org/docs/user/casestudies.html` — matrice de couverture des cas d'usage, source de D01.2.
6. Dépôt : `README.md` (domaine EPCI/parcs), `docker/docker-compose.yml` (patterns compose), `geoservice-isochrone-v2` (schéma backend pour S07).

### Snippet PO (jeu de données, condensé)
- Domaine : `ref_territoire` (référentiel partagé, cible du *provenance mapping*) → `parc` → `releve` → `observation`.
- Volumes : S = 10² lignes cumulées (défaut), M = 10⁴, L = 10⁵ (opt-in).
- Probabilités d'entrée : posées en dur sur `releve.fiabilite` (p. ex. 0,9 / 0,6 / 0,25), jamais NULL.
- Ordre d'exécution : `reset.sql` → `seed.sql` → `enable.sql` → `queries/Q*.sql` → `verify.sql`.
- Placeholders non résolus à la date de cadrage : tag exact de l'image provsql (DS1), port Studio (DS2).

## DOCUMENT METADATA

| Champ | Valeur |
|---|---|
| Epic | Échantillonnage de données pour provsql (jeu de test déterministe) |
| Slug | `echantillonnage-data-provsql` |
| Product Owner | cunvoas |
| Trimestre cible | T2 2027 |
| Statut | Framing v1.0 — toutes couches rédigées, Quality Gate en attente |
| Date | 2026-11-29 |
| Base code | repo `cunvoas/opendata-tools` (dépôt sans aucune référence provsql à date de cadrage) |
| Décisions ouvertes | DS1 (tag de l'image provsql), DS2 (port Studio) |
| Version | 1.0 |

## PRÉREQUIS

| # | Prérequis | Pour | Blocant ? |
|---|---|---|---|
| P01 | PostgreSQL ≥ 16 servi par l'image du compose (version exacte à figer avec DS1) | S01–S05 | Oui |
| P02 | Extension **provsql** installée dans la base de test (image Docker ou PGXN) | S02–S05 | Oui |
| P03 | Docker Engine + docker compose v2 | S06 (voie unique, D03) | Oui |
| P04 | Client `psql` (fourni par le conteneur, ou en local pour lancer les scripts) | S01–S05 | Oui |
| P05 | ProvSQL Studio (image incluse dans le compose) | S06, inspection de circuit | Non (S06 dégrade sans elle) |
| P06 | Accès réseau sortant une fois, pour récupérer les images | premier `compose up` | Oui (une seule fois) |
| P07 | Espace disque ≈ 500 Mo et RAM ≈ 1 Go libres (profil S/M) ; RAM nettement supérieure pour le profil L | S05, D06 | Non (L est opt-in) |
| P08 | Lecture seule du schéma backend `geoservice-isochrone-v2` (migrations Flyway) | S07 | Non (sans elle, pont reporté) |
| P09 | Aucun secret, aucune donnée personnelle, aucun accès à un environnement de prod | tout l'epic | — |
| P10 | Aucune modification du code backend ni des données publiées exigée | tout l'epic | — |

Quality Gate pending.
