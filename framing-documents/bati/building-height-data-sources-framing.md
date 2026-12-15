# Sources open data : profil et hauteur des bâtiments en France

Comparatif de quatre sources pour obtenir la hauteur / le nombre de niveaux du bâti en France :
**BDNB**, **IGN (BD TOPO / BD Altimétrie)**, **OpenStreetMap** (implémentation Overpass déjà existante), **Cerema (Datafoncier)**.

## Tableau récapitulatif

| Critère | BDNB | IGN (BD TOPO) | OpenStreetMap | Cerema (Datafoncier) |
|---|---|---|---|---|
| Hauteur des bâtiments | ✅ champ `nb_floors`, `h_max` (m) | ⚠️ via `build` (hauteur approx.) | ✅ `building:height`, `building:levels` | ❌ (foncier : valeurs/vacance, pas hauteur) |
| Profil / MNT du terrain | ❌ (bâti uniquement) | ✅ BD Altimétrie (MNT 25 m) | ❌ (sauf tags ponctuels) | ❌ |
| Couverture nationale | ✅ 32 M de bâtiments | ✅ 100 % du territoire (source officielle) | ❌ inégale (dense en ville, clairsemée en zone rurale) | ✅ foncier (emprises bâties + valeurs) |
| Licence | Licence Ouverte 2.0 (gratuite, cumulative) | Licence OPEN IGN (usage pro OK, redistribution encadrée) | ODbL (gratuite, share-alike) | Licence Ouverte (gratuite) |
| Format / accès | Téléchargement direct (GeoJSON, GPKG, SHP, CSV) + API | WFS/REST géo.ign.fr, Tuiles | API Overpass (déjà en place) | Téléchargement open-data + API |
| Mise à jour | Annuelle (v0.7 : nov. 2026) | Continue (BD TOPO) | Continue (communauté) | Annuelle (calendrier publié) |
| Précision hauteur | Bonne (estimation par IA/morphologie, ±1 niveau) | Approchée (empreinte + hauteur moyenne) | Dépend du contributeur (hétérogène) | N/A (pas de hauteur) |
| Effort d'intégration | Faible (fichiers à charger) | Moyen (WFS, filtres géo) | Déjà fait | Faible (fichiers à charger) |

## 1. BDNB — Base de Données Nationale des Bâtiments

- **Site** : https://bdnb.io/ · **Docs** : https://docs.bdnb.io/ · **Data.gouv** : https://www.data.gouv.fr/datasets/base-de-donnees-nationale-des-batiments
- **Contenu** : carte d'identité de chacun des 32 M de bâtiments résidentiels et tertiaires, issues du croisement d'une vingtaine de bases publiques (cadastre, RP, DPE, BDTOPO…).
- **Champs utiles** (open data) :
  - `nb_floors` — nombre de niveaux (int, le champ le plus fiable de la base)
  - `h_max` — hauteur max estimée (m)
  - `surface` (m²), `an_nef` / `an_c` (date de construction), `type_precaire`, `dpe_climat`, etc.
- **Accès** :
  - Téléchargement par lot national ou par département : formats GeoJSON, GeoPackage (QGIS > 3.36), Shapefile, CSV.
  - API REST : https://api-bdnb.opendatasoft.com (schéma ODS, requêtes paginées).
- **Avantages** : couverture 100 % du bâti français, licence permissive, gratuit, prêt à l'emploi.
- **Limites** : la hauteur est **estimée** (souvent dérivée du nombre de niveaux) ; pas de profil altimétrique du terrain ; maj annuelle → retard sur les chantiers récents.
- **Bon usage** : socle de caractérisation du parc bâti (hauteur/niveaux/surface) — complémentaire, pas concurrent, de ton implémentation Overpass.

## 2. IGN — BD TOPO et BD Altimétrie

- **Site** : https://geoservices.ign.fr/ (compte requis pour la WFS), documentation : https://geoservices.ign.fr/documentation
- **Deux produits distincts** :
  - **BD TOPO** : bases de données vectorielles officielles, dont la couche `build` avec `longueur`, `largeur`, `hauteur` (m) et `nature` pour le bâti.
  - **BD Altimétrie / MNT 25 m** : modèle numérique de terrain pour le **profil** du sol (altitude du terrain), WFS + dalles.
