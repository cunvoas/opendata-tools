# Contribuer à opendata-tools

Merci de vous intéresser au projet **Parcs et Jardins** ([parcs-et-jardins.autmel.ovh](https://parcs-et-jardins.autmel.ovh/)).

## Le projet en bref

L'application cartographie les parcs et jardins accessibles au public à l'échelle nationale (toutes les EPCI de France) et calcule leur accessibilité à pied :
- **Isochrones piétons** (300 m en zone dense, 1 200 m en zone périurbaine) croisés avec le carroyage INSEE 200 m / IRIS ;
- **Indicateurs OMS** (m² d'espaces verts par habitant, zones en déficit, simulation de nouveaux parcs) ;
- **Végétalisation (NDVI)** et **saisie participative** par les habitants et associations locales.

## Besoins prioritaires : UX & Frontend

Le cœur métier et les calculs géomatiques sont déjà bien avancés. **Nous cherchons en priorité des profils UX/UI et Frontend** pour améliorer :

- **UX / UI** : lisibilité de la carte, des légendes, des graphiques et des écrans de statistiques ; simplification des parcours sur mobile et desktop ; maquettes ou retours d'usage ;
- **Accessibilité** : conformité RGAA / WCAG (navigation clavier, contrastes, alternatives aux cartes et graphiques) ;
- **Frontend Vue 3** : composants de la carte publique (`geoservice-map-vue3`), responsive, performances, tests Vitest ;
- **Back-office (optionnel)** : amélioration ergonomique des vues Thymeleaf dans `geoservice-isochrone-v2`.

> **Bon à savoir pour contribuer au front :** pas besoin d'installer Java ni PostgreSQL/PostGIS. Par défaut (`VITE_DATA_MODE=static`), le front consomme directement les fichiers JSON publiés sur `autmel/geoservice-data`.

## Structure du dépôt & stack technique

| Module | Rôle | Stack principale |
|---|---|---|
| [`geoservice-map-vue3`](./geoservice-map-vue3/README.md) | Carte publique (PWA) | Vue 3, Vite, Tailwind CSS 4, Leaflet, Chart.js, Vitest |
| [`geoservice-isochrone-v2`](./geoservice-isochrone-v2/README.md) | Backend, calculs, back-office | Java 21, Spring Boot 4, Hibernate 7, Flyway, Thymeleaf, JTS, PostgreSQL + PostGIS |
| [`dbf2csv`](./dbf2csv/README.md) | Conversion de données OpenData | Java (DBF → CSV) |
| [`docker`](./docker/) | Images et déploiement | Docker, Reverse Proxy |

Qualité & sécurité suivies en CI : DeepSource, Codacy, SonarQube, Snyk.

## Démarrer rapidement

### Frontend (`geoservice-map-vue3`)

Prérequis : Node.js LTS + npm.

```bash
cd geoservice-map-vue3
npm ci
npm run dev      # serveur local (données statiques par défaut)
npm test         # tests unitaires (Vitest)
```

Pour brancher le front sur un backend local, créer un `.env.local` avec `VITE_DATA_MODE=dynamic` (voir [`geoservice-map-vue3/README.md`](./geoservice-map-vue3/README.md)).

### Backend (`geoservice-isochrone-v2`)

Prérequis : JDK 21, Maven, PostgreSQL + PostGIS (pour l'exécution complète).

```bash
cd geoservice-isochrone-v2
mvn test
```

## Parcours de contribution

1. **Discuter avant de coder** : ouvrez une issue (ou commentez une existante), en particulier pour une proposition UX, une maquette ou une nouvelle fonctionnalité.
2. **Créer une branche** depuis `main` et utiliser des messages de commit au format [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`, `chore:`…).
3. **Tester localement** (`npm test` / `mvn test`) et vérifier que le build passe.
4. **Ouvrir la Pull Request en mode Draft** (requis par le template du dépôt) puis passer en *Ready for review* une fois la checklist complétée.

## Licence

Ce projet est distribué sous licence **AGPL-3.0** (voir [`LICENSE`](./LICENSE)). Toute contribution est soumise à la même licence.
