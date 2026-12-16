# geoservice-lidar

Application Java Spring Boot dédiée aux **données LiDAR HD MNH IGN par parc**, isolée
de `geoservice-isochrone-v2` et de `geoservice-bati` :

- **LAN uniquement** (profil `lan`, filtre sur l'adresse distante) ;
- **base PostgreSQL partagée**, schéma applicatif dédié **`lidar`** (Flyway) ;
- **référentiel isochrone en lecture seule** (`public.park_area`, `public.parc_jardin`,
  `public.park_area_computed`, `public.city`, `public.adm_com2commune`) sans FK ;
- **batch par parc** sur le patron carre / Copernicus (`lidar.lidar_job`, 5 statuts dont
  `NOT_COVERED` jamais rejoué, API `/mvc/ajax/jobs/api`, écran `/admin/progress`) ;
- **code LiDAR retiré de `geoservice-isochrone-v2` et `geoservice-map-vue3`** (retour à l'implémentation sans LiDAR).

Cadrage : `../framing-documents/lidar/geoservice-lidar-app-framing.md`.

## Démarrage

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=lan
```

En Docker (dev, avec PostgreSQL/PostGIS partagé) :

```bash
docker compose -f ../docker/dev/docker-compose.yml up --build
# ou seulement cette app :
docker compose -f ../docker/dev/docker-compose.yml up --build geoservice-lidar
```

| Variable | Rôle | Défaut |
|---|---|---|
| `APP_PORT` | port HTTP | `8982` |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | connexion PostgreSQL partagée | `jdbc:postgresql://localhost:5432/postgis` |
| `LIDAR_BATCH_ENABLED` | feature flipping du batch | `false` |
| `LIDAR_ADMIN_USER` / `LIDAR_ADMIN_PASSWORD` | compte ADMINISTRATOR | `admin` / `change-me` |
| `LIDAR_TOKEN_SECRET` | secret HMAC base64 | clé de dev |
| `IGN_WFS_URL` / `IGN_WMS_URL` | endpoints IGN Géoplateforme | `data.geopf.fr` |

Paramètres IGN (`application.lidar.ign.*`) : `resolution-m`, `max-grid-size`,
`timeout-ms`, `rate-limit-per-second`.

## API

- `POST /mvc/ajax/jobs/api/request` — rôle `ADMINISTRATOR` + jeton, corps
  `{"token":"…","parkId":12,"cityId":null,"com2coId":null,"annee":2026,"force":false}`
  (un seul périmètre parmi `parkId`, `cityId`, `com2coId`).
- `GET /mvc/ajax/jobs/api/progress` — compteurs `toProcess` / `inProcess` / `processed` / `inError` / `notCovered`.
- `GET /admin/progress` — écran de suivi.
- `GET /api/v1/lidar/parks/{parkAreaId}` — mesure MNH et état `COVERED` / `NOT_COVERED` / `NOT_COMPUTED`.

## Impacts du code LiDAR retiré d'isochrone et du front

Le code LiDAR non commité de `geoservice-isochrone-v2` (`extern/lidar/`, `LidarJob`,
`LidarResult`, `LidarController`, endpoints `/mvc/ajax/jobs/api/lidar/*`,
`v2.2.5_lidar_tables.sql`, écrans, tests) et de `geoservice-map-vue3` (`AppLidar.vue`,
`lidar.js`, routes, légende, surcouche WMTS) a été retiré ; les modifications des fichiers
partagés ont été annulées. La nouvelle app n'écrit que dans le schéma `lidar`.

## Tests

```bash
mvn test
```
