# Rapport

Serveur essayé sur PGlite et sur un vrai Postgres 17. Téléphone, serveur et assistant essayés ensemble sur un Android simulé. Aucun essai encore sur un vrai téléphone ni avec un vrai assistant ; le serveur est en ligne en staging (voir `online.md`).

## Trouvé et corrigé en testant

- Dans un vrai navigateur, tous les formulaires étaient refusés : l'en-tête `referrer-policy: no-referrer` cachait d'où ils venaient. Les essais automatiques ne le voyaient pas ; l'un d'eux le surveille maintenant.
- Sur un petit téléphone, le bouton « Se connecter » passait à la ligne.
- Une vidéo d'un ancien téléphone restait dans le compte : elle se retire maintenant depuis la page Vidéos.
