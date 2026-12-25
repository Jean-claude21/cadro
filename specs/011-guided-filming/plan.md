# Plan

- `domain/filming/Coach.kt` : ce que voit le téléphone (`Sight`) devient au plus un conseil (`Advice`). Pur, avec délais pour ne pas clignoter.
- `packages/camera` : visages et lumière viennent des mesures que l'appareil photo donne avec chaque image (`STATISTICS_FACES`, exposition). Aucun second flux : ni chaleur ni batterie en plus. L'inclinaison vient du capteur de gravité.
- `packages/voice/Speaker.kt` : la voix du téléphone, seulement si elle marche sans réseau.
- `packages/vision` : tête tournée ou non dans une prise finie (ML Kit embarqué ; son envoi de statistiques est retiré du manifeste).
- `features/filming/Director.kt` : enchaîne annonce, conseils, attente et tournage. Pur, testé avec une fausse horloge.
- `features/media/Takes.kt` : voir, choisir, comparer, supprimer.
- Aucune migration : les prises étaient déjà toutes gardées.
