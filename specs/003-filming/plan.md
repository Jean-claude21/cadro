# Plan

- `packages/camera` : `PhoneCamera` implémente `Shooter` (domaine) avec CameraX, un enregistrement à la fois. Un ordre donné pendant l'ouverture attend la caméra.
- `features/filming` : `Session` porte les étapes (prêt, décompte, prise, gardée, dépassement, coupée, plein, échec) et se teste sans téléphone ; `FilmingModel` y branche la voix, la veille et le bruit ; `Film` dessine.
- L'enregistrement continue en réserve après le temps prévu (D-008) : « continue » reprend donc sans trou, « suivant » oublie la réserve.
- La section en cours est notée dans les réglages : au retour après un arrêt brutal, la prise perdue est dite.
