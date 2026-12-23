NDVI Evolution

La réponse NDVI, GNDVI, NDRE de copernicus est par mois/jour, il n'y a que la préiode de mesure mas pas l'années.

les réponses sont actuellement stockée dans l'objet ParkAreaComputed.
Je veux modifier en gardant les datas déjà récupérée, prévoir le script de migration puis le script de drop column que je jouerai moi même.

le nouvel objet aura les données et des IDs de ParkAreaComputed, de ParcsEtJardin, iris, cadastre, carre200m. plus le type d'objet ( ParkAreaComputed et ParcsEtJardin sont une déclinaison de la même motion de parc avec un état différent quand aux calculs).

seul les service  ParkAreaComputed, rest  ParkAreaComputed doivent évoluer. le reste sera réalisé ultérieurment

## Réalisé (état actuel)

- Objet `VegetationResults` / table `vegetation_results` : `typeObjet` (`PARC_ET_JARDIN`, `IRIS`, `CADASTRE`), `parcEtJardinId`, `irisFid`, `cadastreId`, les 4 indices (NDVI, NDRE, GNDVI, SAVI) × moyenne/min/max/écart-type, `ndviAcquisitionDate`, `ndviRequestDate`. Pas de colonne année.
- `VegetationJob` / table `vegetation_job` : file d'attente par objet, clé métier `(type_objet, identifiant)`, statuts et relance forcée.
- `VegetationResultObjectType` : `PARC_ET_JARDIN`, `IRIS`, `CADASTRE`.
- Cibles : `ParcEtJardin.contour` (clé `ParcEtJardin.id`), `IrisShape.contour` (clé `IrisShape.fid`), `Cadastre.geoShape` (clé `Cadastre.idInsee`).
- `VegetationBatchJobService` écrit dans `vegetation_results` ; les mesures de végétation ne sont plus portées par `ParkAreaComputed`.
- `VegetationController` expose `GET /map/vegetation/summaries?com2co=&city=` depuis `vegetation_results`, sans année.
- Demandes : page de lancement des batchs `/mvc/management/compute/request` (EPCI ou ville, fan-out par ville pour un EPCI, relance forcée, par nature parcs / IRIS / cadastre) et `/mvc/park/new` (un parc, sans forcer).
- Écran public `/vegetation` (composant `AppVegetation.vue`), écran admin `/mvc/vegetation` (EPCI ou commune, la région ne déclenche rien), suivi `/mvc/management/jobs/vegetation/progress` + template `vegetationProgress.html`.
- Migration `v2.2.6_vegetation_results.sql` + script manuel `db/manual/drop_ndvi_from_park_area_computed.sql` (aucune reprise de données).
- Exports statiques sans année : `data/ndvi/<com2coId>/ndvi_<com2coId>.json` et `data/ndvi/<com2coId>/<insee>/ndvi_<insee>.json`.
- Tests OK : `TestVegetationBatchJobService`, `TestMvcVegetationControler`, `TestVegetationControllerSummary`, `TestServicePublicationExporterVegetation`, front `AppVegetation.test.js`.

Indice  Nom complet Ce qu'il mesure spécifiquement  Utilité pour notre étude
NDVI    Normalized Difference Vegetation Index  La densité globale de la végétation et la présence de chlorophylle active (via le spectre Rouge).   Détecter la fracture verte : Distinguer instantanément les zones purement minérales/bétonnées des zones végétalisées dans les quartiers.
GNDVI   Green Normalized Difference Vegetation Index    La concentration en chlorophylle et le stress hydrique (via le spectre Vert). Plus sensible que le NDVI sur la végétation dense.    Évaluer la fraîcheur : Repérer si les arbres des parcs souffrent de la sécheresse ou s'ils sont assez vigoureux pour créer de vrais îlots de fraîcheur urbains.
NDRE  Normalized Difference Red Edge Index    La structure de la canopée et l'azote foliaire (via la bande de transition Red Edge). Pénètre plus profondément le feuillage.   Mesurer la qualité de la strate arborée : Différencier une simple pelouse pelée (faible volume de fraîcheur) d'une forêt urbaine dense ou de grands arbres capables de filtrer l'air.
