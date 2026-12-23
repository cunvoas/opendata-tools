# geoservice-isochrone


## Données sources

   - <img alt="logo" src="https://www.geoportail.gouv.fr/assets/images/logo-geoportail.svg" /> 
[Site GéoPortail](https://www.geoportail.gouv.fr/carte) 
   - <img alt="logo" src="https://www.insee.fr/static/img/logo_com_externe_semi_bold.png" height="40" /> 
[Site INSEE : Données carroyées à 200m ](https://www.insee.fr/fr/statistiques/6215138?sommaire=6215217)


## Végétation (parcs, IRIS, cadastres — Copernicus CDSE)

Le calcul de végétation enrichit les objets ciblés avec les statistiques de **quatre
indices** Sentinel-2 : **NDVI** (B08/B04), **NDRE** (B08/B05), **GNDVI** (B08/B03) et
**SAVI** (B08/B04 corrigé du sol, `L = 0,5`). Chaque indice est stocké avec moyenne,
minimum, maximum et écart-type, accompagné de la date de fin de fenêtre d'acquisition
et de la date de dernière demande. **Aucune année n'est portée par les mesures** : la
période est celle de la fenêtre configurée lors de l'appel.

- **Source** : Sentinel-2 **L2A** (`sentinel-2-l2a`), mosaïque `leastCC`
  (image la moins nuageuse) et masque `SCL` (nuages, ombres, eau exclus).
- **Zéro téléchargement d'image** : appel de l'API *Statistical* de Copernicus
  Data Space Ecosystem (`/statistics/v1`). Le serveur calcule les statistiques et
  ne renvoie que quelques centaines d'octets.
- **Fenêtres glissantes sur l'année précédente**, configurables au format `MM-dd`
  (bornes incluses). Deux fenêtres de secours sont essayées si la précédente ne
  renvoie aucune donnée exploitable.
- **Objets cibles** :
  - parc : `ParcEtJardin.contour`, clé `ParcEtJardin.id` (`type_objet = PARC_ET_JARDIN`) ;
  - IRIS : `IrisShape.contour`, clé `IrisShape.fid` (`type_objet = IRIS`) ;
  - cadastre : `Cadastre.geoShape`, clé `Cadastre.idInsee` (`type_objet = CADASTRE`).
- **Stockage** : table `vegetation_results` (migration `v2.2.6_vegetation_results.sql`),
  une ligne par objet, clé métier `(type_objet, identifiant)`. Les colonnes de végétation
  ne sont plus portées par `ParkAreaComputed` ; le script manuel
  `src/main/resources/db/manual/drop_ndvi_from_park_area_computed.sql` supprime les
  anciennes colonnes après déploiement. Aucune donnée n'est recopiée par la migration.
- **File d'attente** : table `vegetation_job`, traitée par lots par
  `VegetationBatchJobService` (10 jobs par type toutes les 5 min). Les jobs bloqués
  en `IN_PROCESS` et les erreurs sont recyclés. Si une mesure existe déjà, aucun appel
  n'est fait, sauf relance forcée par un administrateur.
- **Non bloquant** : le calcul OMS n'appelle plus Copernicus. Toute erreur (réseau,
  quota, timeout) laisse la mesure inchangée ou absente, avec un log `WARN` et le job
  en `IN_ERROR` pour reprise.

### Restitution et pilotage

- API des résumés par parc : `GET /map/vegetation/summaries?com2co=&city=` (la commune
  prime sur l'EPCI), sans paramètre d'année.
- Écran public de végétation : `/vegetation` (front `geoservice-map-vue3`, composant
  `AppVegetation.vue`).
- Écran d'administration : `/mvc/vegetation` (cartes par EPCI ou commune, la région ne
  déclenche aucun calcul).
- Suivi de la file : `/mvc/management/jobs/vegetation/progress`.
- Demandes :
  - `POST /mvc/ajax/jobs/api/vegetation/request` depuis la page de lancement des batchs
    (EPCI ou ville, fan-out par ville pour un EPCI, relance forcée ; par nature : parcs,
    IRIS ou cadastre) ;
  - `POST /mvc/ajax/jobs/api/vegetation/request/park` depuis `/mvc/park/new` (un parc,
    sans forcer si une mesure existe déjà).
- Export statique : `data/ndvi/<com2coId>/ndvi_<com2coId>.json` et
  `data/ndvi/<com2coId>/<insee>/ndvi_<insee>.json`, sans suffixe d'année.

### Configuration

```yaml
application:
  ndvi:
    enabled: false                  # activer après création d'un OAuth client CDSE
    monthly-quota: 10000            # quota gratuit : 10 000 requêtes statistiques/mois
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
    batch:
      delay-seconds: 300
      initial-delay-seconds: 60
    copernicus:
      client-id: ${CDSE_CLIENT_ID}
      client-secret: ${CDSE_CLIENT_SECRET}
      token-url: https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token
      statistics-url: https://sh.dataspace.copernicus.eu/statistics/v1
```

Les identifiants proviennent du [Dashboard CDSE](https://dataspace.copernicus.eu/dashboard)
(*OAuth Clients → Create*). Détails OAuth et dépannage :
[`docs/copernicus-ndvi-oauth.md`](docs/copernicus-ndvi-oauth.md).

### Quota et débit

Limites CDSE du compte gratuit (Sentinel Hub APIs, reset le 1er du mois) :

| Ressource | Limite |
|---|---|
| Requêtes / mois | 10 000 |
| Requêtes / minute | 300 |
| Processing Units (PU) / mois | 10 000 |
| PU / minute | 300 |

- Compteur mensuel **persisté en base** (`ndvi_api_quota`, migration
  `v2.1.4_ndvi_api_quota.sql`) : réservation atomique, plafond garanti même après
  redémarrage ou en concurrence.
- Une unité est réservée avant l'envoi puis **remboursée si la réponse n'est pas 2XX** :
  CDSE ne facture que les requêtes réussies. Le token OAuth n'est pas un appel
  Sentinel Hub et n'est **pas** décompté.
- Le compteur local suit les **requêtes** ; le dashboard CDSE suit aussi les **PU**.
  1 requête Statistical coûte au minimum 0,01 PU et dépend de la taille, des bandes
  et des samples : les deux chiffres ne sont donc pas identiques.
- La taille de sortie est calculée à **10 m natif** (plafond 512×512) au lieu d'un
  suréchantillonnage 512×512 : les PU restent proportionnés à la surface de l'objet.
- Débit limité à **2 requêtes/seconde** (≤ 240 PU/min avec 2 PU max par requête),
  avec reprise sur `429` (`retry-after`).

### Activation et test réel

1. Renseigner `application.ndvi.enabled: true` et les identifiants (env/profil local,
   jamais en clair dans le repo).
2. Appliquer la migration `v2.2.6_vegetation_results.sql` si Flyway n'est pas utilisé
   sur la base, puis jouer manuellement le script de suppression des anciennes colonnes
   de `park_area_computed` après déploiement.
3. Test d'appel réel (désactivé par défaut) :
   `TestClientCopernicusVegetationLive` sur le parc de la Citadelle (Lille) — retirer
   `@Disabled` pour l'exécuter. Il consomme 1 requête du quota.

## Recommandation de l'OMS

 - [URBANISME ET SANTE](https://www.euro.who.int/__data/assets/pdf_file/0010/102106/E93982.pdf)
 - [Analyse préfecture](https://rstudio-pubs-static.s3.amazonaws.com/856429_6a6df33450a44c87b5d23638421c13a0.html#carte-r%C3%A9gionale-des-communes)

## Remerciements : 

### Pour les documentations

 - [OMS](https://www.who.int/fr)
 - [Institut national de l’information géographique et forestière (IGN)](https://www.ign.fr/)
 - [Commission Européenne](https://inspire.ec.europa.eu/)
 
### Pour les données

 - [GéoPortail](https://www.geoportail.gouv.fr)
 - [Cadastre](https://cadastre.data.gouv.fr)
 - [INSEE](https://www.insee.fr) 
 - [Métropole Européenne de Lille](https://www.lillemetropole.fr/)
 - [Ville de Roubaix](https://www.roubaix.fr)
 - [Ville de Tourcoing](https://www.tourcoing.fr)
 - [Ville de Villeneuve d'Ascq](https://www.villeneuvedascq.fr/)
 
### Pour le socle technique

 - [OpenStreetMap](https://www.openstreetmap.org/)
 - [OpenJDK](https://openjdk.org/), [SpringBoot](), [LocationTech](https://github.com/locationtech)
 - [PostgreSQL](https://www.postgresql.org/), [PostGIS](https://postgis.net/)
 - [VueJS](https://vuejs.org/), [Leaflet](https://leafletjs.com/), [Vue Leaflet](https://vue2-leaflet.netlify.app/)

  Plus de détails technique [ici](HOWTO.md).
 
 