# Architecture de Cadro

## 1. Trois étages

| Étage | Rôle | Où |
|---|---|---|
| Écrans | montrer, écouter la personne | `apps/android` (une feature par dossier) |
| Domaine | décider : sections, temps, textes, sons, commandes | `packages/domain` (Kotlin pur) |
| Outils | caméra, voix, montage, stockage | `packages/{camera,voice,media,storage}` |

## 2. Les notions

| Notion | Ce que c'est |
|---|---|
| Projet | une vidéo en cours ou finie : des sections, des sons, un style de texte |
| Section | une place dans la vidéo : un nom, un temps prévu, un conseil, un texte |
| Prise | ce qui remplit une section : vidéo filmée, vidéo importée ou image, avec son passage gardé |
| Son | un élément posé par-dessus : voix ou musique, avec début, passage, volume, baisse automatique |
| Modèle | un projet dont les sections sont vides ; fourni ou enregistré par la personne |
| Edit | une modification d'un projet ; la seule façon d'écrire |

## 3. Le seul tuyau

```
écran, voix ou import
  ↓ Edit
Project.apply(edit)            packages/domain, pur, testé
  ↓
ProjectStore.edit(id, edit)    packages/storage : garde le nouveau document et le précédent (annuler)
  ↓
Flow<Project>                  les écrans se redessinent
```

Un projet est un **document JSON** dans une ligne Room, avec quelques colonnes de résumé pour la liste.
Ajouter un champ ne demande donc aucune migration : une valeur absente prend sa valeur par défaut.

## 4. Du projet à l'image

`Timeline.of(project)` calcule, sans Android, la suite exacte de ce qui se voit et s'entend. La lecture et
l'export partent de cette même liste : ce qu'on voit est ce qui sort.

## 5. Le code

```
apps/android/             application : navigation, branchement des outils, features/<nom>
packages/domain/          Kotlin pur : modèle, Edit, Timeline, commandes vocales, modèles fournis
packages/design/          couleurs, police, composants de la maquette
packages/storage/         Room, fichiers, réglages
packages/voice/           Vosk, dans un processus à part
packages/camera/          CameraX
packages/media/           Media3 : lecture, export, images, formes d'onde, enregistrement de la voix
```

Un test d'architecture refuse qu'une feature en importe une autre et qu'un outil sorte de son paquet.
