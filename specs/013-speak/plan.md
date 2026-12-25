# Plan

- `Take.captions` et `Sound.captions` : lignes en temps du fichier. Couper, glisser ou coller une prise ailleurs ne les décale donc jamais.
- `Take.cuts` : moments retirés, en temps du fichier. `Timeline.of` découpe la prise en plusieurs plans ordinaires : lecture et export ne savent rien des coupes.
- `domain/Speech.kt` : mots → lignes, niveaux → silences. Pur, testé.
- Reconnaissance : même moteur que les ordres, sans liste de mots, dans le même processus à part (`TranscriptService`).
- Dessin : même `TextPainter` à l'écran et à l'export.
- `Section.script` : ce que la personne dit, pour le prompteur.
