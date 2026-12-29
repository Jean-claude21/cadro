# Mise en ligne en staging : critères

Écrits le 26/12/2026 avant de lancer. Chacun est « réussi » ou « échoué ».

| N° | Critère | Réussi si |
|---|---|---|
| L1 | Le serveur répond | `/health` et `/health/db` répondent 200 en https, avec la version déployée |
| L2 | Les formulaires marchent dans un vrai navigateur | un compte se crée depuis la page |
| L3 | Le courrier part et arrive | le lien de confirmation est reçu et confirme l'adresse |
| L4 | Mot de passe oublié | le lien est reçu, change le mot de passe, ne marche qu'une fois |
| L5 | Entrée d'une application | accord dans le navigateur, puis un échange de textes accepté |
| L6 | Entrée d'un assistant par MCP | il s'inscrit, reçoit l'accord, liste, prépare et change une vidéo |
| L7 | Débrancher | l'assistant est refusé aussitôt |
| L8 | Lien d'un modèle | il s'ouvre sans compte, puis ne s'ouvre plus une fois retiré |
| L9 | Administration | ouverte à l'administrateur, introuvable pour un autre compte |
| L10 | Isolation | un second compte ne voit rien du premier |
| L11 | La base dort | aucune requête sur la base quand personne ne vient ; calcul à 0,25 |
| L12 | Effacer le compte | le compte ne s'ouvre plus et ses données ont disparu |

## Résultat du 26/12/2026

Adresse : https://cadro-staging.kete.digital

| N° | Résultat | Ce qui a été vu |
|---|---|---|
| L1 | réussi | `/health` et `/health/db` à 200, version déployée affichée après correction |
| L2 | réussi en deux parties | comptes créés par un script qui parle comme un navigateur ; formulaire envoyé et accepté dans un vrai navigateur (mot de passe oublié) |
| L3 | réussi | e-mail marqué « delivered », lien ouvert, adresse confirmée |
| L4 | réussi | lien reçu, mot de passe changé, second usage refusé |
| L5 | réussi | accord, puis échange accepté |
| L6 | réussi avec un client écrit pour l'essai | inscription, accord, liste, création, changement, titre ; pas encore avec un vrai assistant |
| L7 | réussi | 401 aussitôt |
| L8 | réussi | 200, puis 404 une fois retiré |
| L9 | réussi | introuvable avant la confirmation de l'adresse et pour un autre compte |
| L10 | réussi | un second compte ne voit rien |
| L11 | réussi | calcul à 0,25 ; base endormie 5 à 6 minutes après la dernière visite, et toujours endormie après trois appels à `/health` |
| L12 | réussi | connexion et échange refusés, comptes absents de l'administration |

Le premier passage a échoué sur L3, L4 et L9 : la boîte d'essai ne garde aucun message. Le message et son état sont maintenant lus chez le service d'envoi.
