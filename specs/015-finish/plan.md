# Plan

- `Format`, `Transition`, `Look` et `brandId` dans le projet. La marque est copiée dans la vidéo : lecture et export ne dépendent pas d'elle. Changer la marque met à jour ses vidéos.
- Transitions : un effet au début et à la fin de chaque plan. Aucun plan ne se chevauche, donc durée, son et sous-titres restent identiques.
- Arrière-plan : un nouveau fichier est fabriqué sur le téléphone, à côté de l'original (`Take.scene`). Lecture et export restent légers. Le détourage vit dans `packages/vision`, le dessin dans `packages/media`.
- Horizontal : l'activité tourne seulement pendant le tournage d'une vidéo horizontale, sans être recréée.
- `domain/Delivery.kt` : contrôle avant livraison, pur et testé.
- Tables `brands` : migration 2 → 3 testée sur une vraie base.
