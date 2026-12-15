Feature: Hauteurs de bâtiments BDNB et OpenStreetMap

  Scenario: feature flipping désactivé refuse la demande de lot
    Given le batch bâti est désactivé
    And un jeton valide pour le batch bâti
    When je demande un lot bati "FR" source "BDNB" millesime "2026"
    Then l'API batch bâti répond 403
    And aucun job bâti n'est créé

  Scenario: demande de lot valide acceptée
    Given le batch bâti est activé
    And un jeton valide pour le batch bâti
    And le territoire bati "75" existe
    And le dépôt de file bâti accepte le lot "75" source "BDNB"
    When je demande un lot bati "75" source "BDNB" millesime "2026"
    Then l'API batch bâti répond 202 avec 1 job
    And le job bati "75" source "BDNB" est demandé

  Scenario: jeton invalide refusé
    Given le batch bâti est activé
    And un jeton invalide pour le batch bâti
    When je demande un lot bati "FR" source "BDNB" millesime "2026"
    Then l'API batch bâti répond 401

  Scenario: périmètre territorial inconnu
    Given le batch bâti est activé
    And un jeton valide pour le batch bâti
    And le territoire bati "99" n'existe pas
    When je demande un lot bati "99" source "BDNB" millesime "2026"
    Then l'API batch bâti répond 404
    And aucun job bâti n'est créé

  Scenario: demande en doublon idempotente
    Given le batch bâti est activé
    And un job bati existe déjà en attente pour "75" source "BDNB"
    When je demande le lot bati "75" source "BDNB" sans forcer
    Then aucun nouveau job bati n'est créé

  Scenario: hauteur absente restituée sans zéro
    Given un bâtiment sans hauteur ni niveau pour le bâti
    When la hauteur du bâtiment est arbitrée
    Then la hauteur du bâtiment est absente
    And la provenance de hauteur vaut "ABSENT"

  Scenario: heuristique niveaux par trois mètres
    Given un bâtiment avec 4 niveaux sans hauteur pour le bâti
    When la hauteur du bâtiment est arbitrée
    Then la hauteur du bâtiment vaut 12.00 m
    And la provenance de hauteur vaut "HEURISTIQUE"

  Scenario: lecture d'un territoire vide
    Given le territoire bati "75" existe
    And aucun bâtiment chargé pour le lot "75"
    When je lis l'API bati v1 pour le lot "75"
    Then l'API bati v1 répond 200 avec loaded à false
    And la liste de bâtiments est vide

  Scenario: lecture d'un lot invalide
    When je lis l'API bati v1 pour le lot "XX"
    Then l'API bati v1 répond 400

  Scenario: job BDNB en erreur passe IN_ERROR
    Given le batch bâti est activé
    And le fichier BDNB du lot "75" est absent
    When le job bati "75" source "BDNB" millesime "2026" est traité
    Then le job bati passe au statut "IN_ERROR"
