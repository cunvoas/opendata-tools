# CONFIG — configuration externe par profil

Ce répertoire contient les fichiers de profil Spring Boot (`application-<profil>.yml`)
destinés à **rester hors de l'image Docker** et hors des artefacts livrés. Ils sont
chargés à l'exécution, selon l'environnement.

## 1. Pourquoi cette séparation (intérêt sécurité)

- **Aucun secret dans l'image** : une image Docker est copiable, archivée dans un
  registry et lisible par quiconque y a accès (`docker save`, inspection de couches).
  Mots de passe base, clés HMAC, clés API Copernicus/Mailjet/Git ne doivent jamais y
  figurer. Le répertoire `config/` est monté au démarrage ou fourni par l'hôte.
- **Séparation des environnements** : `dev`, `lan` et `pi_nuc` (prod) ont des exigences
  différentes (CORS, fuite de stacktrace, publication GeoJSON, secrets factices ou réels).
  Un même jar/image est déployé partout ; seul le profil change.
- **Rotation et moindre privilège** : les identifiants sont lus depuis des variables
  d'environnement (`${DB_PASSWORD}`, `${TOKEN_KEY_BASE64}`, …). En production, seuls
  les secrets nécessaires sont injectés par l'hôte / le gestionnaire de secrets, sans
  les écrire dans un fichier versionné.
- **Traçabilité des accès** : limiter les droits du répertoire `config/` (propriétaire
  unique du service, mode `600` sur les fichiers contenant les variables) et ne jamais
  le committer dans Git.
- **Réduction de surface** : le profil prod restreint CORS à l'origine publique, cache
  Thymeleaf et masque les stacktraces (`feature-flipping.show-stacktrace-on-error: false`).

> Les fichiers `application-XXX.yml` présents localement ne doivent pas être versionnés.
> Si un secret de production a déjà été commité, il doit être **révoqué et remplacé**.

## 2. Comment Spring Boot charge `config/`

Spring Boot lit, par ordre de précédence croissante :

1. `src/main/resources/application.yml` (embarqué dans le jar — valeurs par défaut, aucun secret) ;
2. `./config/application.yml` puis `./config/application-<profil>.yml` **relatif au répertoire de travail** ;
3. les arguments de ligne de commande et variables d'environnement.

Un fichier placé dans `config/` surcharge donc le jar sans reconstruire l'image.
Le profil actif est choisi au démarrage : `--spring.profiles.active=pi_nuc`
(ou `SPRING_PROFILES_ACTIVE=pi_nuc`).

### Fichiers présents

| Fichier | Usage | Particularités sécurité |
|---|---|---|
| `application-lan.yml` | Réseau local / dev partagé | Identifiants via `${DB_DEV_URL}`, `${DB_DEV_USER}`, `${DB_DEV_PASSWORD}`, CORS localhost uniquement |


## 2 bis. Démarrage Docker dev

`docker/dev/docker-compose.yml` construit `geoservice-isochrone:dev` via `Dockerfile.dev`
(profil par défaut, secrets factices et base PostGIS partagée du compose). Le dossier
`config/` n'est pas copié dans l'image ; en dev, les valeurs requises sont passées en
variables d'environnement par le compose.

## 3. Fonctionnement en production (`pi_nuc`)

1. **Build de l'image ou du jar** : `mvn package` / `docker build` — aucun fichier de
   `config/` n'est copié dans l'image (le `pom.xml` exclut aussi `application-dev.yml`,
   `application-pi*.yml`, `application-nuc.yml`, `application-secret.yml` des ressources).
2. **Montage de la configuration** : copier `application-pi_nuc.yml` dans le répertoire
   de travail de l'application sous `config/` (ou monter un volume en lecture seule) :
   ```bash
   docker run -d --name isochrone \
     -v /opt/isochrone/config:/app/config:ro \
     -e SPRING_PROFILES_ACTIVE=pi_nuc \
     -e DB_URL=... -e DB_USER=... -e DB_PASSWORD=... \
     -e TOKEN_KEY_BASE64=... -e EXPORT_KEY=... \
     -e MAILJET_TOKEN=... -e MAILJET_SECRET=... -e MAILJET_SENDER=... \
     -e GIT_USER=... -e GIT_TOKEN=... \
     -e COPERNICUS_CLIENT_USER=... -e COPERNICUS_CLIENT_SECRET=... \
     -p 8980:8980 geoservice-isochrone:<tag>
   ```
   Le conteneur démarre dans `/app` ; Spring Boot trouve `/app/config/application-pi_nuc.yml`.
3. **Injection des secrets** : toutes les valeurs sensibles du profil prod sont des
   références `${…}` résolues depuis l'environnement. En l'absence d'une variable,
   le démarrage échoue (comportement voulu : pas de repli silencieux sur un secret de dev).
4. **Utilisateur non privilégié** : le `Dockerfile` exécute l'application en `UID 1001`.
   Le volume `config/` doit être lisible par cet utilisateur (et non inscriptible).
5. **Répertoires persistants** : `/var/isochrone/data`, `/var/isochrone/photo`,
   `/var/isochrone/mail/`, `/var/geoservice-data` sont des volumes hôtes dédiés.
6. **Cible future OpenBao** : le profil `openbao` (`application-openbao.yml`) est préparé
   mais non actif ; la migration consiste à créer les secrets dans OpenBao (KV v2,
   chemin `secret/isochrone`), ajouter la dépendance Vault, activer le profil
   `pi_nuc,metrics,openbao`, puis retirer les variables correspondantes de l'hôte.
   Détail dans `src/main/resources/application-openbao.yml`.

### Checklist avant mise en production

- [ ] `config/` monté en lecture seule, droits `600` côté hôte ;
- [ ] aucun secret en clair dans le dépôt ni dans l'image (`docker inspect` / logs) ;
- [ ] profil `pi_nuc` actif, `show-stacktrace-on-error: false`, CORS = origine publique unique ;
- [ ] `TOKEN_KEY_BASE64` / `EXPORT_KEY` fraîchement générés, jamais réutilisés depuis `dev` ;
- [ ] **point de vigilance actuel** : `pi_nuc` est encore configuré en `ddl-auto: update`
      (`generate-ddl: true`). À durcir en `ddl-auto: none` + migrations Flyway avant
      activation durable, comme les nouveaux services `bati`/`lidar` ;
- [ ] **point de vigilance actuel** : `management.endpoints.web.exposure.include: "*"`
      expose beaucoup d'endpoints Actuator (seul `env, beans` est exclu). Restreindre à
      `health,info,prometheus` si l'instance est joignable au-delà du LAN.
