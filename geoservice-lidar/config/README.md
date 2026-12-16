# `config/` — configuration externe de geoservice-lidar

Ce répertoire contient les profils Spring Boot externes à l'image Docker :
`application-dev.yml` (poste développeur) et `application-prod.yml` (production).

## Pourquoi cette séparation (intérêt sécurité)

- **Aucun secret dans l'image ni dans le jar** : les images sont archivées et lisibles
  par quiconque y a accès. Les mots de passe base, clés HMAC et comptes administrateur
  restent hors image, fournis au démarrage par l'hôte.
- **Séparation des environnements** : même binaire déployé partout ; seul le profil
  active change les paramètres (datasource, réseau LAN, flipping, logs).
- **Secrets en variables d'environnement en prod** : `application-prod.yml` ne contient
  que des références `${...}` sans valeur par défaut. Variable manquante = démarrage
  refusé (pas de repli silencieux sur un secret de dev).
- **Moindre privilège** : compte PostgreSQL dédié avec `USAGE` + `CREATE` sur le seul
  schéma `lidar` et `SELECT` seul sur le référentiel isochrone (`public.park_area`,
  `parc_jardin`, `park_area_computed`, `city`, `adm_com2commune`).
- **Surface réduite** : `management.endpoints.web.exposure.include` limité à
  `health,info`, filtre LAN actif en prod, `ddl-auto: none`, Flyway seul maître du schéma.

## Charge par Spring Boot

Spring Boot charge, par précédence croissante :

1. `src/main/resources/application.yml` (embarqué dans le jar, valeurs par défaut sans secret) ;
2. `./config/application.yml` puis `./config/application-<profil>.yml` **relatifs au
   répertoire de travail** (ce répertoire monté à côté du jar) ;
3. variables d'environnement et arguments `--clé=valeur`.

Le profil actif est choisi au démarrage : `--spring.profiles.active=dev` ou `prod`.
Un fichier de `config/` surcharge donc le jar sans reconstruire l'image.

## Fichiers

| Fichier | Usage | Sécurité |
|---|---|---|
| `application-dev.yml` | Poste développeur / base locale | Identifiants de dev en clair, fichier à ne jamais versionner, port 8982 |
| `application-prod.yml` | Production | Tous les secrets en `${VARIABLES}` obligatoires, filtre LAN activé, Actuator minimal |

## Démarrage en production

```bash
docker run -d --name geoservice-lidar \
  -v /opt/geoservice-lidar/config:/app/config:ro \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e DB_URL=jdbc:postgresql://db:5432/postgis \
  -e DB_USER=... -e DB_PASSWORD=... \
  -e LIDAR_TOKEN_SECRET=... \
  -e LIDAR_ADMIN_USER=... -e LIDAR_ADMIN_PASSWORD=... \
  -e LIDAR_BATCH_ENABLED=true \
  -p 8982:8982 geoservice-lidar:<tag>
```

Le conteneur démarre dans `/app` et lit `/app/config/application-prod.yml`.
Adapter `/opt/geoservice-lidar/config` au répertoire réel ; le dossier doit être lisible
par l'utilisateur du conteneur (`lidar`, non-root) et non inscriptible (`chmod 750`,
fichiers `600` si secrets locaux).

### Variables d'environnement obligatoires en prod

| Variable | Rôle |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | connexion à la base PostgreSQL/PostGIS partagée |
| `LIDAR_TOKEN_SECRET` | clé HMAC-SHA256 base64 des API batch (`openssl rand -base64 32`) |
| `LIDAR_ADMIN_USER`, `LIDAR_ADMIN_PASSWORD` | compte HTTP Basic `ADMINISTRATOR` |

Variables facultatives : `APP_PORT`, `LIDAR_BATCH_ENABLED`, `IGN_WFS_URL`, `IGN_WMS_URL`,
`LIDAR_IGN_RESOLUTION_M`, `LIDAR_IGN_MAX_GRID_SIZE`, `LIDAR_IGN_RATE_LIMIT_PER_SECOND`,
`LIDAR_LAN_ENABLED`, `LIDAR_LAN_ALLOWED_CIDRS`, seuils de batch.

## Checklist sécurité avant mise en prod

- [ ] `config/` monté en lecture seule, droits restrictifs, jamais commité ;
- [ ] aucun secret en clair dans l'image, les logs ou `docker inspect` ;
- [ ] `SPRING_PROFILES_ACTIVE=prod` et filtre LAN actif (`LIDAR_LAN_ENABLED=true`) ;
- [ ] `LIDAR_TOKEN_SECRET` / `LIDAR_ADMIN_PASSWORD` générés pour la prod, distincts du dev ;
- [ ] compte PostgreSQL restreint au schéma `lidar` + `SELECT` référentiel isochrone ;
- [ ] Actuator limité (`health,info`), pas d'exposition publique hors LAN ;
- [ ] sauvegardes du schéma `lidar` couvertes ;
- [ ] migration future des secrets vers OpenBao (non déployé à date).
