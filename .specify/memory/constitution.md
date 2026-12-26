# Cadro — Constitution

> Gouverne chaque spec. Sources : `PRODUCT.md`, `docs/ARCHITECTURE.md`, `docs/ROADMAP.md`,
> `docs/DECISIONS.md`, la maquette validée `docs/maquette/index.html`.

## Ligne directrice

On filme par petites sections, à la voix ou au doigt ; la vidéo se monte toute seule. Test de chaque
ajout : est-ce générique ? passe-t-il par le seul tuyau d'écriture ? peut-on l'annuler ? marche-t-il
sans Internet ? Une réponse non, et on n'ajoute pas.

## Principes

### I. Générique partout — NON NÉGOCIABLE

Cadro ne connaît aucun sujet. Cuisine, sport ou voyage n'existent que dans des modèles, et un modèle
est de la donnée. Une vidéo est faite de **pistes** (images, sons, textes) qui contiennent des
**éléments** avec un début, une durée et des réglages. Une nouvelle sorte d'élément ou de réglage
s'ajoute sans changer les autres ni migrer les vidéos gardées.

### II. Un seul tuyau d'écriture — NON NÉGOCIABLE

Toute modification d'une vidéo est une `Edit` appliquée par `packages/domain` et gardée par
`ProjectStore.edit`. Écran, voix et import passent par là. La dernière modification s'annule.

### III. Rien ne se perd — NON NÉGOCIABLE

Une nouvelle prise ne remplace jamais l'ancienne avant d'être gardée. Un appel, un plantage de la voix ou
un manque de place ne détruit aucune section. Couper est un réglage : le fichier filmé reste entier.

### IV. Sur le téléphone, sans compte ni réseau

Tout ce qui sert à filmer, monter et exporter marche sans compte et sans réseau. Images et sons ne partent jamais.
Le compte est facultatif ; lui seul envoie des textes, à l'ouverture et à la sortie, et tout passe par `packages/link`.

### V. Le domaine est pur, les outils sont derrière des ports

`packages/domain` est du Kotlin sans Android. CameraX, Vosk, Media3 et Room n'apparaissent que dans
leur paquet. Une feature n'importe jamais une autre feature.

### VI. Rien n'est affirmé sans preuve

Les critères sont écrits avant le code. Une spec est finie quand son `report.md` les suit un par un.
Une étape non faite est dite avec sa raison.

### VII. La forme

Les écrans reproduisent la maquette. Noir, blanc, gris ; rouge seulement quand ça enregistre ; orange
seulement pour un dépassement ou un point à revoir. Aucun texte visible dans le code : français et
anglais. Cibles de 44 dp au moins. Code en anglais, `docs/` et `specs/` en français.

## Workflow

- Branches durables `staging` et `main`, protégées : PR obligatoire, CI requise.
- Une spec = une branche `NNN-slug` tirée de `staging` = une PR vers `staging`. Publication : PR
  `staging` → `main`, qui construit l'APK signé.
- Chaque spec livre `spec.md`, `plan.md`, `tasks.md`, ses tests, `report.md`, ses décisions et sa ligne
  dans la feuille de route.
