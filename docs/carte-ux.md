# Carte UX, première version Android

Les sections ci-dessous décrivent la maquette 2 (gardée dans `maquette-v2`). La maquette 3 est décrite à la fin.

La maquette 1, centrée sur la cuisine, reste dans `maquette-v1`.

## Critères (écrits avant le dessin)

1. Aucun écran commun ne parle d'un domaine précis ; le domaine vient seulement du modèle ou de l'exemple.
2. Du vide, on filme une première section sans rien préparer ni nommer.
3. « Filme 5 secondes » crée la section, règle le temps, filme et range.
4. On ajoute une section avant, pendant et après le tournage.
5. En tournage, l'état et la section se lisent à 1 mètre ; chaque action marche aussi au doigt.
6. Le dépassement est signalé pendant le tournage, dans la liste et à l'ajustement.
7. Le conseil n'apparaît jamais sur la vidéo ; le texte n'est incrusté qu'à l'export.
8. Un texte trop long ou à compléter est signalé avant l'export.
9. Une prise ratée ne détruit jamais la précédente ; on reprend sans rien perdre.
10. Chaque écran existe en français et en anglais ; les écrans clairs existent aussi en sombre.
11. Le rendu suit Trame : angles de 2 à 4 px, traits de 1 px, Inter, Geist Mono, aucune ombre décorative.
12. Cibles tactiles de 44 px au moins, contraste de texte de 4,5:1 au moins.

## Personnes

- **Afi, premier jour** : veut filmer tout de suite. Départ vide, une phrase à dire.
- **Marc, trois vidéos par semaine** : enregistre sa structure et la reprend.
- **Inès, coach** : filme de loin, bruit de salle, répétitions de longueur variable. Voix, puis bouton géant.
- **Koffi, vendeur** : ne sait pas quoi filmer. Le modèle Produit lui dit quoi montrer et comment.
- **Lila, téléphone modeste** : appels, peu de place. Rien n'est perdu, la cause est dite.

## Une page par vidéo

Le plan, le tournage et le montage étaient trois écrans dans la maquette 1. C'est maintenant une seule page,
« la vidéo », avec deux onglets : **Sections** et **Textes**. Elle change d'action principale selon l'état :
Filmer, Continuer, puis Exporter.

| Écran | Question | Réponse | États |
|---|---|---|---|
| Mes vidéos | Où j'en étais ? | La vidéo en cours, « Continuer » | vide, en cours, terminées |
| Nouvelle vidéo | Je prépare ou je filme ? | Deux chemins, le vide d'abord | |
| Modèles | Qu'est-ce qui me guide ? | Étapes et durée de chaque modèle | les miens, fournis |
| Un modèle | Ça me convient ? | Court ou complet, temps et conseils | court, complet |
| La vidéo, Sections | Qu'est-ce qui est fait ? | Aperçu, bande, liste | prévue, en cours, complète, incomplète |
| Une section | Qu'est-ce que je règle ? | Temps, conseil, texte | |
| Prêt, départ vide | Je dis quoi ? | « Filme 5 secondes » | |
| Prêt, section prévue | Quelle étape, comment ? | Nom, temps, conseil | |
| Décompte, Ça filme | Combien il reste ? | Un chiffre géant | |
| Temps atteint | C'est bon ? | suivant, refais, continue | |
| Ça dépasse | De combien ? | Secondes en plus, en orange | |
| La vidéo, Textes | J'écris où ? | Une image, un champ, à la suite | à compléter, trop long, masqués |
| Style | Ça rend comment ? | Quatre styles sur la vraie image | toute la vidéo, une section |
| Texte d'une section | Il sera lisible ? | Aperçu avec la zone des applications | |
| Ajuster | Je garde quoi ? | Fenêtre à glisser, dépassement gardé ou coupé | |
| Exporter | Je sors quoi ? | Avec ou sans textes, points à revoir | en cours, prêt, échec |
| Garder comme modèle | Je pourrai refaire pareil ? | Nom, sections, temps, conseils, textes | |

## Décisions prises en dessinant, à valider

- **« Continue » sans coupure** : la caméra garde quelques secondes en réserve après le temps prévu.
- **Le texte à compléter** (« Ingrédients : … ») n'est pas incrusté tant qu'il n'est pas complété.
- **Filmer en dernier** : le résultat ouvre certaines vidéos mais se filme à la fin.
- **Le nom d'une section vide** est « Section 1 », « Section 2 » ; on le change après.

## À vérifier avant de coder

- « Filme 5 secondes » reconnu de loin, sans connexion, avec du bruit, en français et en anglais.
- Batterie et chaleur avec le micro ouvert une heure.
- Réserve avant et après la prise sur des téléphones modestes.
- Place réelle prise en bas de l'écran par TikTok et Instagram.

