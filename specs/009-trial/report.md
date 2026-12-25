# Rapport, 009 Essai complet

Preuve : CI verte sur Android 8 et 14, et version réduite et signée jouée sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| E1 | Réussi | `fromNothingToASharedVideo` : deux sections filmées, une image, un texte, la voix, lecture, export, galerie, sur Android 8 et 14. La musique est prouvée à part, dans le fichier exporté. Partage ouvert sur la version signée |
| E2 | Réussi | `aTemplateBecomesAVideoWhereEverythingChanges`, `aVideoBecomesATemplate` ; le tournage et l'export sont ceux de E1 |
| E3 | Réussi | 17 écrans photographiés en français clair et en anglais sombre, et 16 dans le parcours, comparés à la maquette |
| E4 | Réussi | 320 dp avec texte à 200 % sur Android 8 et 14 : mots entiers, actions atteignables |
| E5 | Réussi | Même parcours, export compris, sur les deux versions |
| E6 | Non fait | Aucun téléphone réel ici. Il reste à filmer à la voix sur un vrai téléphone : le partage du micro entre la voix et la caméra dépend du constructeur |
| E7 | Réussi | Version signée installée : filmer à la voix, exporter en quittant l'application, notification, partage. Fichier relu : 1080 × 1920, H.264, AAC, son présent |
| E8 | Réussi | Liste ci-dessous |

## Ce qui n'est pas prouvé

- Caméra et voix ensemble sur un vrai téléphone (E6), qualité d'image, chaleur et batterie.
- Retourner la caméra sur un appareil qui en a deux.
- Téléphone réellement plein pendant un tournage ou un export.
- Android 15 et 16, non essayés ici : l'export y arrêtait l'application, voir 010.
- « Stop » et les ordres en anglais avec la caméra allumée.
