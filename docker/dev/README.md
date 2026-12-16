# Environnement de développement clé en main

Lance en une commande l'ensemble du projet avec PostgreSQL/PostGIS partagé :

| Service | URL locale | Rôle |
|---|---|---|
| `geoservice-map-vue3` | http://localhost:5173 | Front Vue 3 (Vite dev server, proxy `/isochrone` vers le backend) |
| `geoservice-isochrone-v2` | http://localhost:8980/isochrone/ | Backend historique (carte publique `/map/**` accessible sans compte) |
| `geoservice-bati` | http://localhost:8981 | Hauteurs de bâtiments BDNB + OSM (schéma `bati`) |
| `geoservice-lidar` | http://localhost:8982 | LiDAR MNH IGN par parc (schéma `lidar`) |
| PostgreSQL/PostGIS | `localhost:5432` (db `postgis`, user/password `postgis`/`postgis`) | Base partagée |

## Démarrage

Prérequis : Docker + Docker Compose. Aucun Java, Maven, Node ni PostgreSQL local nécessaire.

```bash
docker compose -f docker/dev/docker-compose.yml up --build -d
```

Suivi des logs :

```bash
docker compose -f docker/dev/docker-compose.yml logs -f
```

Vérification santé (une fois les conteneurs démarrés) :

```bash
curl -s http://localhost:8980/isochrone/actuator/health
curl -s http://localhost:8981/actuator/health
curl -s http://localhost:8982/actuator/health
```

Arrêt :

```bash
docker compose -f docker/dev/docker-compose.yml down
# avec remise à zéro complète de la base :
docker compose -f docker/dev/docker-compose.yml down -v
```

## Ce que fait le compose

- **Base vide** : chaque application crée son modèle au démarrage :
  - `geoservice-isochrone` : schéma `public` via Hibernate (`ddl-auto=update`, Flyway désactivé car `v1.0.0_init.sql` est vide) ;
  - `geoservice-bati` : schéma `bati` via Flyway (`V1__init_bati.sql`) ;
  - `geoservice-lidar` : schéma `lidar` via Flyway (`V1__init_lidar.sql`).
- **Secrets factices** uniquement (token HMAC, clé export, Mailjet) : ne jamais réutiliser en prod.
- **Batchs désactivés** par défaut (`BATI_BATCH_ENABLED=false`, `LIDAR_BATCH_ENABLED=false`,
  NDVI `application.ndvi.enabled=false`) : aucun appel réseau externe IGN/Copernicus/CDSE au démarrage.
- **Hot reload front** : `src/` de `geoservice-map-vue3` est monté en lecture seule dans le conteneur Vite.

## Comptes et accès

- **geoservice-bati / geoservice-lidar** : compte HTTP Basic `admin` / `change-me`
  (rôle `ADMINISTRATOR`). Les API batch exigent en plus un jeton HMAC ; les endpoints de
  lecture `/api/v1/**` et `/actuator/health` sont ouverts dans le réseau local.
- **geoservice-isochrone** : la carte publique `/isochrone/map/**` est accessible sans
  authentification ; aucun compte administrateur n'est pré-inséré sur une base vierge
  (à créer via l'écran d'administration ou un script d'init SQL si besoin).

## Commandes utiles

```bash
# Reconstruire une seule image après modification
docker compose -f docker/dev/docker-compose.yml build geoservice-bati

# Redémarrer un service
docker compose -f docker/dev/docker-compose.yml up -d --build geoservice-bati

# Se connecter à la base
docker compose -f docker/dev/docker-compose.yml exec db psql -U postgis -d postgis

# Lancer les tests unitaires + Gherkin hors Docker
(cd geoservice-bati && mvn -o test)
(cd geoservice-lidar && mvn -o test)
```

## Limites connues de l'environnement dev

- La base est vierge : aucune donnée de référence (`city`, `parc_jardin`, parcs calculés)
  n'est chargée. Pour charger des données, importer un dump ou exécuter les scripts
  d'import habituels ; `geoservice-lidar` et les filtres territoriaux de `geoservice-bati`
  nécessitent ces tables en lecture seule dans `public`.
- Les identifiants réels Copernicus / Mailjet / Git ne sont pas configurés : NDVI,
  e-mails et publication GeoJSON sont inactifs en dev.
- Le filtre LAN strict des deux nouveaux services est désactivé en dev (accès
  `localhost`/réseau Docker uniquement via ports publiés sur `127.0.0.1`).
