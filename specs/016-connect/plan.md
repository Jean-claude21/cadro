# Plan

- `apps/server` : un seul programme Node (Hono, Postgres). Pages écrites côté serveur, sans construction. Ouvre `/health` sans la base.
- Isolation : chaque lecture passe par `withAccount`, un rôle sans privilège et la RLS forcée.
- Entrée : OAuth 2.1 avec PKCE, la même porte pour l'application et pour les assistants. L'application n'a pas d'écran de mot de passe.
- Le téléphone garde la vérité. Il envoie la fiche de chaque vidéo (des textes) ; le serveur lui rend les changements demandés par l'assistant, une seule fois. Ce que l'assistant lit est la fiche avec ses changements en attente.
- `packages/link` : le seul paquet qui ouvre le réseau. `domain/Sheet.kt` : ce qui part, et ce que devient un changement reçu, en pur.
- Un changement reçu devient des `Edit` ordinaires, en une fois : il s'annule comme le reste.
