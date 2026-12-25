# Rapport, 001 Socle

Preuve : PR 1, contrôles `check` (tests, lint, construction) et `device` (émulateur Android 14), verts le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| F1 | Réussi | La CI construit et teste sur une machine neuve, sans clé |
| F2 | Réussi | `EditTest` et `TimelineTest`, sans Android |
| F3 | Réussi | `aNewTakeKeepsTheOldOne`, `trimmingStaysInsideTheFile` |
| F4 | Réussi | `ProjectStoreTest` sur émulateur, vraie base Room |
| F5 | Réussi | `ProjectStoreTest`, section et prise remises |
| F6 | Réussi | `ProjectStoreTest`, fichier gardé tant qu'une vidéo ou une annulation en a besoin |
| F7 | Réussi | `documentsFromOtherVersionsAreRead` |
| F8 | Réussi | `templates.json`, et `noTopicInTheCode` |
| F9 | Réussi | `ArchitectureTest` ; permission Internet retirée du manifeste |
| F10 | Reporté | Aucun écran n'existe encore : la comparaison avec la maquette se fait dans 002, sur de vrais écrans |
