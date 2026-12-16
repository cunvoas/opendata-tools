Feature: Données LiDAR MNH IGN par parc

  Scenario: feature flipping désactivé refuse la demande
    Given le batch lidar est désactivé
    And un jeton valide pour le batch lidar
    When je demande un calcul lidar pour le parc 1
    Then l'API batch lidar répond 403

  Scenario: lancement valide pour un parc
    Given le batch lidar est activé
    And un jeton valide pour le batch lidar
    And le parc lidar 1 existe
    When je demande un calcul lidar pour le parc 1
    Then l'API batch lidar répond 202 avec 1 parc

  Scenario: jeton invalide refusé
    Given le batch lidar est activé
    And un jeton invalide pour le batch lidar
    When je demande un calcul lidar pour le parc 1
    Then l'API batch lidar répond 401

  Scenario: parc inconnu du référentiel
    Given le batch lidar est activé
    And un jeton valide pour le batch lidar
    And le parc lidar 99 n'existe pas
    When je demande un calcul lidar pour le parc 99
    Then l'API batch lidar répond 404

  Scenario: périmètre multiple refusé
    Given le batch lidar est activé
    And un jeton valide pour le batch lidar
    When je demande un calcul lidar pour le parc 1 et la ville 2
    Then l'API batch lidar répond 400

  Scenario: doublon en attente idempotent
    Given le batch lidar est activé
    And un job lidar existe déjà en attente pour le parc 5
    When je demande un calcul lidar pour le parc 5 sans forcer
    Then aucun nouveau job lidar n'est créé

  Scenario: job non couvert non rejoué sans forcer
    Given le batch lidar est activé
    And un job lidar existe déjà non couvert pour le parc 6
    When je demande un calcul lidar pour le parc 6 sans forcer
    Then aucun nouveau job lidar n'est créé

  Scenario: parc absent du référentiel passe en erreur
    Given le batch lidar est activé
    And le parc lidar 7 est absent du référentiel
    When le job lidar du parc 7 est traité
    Then le job lidar passe au statut "IN_ERROR"

  Scenario: parc couvert enregistre le résultat et passe traité
    Given le batch lidar est activé
    And le parc lidar 8 a un contour polygonal
    And IGN renvoie une mesure MNH couverte pour le parc 8
    When le job lidar du parc 8 est traité
    Then le job lidar passe au statut "PROCESSED"
    And une mesure lidar est enregistrée pour le parc 8

  Scenario: parc non couvert par IGN passe NOT_COVERED sans mesure
    Given le batch lidar est activé
    And le parc lidar 9 a un contour polygonal
    And IGN renvoie une absence de couverture pour le parc 9
    When le job lidar du parc 9 est traité
    Then le job lidar passe au statut "NOT_COVERED"
    And aucune mesure lidar n'est enregistrée pour le parc 9

  Scenario: lecture d'un parc couvert
    Given le parc lidar 10 existe
    And une mesure lidar existe pour le parc 10
    When je lis l'API lidar v1 pour le parc 10
    Then l'API lidar v1 répond 200 avec couverture "COVERED"

  Scenario: lecture d'un parc non couvert
    Given le parc lidar 11 existe
    And le job lidar du parc 11 est non couvert
    When je lis l'API lidar v1 pour le parc 11
    Then l'API lidar v1 répond 200 avec couverture "NOT_COVERED"

  Scenario: lecture d'un parc non calculé
    Given le parc lidar 12 existe
    And aucun job lidar ni mesure pour le parc 12
    When je lis l'API lidar v1 pour le parc 12
    Then l'API lidar v1 répond 200 avec couverture "NOT_COMPUTED"

  Scenario: lecture d'un parc inexistant
    Given le parc lidar 99 n'existe pas
    When je lis l'API lidar v1 pour le parc 99
    Then l'API lidar v1 répond 404