## Vérification de la maquette 2 (24/12/2026)

| Critère | Résultat |
|---|---|
| 1 | Réussi : textes communs relus ; tournage montré en sport, montage en cuisine, produit et marché dans la liste |
| 2, 3, 4, 6 | Réussi : parcours simulé (départ vide, « filme 5 secondes », ajout après coup, dépassement puis coupe) |
| 5 | Relu sur captures, à confirmer sur un vrai téléphone à 1 mètre |
| 7, 8 | Réussi en maquette : textes cachés ou affichés, texte à compléter listé à l'export |
| 9 | Dessiné ; à prouver dans l'application |
| 10 | 40 écrans contrôlés, français et anglais, clair et sombre |
| 11 | Couleurs, traits, angles et polices repris de `trame.css` ; seuls le dialogue et le téléphone dessiné ont une ombre ou un arrondi propre |
| 12 | Réussi hors images : cibles mesurées, contraste mesuré ; sur la caméra, jugé à l'œil |

Les cinq modèles ont été parcourus du début à la fin, en version courte et complète.


---

# Maquette 3 : noir et blanc, images, voix après, musique (25/12/2026)

Style validé : `proposition-v3/`. Le critère 11 (rendu Trame) est remplacé par le critère 13.

## Critères écrits avant le dessin

13. Noir, blanc et gris. Rouge seulement quand ça enregistre, orange seulement pour un dépassement ou un point à revoir. Manrope, boutons de 48 px, angles de 6 et 8 px, traits fins.
14. L'application s'ouvre sur une vidéo qui joue. Mes vidéos en montre une aussi.
15. Une section est remplie par une vidéo filmée, une vidéo du téléphone ou une image, depuis le même endroit.
16. Le temps se règle dans la liste, sans ouvrir de montage. Une vidéo ne s'allonge pas au-delà de ce qui a été filmé.
17. Une image marche sans texte et sans son ; on la recadre et on coupe son léger zoom.
18. On raconte pendant que la vidéo joue ; on écoute, on refait ou on garde.
19. On importe sa musique, on choisit le passage et le volume ; elle baisse quand on parle.
20. Le son filmé se coupe section par section.
21. Aucune fonction de la maquette 2 ne disparaît.

## Questions que les nouveaux écrans doivent fermer

| Personne | Question | Réponse |
|---|---|---|
| Koffi, vendeur | J'ai déjà des photos du produit, je dois refilmer ? | « Ajouter », plusieurs images d'un coup, un seul temps |
| Afi, cuisine | La vidéo du téléphone dure 6 s, je veux 3 s ? | Le passage se choisit en glissant |
| Inès, coach | La salle est bruyante, on n'entend rien | Son coupé par section, puis voix après |
| Marc, régulier | Où sont ma voix et ma musique ? | Onglet Son : trois pistes sous la vidéo |
| Lila, téléphone modeste | Je me trompe en parlant | Pause, refaire ; rien n'est remplacé avant « Garder » |

## Une place par réglage

- **Sections** : quoi et combien de temps. **Textes** : ce qui s'écrit. **Son** : ce qui s'entend.
- « Ajouter » réunit filmer, image ou vidéo du téléphone, et section vide.
- L'export reste dans la barre du haut dès qu'une section est remplie, et devient l'action principale quand tout l'est.
- Les commandes vocales sont coupées pendant qu'on raconte : dire « continue » ne doit rien déclencher.

## À vérifier avant de coder

- Couper le mot « continue » du son filmé sans abîmer la phrase.
- Le sélecteur d'Android est un écran du système : le choix du temps viendra peut-être juste après lui, pas dedans.
- Formats de musique lus par le téléphone.

## Vérification de la maquette 3 (25/12/2026), 51 écrans

| Critère | Résultat |
|---|---|
| 13 | Réussi, relu sur captures. L'orange du dépassement est gardé : il doit se distinguer du rouge |
| 14 | Réussi en maquette. La vidéo est provisoire : des photos animées, pas une vraie recette filmée |
| 15 à 20 | Réussi en maquette : parcours simulés (ajout de deux médias, section vide remplie, passage choisi, image agrandie, son coupé, voix gardée, musique gardée puis enlevée) |
| 21 | Réussi : les 40 écrans d'avant existent. Déplacements : l'aperçu passe de la page Sections au bouton Lecture en haut ; « Filmer encore » passe dans « Ajouter » ; l'export d'une vidéo incomplète passe dans la barre du haut |
| 10, 12 | Réussi : français et anglais, clair et sombre, aucun débordement, cibles et contrastes mesurés hors images |

Le son, la caméra, le montage et l'export ne sont pas prouvés : la maquette les dessine seulement.
