# Client Copernicus végétation — OAuth et API Statistical

Intégration CDSE pour
`com.github.cunvoas.geoserviceisochrone.extern.vegetation.VegetationClientCopernicus`
(statistiques NDVI, NDRE, GNDVI et SAVI d'un polygone de parc, d'IRIS ou de cadastre via
l'API Statistical de Sentinel Hub).

## Références CDSE

| Sujet | Lien |
|---|---|
| Création / administration du compte | https://documentation.dataspace.copernicus.eu/Registration.html |
| Génération du token (cURL) | https://documentation.dataspace.copernicus.eu/APIs/Token.html |
| API Statistical | https://documentation.dataspace.copernicus.eu/APIs/SentinelHub/Statistical.html |
| Rate limiting (contrat d'appel) | https://documentation.dataspace.copernicus.eu/APIs/SentinelHub/Overview/RateLimiting.html |

## Endpoints

| Usage | URL |
|---|---|
| Token OIDC (Keycloak) | `https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token` |
| API Statistical (calcul des indices) | `https://sh.dataspace.copernicus.eu/statistics/v1` |

## Flux implémenté

`VegetationClientCopernicus` (Spring `RestClient`, propriétés `application.ndvi.copernicus.*`) :

1. `POST <token-url>` en `application/x-www-form-urlencoded` :
   `grant_type=client_credentials`, `client_id`, `client_secret`
2. Réponse `CdsTokenResponse` : `access_token`, `expires_in`, `refresh_token`
   (Jackson 3 `tools.jackson.databind.ObjectMapper`, annotations `com.fasterxml.jackson.annotation`)
3. Le token est mis en cache (`getAccessToken()`, `synchronized`) et **recyclé pour tous
   les appels jusqu'à expiration** ; renouvellement automatique 30 s avant l'échéance
   (`TOKEN_EXPIRY_MARGIN`)
4. Chaque appel Statistical porte `Authorization: Bearer <token>`. Le corps demande la
   collection `sentinel-2-l2a` (`mosaickingOrder: leastCC`), une fenêtre d'agrégation
   unique et l'evalscript des quatre indices (B03/B04/B05/B08 + masque SCL).
5. Le quota mensuel est vérifié par `MonthlyQuotaInterceptor` (une réservation par appel
   logique, remboursée si la réponse n'est pas 2XX) ; le token OAuth n'est pas décompté.
6. Le débit est limité par `RateLimitingInterceptor` (2 req/s, reprise sur `429` avec
   `retry-after`). Les erreurs I/O sont retentées selon
   `application.ndvi.retry-max-attempts` / `retry-delay-ms`.

Les fenêtres `window.from/to`, `window.fallback1.*` et `window.fallback2.*` sont au format
`MM-dd` (année précédente, bornes incluses) ; la première fenêtre qui renvoie des données
exploitables est conservée.

Tests : `TestClientCopernicusVegetationParse`, `TestClientCopernicusVegetationSize`,
`TestClientCopernicusVegetationLive` (désactivé, consomme 1 requête), `TestMonthlyQuotaInterceptor`.

## Configuration

```yaml
application:
  ndvi:
    enabled: false
    monthly-quota: 10000
    timeout-ms: 10000
    retry-max-attempts: 3
    retry-delay-ms: 2000
    window:
      from: "06-01"
      to: "06-15"
      fallback1:
        from: "06-16"
        to: "06-30"
      fallback2:
        from: "05-16"
        to: "05-31"
    copernicus:
      client-id: ${CDSE_CLIENT_ID}      # via variables d'env, pas en clair dans le repo
      client-secret: ${CDSE_CLIENT_SECRET}
      token-url: https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token
      statistics-url: https://sh.dataspace.copernicus.eu/statistics/v1
```

`client_id` / `client_secret` = compte **OAuth client** créé sur le
[Dashboard CDSE](https://dataspace.copernicus.eu/dashboard) → *OAuth Clients → Create*.
`application.ndvi.enabled` doit valoir `true` pour que `isEnabled()` autorise les appels.

## Générer un token à la main (cURL)

### Flow `client_credentials` (comme l'application)

```bash
curl -s -X POST 'https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -d 'grant_type=client_credentials' \
  -d 'client_id=VOTRE_OAUTH_CLIENT_ID' \
  -d 'client_secret=VOTRE_OAUTH_CLIENT_SECRET'
```

### Flow mot de passe (compte portail simple)

`client_id` reste `cdse-public` ; `username` = **email du portail**.

```bash
curl -s -X POST 'https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token' \
  -H 'Content-Type: application/x-www-form-urlencoded' \
  -d 'client_id=cdse-public' \
  -d 'username=VOTRE_EMAIL_CDSE' \
  -d 'password=VOTRE_MOT_DE_PASSE' \
  -d 'grant_type=password'
```

2FA activé → ajouter `-d 'totp=123456'` (code de l'app authentificatrice, fenêtre ~30 s),
puis recycler via le refresh pour éviter de retaper le TOTP :

```bash
curl -s -X POST 'https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token' \
  -d 'grant_type=refresh_token' \
  -d 'client_id=cdse-public' \
  -d 'refresh_token=LE_REFRESH_TOKEN_OBTENU'
```

Réponse attendue : JSON avec `access_token`, `expires_in`, `token_type: Bearer`
(token court, ~10 min → recyclé par l'application).

## Erreurs fréquentes

| Erreur | Cause | Correctif |
|---|---|---|
| `{"error":"invalid_grant","error_description":"Invalid user credentials"}` | username/password faux (ou `totp` faux) | email du portail + password entre guillemets simples `'...'` (protège `$`, `!`, backtick) |
| même erreur avec `grant_type=client_credentials` | le compte n'est pas un OAuth client | créer le client sur le Dashboard (voir ci-dessus), ou passer au flow mot de passe |
| `unauthorized_client` | client_id inconnu du realm CDSE | vérifier le client_id exact |
| 429 sur les appels Statistical | quota ou débit dépassé | géré par `RateLimitingInterceptor` (retry après `retry-after`) |
| `Végétation non récupérée pour l'objet ... : configuration CDSE absente ou désactivée` | `application.ndvi.enabled=false` ou identifiants absents | renseigner `enabled` et les identifiants CDSE |
