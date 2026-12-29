# Plan

- `domain/Template.kt` : `Look` (transition, format, couleur ; marque et musique restent sur ce téléphone).
- `domain/Series.kt` : liste de noms, création des vidéos, avancement. Pur, testé sans téléphone.
- `Project.series` : identité et nom de la série. Une vidéo ancienne n'en a pas.
- `storage` : la musique d'un modèle n'est jamais effacée tant que le modèle existe.
- `features/series` : nouvelle série, page de la série. La séance groupée (012) sert telle quelle.
- `finish/Exports` : plusieurs vidéos, l'une après l'autre.
- Serveur : le modèle partagé par lien garde transition, format et couleur.
