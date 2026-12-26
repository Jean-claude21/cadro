# Plan

- `Section.part` (START, CORE, END) et `Section.place` (texte libre). Valeurs par défaut : les anciennes vidéos se lisent sans migration.
- `domain/Versions.kt` : `Project.versions()` donne des projets ordinaires. Lecture et export ne changent pas : on leur donne une version.
- `domain/Batch.kt` : file d'attente pure (vidéo, section) pour plusieurs projets, par vidéo ou par lieu.
- La séance ouvre l'écran de tournage existant sur une section, puis la suivante de la file. L'écran de tournage n'apprend rien des séances : il reçoit seulement ce qui vient après.
- Bibliothèque : aucune nouvelle table. Les plans sont ceux de tous les projets ; les fichiers sont déjà partagés et gardés tant qu'un projet en a besoin.
- Import groupé : la répartition est une fonction pure du domaine.
