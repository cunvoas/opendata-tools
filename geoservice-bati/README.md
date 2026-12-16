# geoservice-bati

Application Java Spring Boot dédiée aux **hauteurs de bâtiments (BDNB + OpenStreetMap)**,
isolée du reste de `opendata-tools` :

- **LAN uniquement** (profil `lan`, filtre sur l'adresse distante) ;
- **base PostgreSQL partagée**, schéma applicatif dédié **`bati`** (migrations Flyway) ;
- **batch par lot** sur le patron carre / Copernicus (`bati.bati_job`, API `/mvc/ajax/jobs/api`, écran `/admin/progress`) ;
- **chargements massifs en base** privilégiés (`psql COPY` + `INSERT … SELECT`, ou `COPY` JDBC par lots).

Voir le cadrage : `../framing-documents/bati/bati-height-bdnb-osm-framing.md`.

## Démarrage

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=lan
```

En Docker (dev, avec PostgreSQL/PostGIS partagé) :

```bash
docker compose -f ../docker/dev/docker-compose.yml up --build
# ou seulement cette app :
docker compose -f ../docker/dev/docker-compose.yml up --build geoservice-bati
```

Variables utiles :

| Variable | Rôle | Défaut |
|---|---|---|
| `APP_PORT` | port HTTP | `8981` |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | connexion PostgreSQL partagée | `jdbc:postgresql://localhost:5432/postgis` |
| `BATI_BATCH_ENABLED` | feature flipping du batch | `false` |
| `BATI_HEIGHT_PRECEDENCE` | précédence hauteur (BDNB/OSM) | `BDNB` |
| `BATI_ADMIN_USER` / `BATI_ADMIN_PASSWORD` | compte ADMINISTRATOR | `admin` / `change-me` |
| `BATI_TOKEN_SECRET` | secret HMAC base64 | clé de dev |
| `application.bati.bdnb-source-dir` | répertoire des fichiers `<lot>.geojson` pour les jobs BDNB | vide |
| `OVERPASS_URL` | endpoint Overpass | `https://overpass-api.de/api/interpreter` |

## Chargement BDNB en masse (psql)

```bash
psql "$DB_URL" -v file=/chemin/bdnb-75.geojson -v millesime=2026 -v lot=75 \
  -f src/main/resources/sql/massImportBdnb.sql
```

Le script suit le patron `massImportCarreau200mSeuls.sql` : `COPY` vers staging, conversion
`INSERT … SELECT`, `VACUUM (FULL, ANALYZE)` et `REINDEX`.

## API

- `POST /mvc/ajax/jobs/api/request` — rôle `ADMINISTRATOR` + jeton, corps
  `{"token":"…","lot":"75","source":"BDNB","millesime":"2026","force":false}`.
- `GET /mvc/ajax/jobs/api/progress` — compteurs `toProcess` / `inProcess` / `processed` / `inError`.
- `GET /admin/progress` — écran de suivi.
- `GET /api/v1/buildings?lot=75&millesime=2026` — lecture des hauteurs avec provenance.

## Tests

```bash
mvn test
```
