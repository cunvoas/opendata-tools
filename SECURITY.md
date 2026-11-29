# Politique de sécurité (Security Policy)

## Versions maintenues

Seule la version déployée en production reçoit les correctifs de sécurité, via les mises à jour automatiques Dependabot et les audits OWASP. Les autres versions ne sont plus maintenues.

## Signaler une vulnérabilité

**Merci de ne pas ouvrir d'issue publique** pour signaler une faille de sécurité.

Si vous découvrez une vulnérabilité (injection SQL/XSS, exposition de données, contournement d'authentification, faille sur une dépendance) :

1. **Canal privilégié (GitHub Private Vulnerability Reporting)** : utilisez l'onglet **Security > Advisories > Report a vulnerability** du dépôt pour nous transmettre un rapport confidentiel.
2. **Informations utiles à inclure** :
   - Le module concerné (`geoservice-isochrone-v2`, `geoservice-map-vue3`, scripts Python/SQL, configuration Docker).
   - Les étapes précises pour reproduire le problème ou une preuve de concept (PoC).
   - L'impact potentiel estimé.

### Engagements de traitement

- **Évaluation et plan de correction** : traitement les failles critiques ou élevées (CVSS ≥ 7.0).
- **Publication** : un correctif sera publié dès validation des tests de non-régression.

---

## Mesures de sécurité intégrées au projet

Ce dépôt applique une approche *Defense-in-Depth* adaptée à un hébergement frugal et souverain :

- **Analyse des dépendances (SCA)** :
  - Surveillance quotidienne automatisée via **Dependabot** (Maven, NPM, Docker, GitHub Actions).
  - Fusion automatique limitée aux mises à jour **patch** et **minor** ; les mises à jour **major** restent à valider manuellement.
  - Audit **OWASP Dependency-Check** (`mvn -Powasp dependency-check:check`) configuré pour bloquer le build dès qu'un score **CVSS ≥ 7** est détecté.
  - Surcharges explicites (`overrides` / propriétés Maven) pour appliquer immédiatement les correctifs de CVE critiques.
- **Qualité et analyse statique (SAST)** :
  - Analyse continue via **SonarQube** et **Snyk** sur le code backend et frontend.
  - Protection XSS systématique sur les rendus cartographiques Leaflet (`escapeHtml`) et les infobulles.
- **Gestion des secrets et authentification** :
  - Hachage des mots de passe via **Argon2** (BouncyCastle) avec paramètres renforcés.
  - Architecture préparée pour le coffre-fort de secrets **OpenBao** (KV v2 / AppRole) avec mode `fail-fast` et masquage des traces d'erreurs en production (`show-stacktrace-on-error: false`).
- **Protection de la vie privée** :
  - Aucun traceur publicitaire tiers : statistiques d'audience auto-hébergées via **Matomo** et désactivation explicite du suivi des ouvertures/clics sur les e-mails transactionnels (**Mailjet**).
