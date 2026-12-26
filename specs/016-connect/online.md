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
