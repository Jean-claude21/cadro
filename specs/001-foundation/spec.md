# 001 : le socle

Critères écrits avant le code.

## Ce que ça apporte

Rien de visible encore : l'application s'ouvre sur son logo. Mais une vidéo existe comme donnée, se
modifie par un seul chemin, se garde et s'annule.

## Critères

| N° | Réussi si |
|---|---|
| F1 | Le dépôt se construit et se teste dans la CI, sans clé ni réglage à la main |
| F2 | Une vidéo contient des sections (à remplir ou remplies), des sons, un style de texte ; toute modification est une `Edit` pure |
| F3 | Refaire une prise garde l'ancienne ; couper ne touche jamais au fichier |
| F4 | Trente modifications lancées en même temps sont toutes gardées |
| F5 | Supprimer une section s'annule, avec sa prise |
| F6 | Un fichier est effacé seulement quand plus aucune vidéo n'en a besoin, annulation comprise |
| F7 | Un document écrit par une autre version se lit : champ inconnu ignoré, champ absent par défaut |
| F8 | Les cinq modèles fournis sont de la donnée ; aucun sujet n'apparaît dans le code |
| F9 | Une feature ne peut pas en importer une autre, un outil ne sort pas de son paquet, l'application n'a pas Internet |
| F10 | Les composants reprennent les couleurs, tailles et rayons de la maquette, en clair et en sombre |
