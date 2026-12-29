# Décisions de Cadro

« Décidé » = parole de l'auteur. « Pris en autonomie » = choix fait pendant la construction, révisable.

| # | Sujet | Décision | Statut |
|---|---|---|---|
| D-001 | Plateforme | Android d'abord, en Kotlin et Jetpack Compose | Décidé 25/12/2026 |
| D-002 | Style | Noir et blanc, rouge pour l'enregistrement, orange pour le dépassement | Décidé 25/12/2026 |
| D-003 | V1 | Images et vidéos mélangées, voix pendant et après, musique importée | Décidé 25/12/2026 |
| D-004 | Réseau | Aucune permission Internet, aucun compte | Décidé 24/12/2026, remplacé par D-024 |
| D-005 | Données | Un projet est un document JSON dans Room : un nouvel élément ne demande pas de migration | Pris en autonomie |
| D-006 | Lecture | La lecture joue la composition de l'export (`CompositionPlayer`), en plus petit : ce qu'on voit est ce qui sort | Pris en autonomie |
| D-007 | Voix | Vosk dans un processus séparé : un plantage de la voix ne perd pas une prise | Pris en autonomie |
| D-008 | Reprise sans coupure | La caméra continue en réserve après le temps prévu ; « continue » garde cette réserve | Pris en autonomie |
| D-009 | Galerie | Le sélecteur de photos du système, et une copie dans l'application : aucune permission sur la galerie | Pris en autonomie |
| D-010 | Export | Un service de premier plan, avec notification : l'export survit quand on quitte l'application | Pris en autonomie |
| D-011 | Ordre pendant l'ouverture | Un ordre donné avant que la caméra soit prête est gardé, jamais perdu | Pris en autonomie |
| D-012 | Mesures du guide | La caméra déjà ouverte donne visage et lumière : pas de second flux, donc aucune image de moins dans la vidéo | Pris en autonomie |
| D-013 | Voix du guide | Seulement une voix installée sur le téléphone ; sans elle, les conseils restent écrits | Pris en autonomie |
| D-014 | Regard | ML Kit embarqué dans l'application, son envoi de statistiques retiré ; lu après la prise, jamais pendant | Pris en autonomie |
| D-015 | Réalisateur | Un conseil à la fois, silence dès que ça filme, rien ne bloque jamais | Décidé 25/12/2026 |
| D-016 | Versions | Une version est une vidéo ordinaire calculée à la demande : rien n'est copié ni gardé en double | Pris en autonomie |
| D-017 | Bibliothèque | Les plans sont ceux des vidéos existantes ; un fichier reste tant qu'une vidéo s'en sert | Pris en autonomie |
| D-018 | Coupe des silences | Proposée avec le temps gagné, jamais appliquée seule ; les moments retirés sont notés, le fichier ne change pas | Pris en autonomie |
| D-019 | Lecture d'un plan | Des règles sur le téléphone, sans intelligence artificielle ; ce qui n'est pas compris reste dans le conseil | Pris en autonomie |
| D-020 | Transitions | Un effet au bord de chaque plan, sans chevauchement : durée, son et sous-titres ne bougent pas | Pris en autonomie |
| D-021 | Marques | L'habillage est copié dans la vidéo ; effacer une marque n'efface aucune vidéo | Pris en autonomie |
| D-022 | Arrière-plan | Un nouveau fichier à côté de l'original, fait sur le téléphone, seulement sur demande | Pris en autonomie |
| D-023 | Contrôle | Il compare et prévient ; il ne bloque jamais un export | Pris en autonomie |
| D-024 | Compte facultatif | Décidé 25/12/2026 : un compte relie un assistant et partage un modèle. Sans lui, rien ne part. Images et sons ne partent jamais | Décidé 25/12/2026 |
| D-025 | Un seul passage | Le réseau n'existe que dans `packages/link` ; un essai refuse tout autre usage | Pris en autonomie |
| D-026 | Qui a raison | Le téléphone garde la vérité ; un changement reçu devient des `Edit`, annulées en un geste, et ne supprime rien | Pris en autonomie |
| D-027 | Quand | L'échange se fait quand on ouvre ou quitte l'application, jamais en boucle : la base peut dormir | Pris en autonomie |
| D-028 | Entrée | OAuth 2.1 avec PKCE dans le navigateur : l'application ne voit jamais le mot de passe | Pris en autonomie |
| D-029 | Séries | Chaque vidéo d'une série reste une vidéo ordinaire ; `[nom]` devient son nom dans les textes et les phrases | Validé 29/12/2026 |
| D-030 | Transitions mêlées | La dernière image d'avant est figée sous le début de la suivante : la durée ne bouge pas (étend D-020) | Pris en autonomie |
| D-031 | Vitesse | Les instants restent ceux du fichier ; la vitesse, les textes et les sons sont calculés à la lecture | Pris en autonomie |
| D-032 | Coupes sur la musique | Cadro propose et dit ce qui change ; sans pouls clair, il ne dit rien | Pris en autonomie |
| D-033 | Ce que l'assistant habille | Seulement si le téléphone a annoncé ses marques, donc s'il sait le comprendre ; un nom inconnu reçoit la liste | Pris en autonomie |
| D-034 | Méthode Cadro | Un texte court dans une Skill, servi par le site ; les outils suffisent sans elle | Pris en autonomie |
| D-035 | Mot dit | L'instant de chaque mot vient de la reconnaissance ; une ligne corrigée ou ancienne partage son temps selon la longueur des mots | Pris en autonomie |
| D-036 | Image de couverture | Dessinée par le même code que la vidéo, enregistrée à part : la vidéo ne change pas | Pris en autonomie |