- **Accès** :
  - WFS/REST : `https://data.geosuIGN.fr/geoserver/...` (nécessite une licence OPEN, inscription en ligne, gratuite pour usage non commercial).
  - Tuiles vectorielles et dalles MNT.
- **Avantages** : donnée officielle, exhaustive, profil terrain (MNT) disponible — la seule des trois à donner l'altitude du sol.
- **Limites** : la hauteur de la couche `build` est une estimation ; redistribution des données brutes encadrée par la licence ; accès par compte.
- **Bon usage** : calcul du dénivelé / altitude (à ne pas confondre avec hauteur du bâtiment), fond de carte officiel, croiser avec la BDNB.

## 3. OpenStreetMap (Overpass)

- **Déjà implémenté** côté `opendata-tools`.
- **Champs utiles** : `building`, `building:levels`, `building:height` (m), `building:min_level`.
- **Requête type** :

  ```overpass
  [out:json][timeout:180];
  area["ISO3166-1"="FR"][admin_level=2]->.fr;
  way["building"]["building:levels"](area.fr);
  out tags center;
  ```

- **Hauteur estimée** quand `building:height` absent : `nb_niveaux × ~3 m` (heuristique, à documenter).
- **Points d'attention** :
  - Couverture très inégale (parfait dans les centres-villes, vide à la campagne) — ne pas conclure "pas de bâtiment" là où la donnée manque.
  - `building:levels` ≠ hauteur exacte (hauteur de plafond variable, toitures particulières).
  - Overpass : limiter la taille des requêtes (areas + timeout), sinon 504 fréquents.
- **Bon usage** : source communautaire à jour, gratuite, déjà intégrée — à garder comme source principale là où la couverture est bonne, et croiser avec BDNB pour combler les trous.

## 4. Cerema — Datafoncier

- **Site** : https://datafoncier.cerema.fr/ · **Open-data** : https://datafoncier.cerema.fr/open-data
- **Contenu** : le Cerema retravaille les données foncières (fichiers fonciers / DVF) en jeux dérivés open-data : **DVF+** (valeurs foncières), **RFP** (Référentiel Foncier Présumé Public), **LOVAC** (logements vacants), **CoproFF** (copropriétés), **FUSAC** (foncier à usages d'activités), tables communales de consommation d'espace.
- **Pertinence hauteur** : le Cerema ne fournit **pas de hauteur ni de nombre de niveaux**. Apporte en revanche la **valeur foncière**, l'ancienneté, les **emprises bâties** (EmpCom) et la consommation d'espace — utile pour prioriser/croiser, pas pour mesurer.
- **Accès** : téléchargement open-data (CSV/GeoJSON) sur datafoncier.cerema.fr, calendrier de publication des données.
- **Avantages** : open data gratuit, données foncières officielles (valeurs, vacance, emprises), utile en enrichissement.
- **Limites** : pas de géométrie de toiture détaillée ni de hauteur ; l'usage principal est foncier/économique, pas la caractérisation physique du bâti.
- **Bon usage** : enrichir l'analyse (valeur, vacance, artificialisation) autour d'un jeu de hauteur (BDNB/OSM), pas en source de hauteur.

## Recommandation

1. **BDNB** comme socle national hauteur/niveaux (couverture complète, licence libre).
2. **IGN MNT** pour le profil altimétrique du terrain quand le dénivelé compte.
3. **OSM/Overpass** conservé en source complémentaire/temps réel, en signalant ses limites de couverture.
4. **Cerema Datafoncier** en enrichissement (valeur foncière, vacance, emprises) — pas en source de hauteur.

Complémentarité : BDNB (bâti, exhaustive) + MNT (terrain) + OSM (fraîcheur communautaire) + Cerema (foncier/économie) → les sources se recoupent sans doublon fonctionnel.

## Références

- BDNB : https://bdnb.io/ · https://docs.bdnb.io/ · https://www.data.gouv.fr/datasets/base-de-donnees-nationale-des-batiments
- IGN : https://geoservices.ign.fr/documentation · https://geoservices.ign.fr/bdtopo · https://geoservices.ign.fr/altimetrie
- OSM : https://wiki.openstreetmap.org/wiki/Key:building:levels · https://wiki.openstreetmap.org/wiki/Key:building:height
- Overpass : https://overpass-turbo.eu/ · https://wiki.openstreetmap.org/wiki/Overpass_API
- Cerema : https://datafoncier.cerema.fr/ · https://datafoncier.cerema.fr/open-data