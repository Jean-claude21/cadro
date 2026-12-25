// Templates are data: a new domain is a new entry here, never new code.
// still: steps where a picture is enough.
// Step: [name fr, en, advice fr, en, on-screen text fr, en, seconds (full), seconds (short, 0 = skipped)]
const TEMPLATES = {
  cooking: { n: ['Cuisine', 'Cooking'], last: 0, still: [1, 3, 7], steps: [
    ['Le plat fini', 'Finished dish', 'Filme-le à la fin, près d’une fenêtre', 'Film it at the end, near a window', '', '', 3, 3],
    ['Les ingrédients', 'Ingredients', 'Pose tout sur la table, filme d’en haut', 'Lay everything out, film from above', 'Ingrédients : …', 'Ingredients: …', 5, 4],
    ['La préparation', 'Preparation', 'Montre le geste de près', 'Show the gesture up close', 'On prépare : …', 'We prepare: …', 5, 4],
    ['L’assaisonnement', 'Seasoning', 'Une épice à la fois', 'One spice at a time', '', '', 4, 0],
    ['La cuisson', 'Cooking', 'Garde le téléphone loin de la vapeur', 'Keep the phone away from steam', 'Cuisson : …', 'Cook for: …', 5, 5],
    ['On ajoute le reste', 'Add the rest', 'Verse lentement', 'Pour slowly', '', '', 5, 0],
    ['Ça mijote', 'Simmering', 'Un plan fixe suffit', 'One still shot is enough', '', '', 5, 0],
    ['L’accompagnement', 'Side dish', 'Même place que le plat', 'Same spot as the dish', '', '', 3, 0],
    ['Le dressage', 'Plating', 'Commence avec l’assiette vide', 'Start with an empty plate', '', '', 6, 4],
    ['La dégustation', 'Tasting', 'Une seule bouchée, de près', 'One bite, up close', 'Bon appétit', 'Enjoy', 4, 0]] },
  product: { n: ['Produit', 'Product'], still: [1, 3, 6], steps: [
    ['L’accroche', 'Hook', 'Montre le problème que le produit règle', 'Show the problem it solves', 'Tu connais ça ?', 'Sound familiar?', 3, 0],
    ['Le produit entier', 'Whole product', 'Fond simple, produit au centre', 'Plain background, product centred', 'Voici …', 'Meet …', 5, 3],
    ['Le déballage', 'Unboxing', 'Ouvre lentement, mains visibles', 'Open slowly, hands visible', '', '', 5, 0],
    ['Les détails', 'Details', 'Très près, tourne autour', 'Very close, move around it', '', '', 5, 4],
    ['L’utilisation', 'In use', 'Une personne s’en sert vraiment', 'Someone really using it', '', '', 5, 5],
    ['Le résultat', 'Result', 'Même cadre que l’accroche', 'Same frame as the hook', '', '', 4, 0],
    ['Où le trouver', 'Where to get it', 'Laisse de la place pour le texte', 'Leave room for the text', 'Disponible : …', 'Available: …', 3, 3]] },
  sport: { n: ['Sport', 'Sport'], steps: [
    ['La présentation', 'Intro', 'En pied, face à la caméra', 'Full body, facing the camera', 'Exercice : …', 'Exercise: …', 4, 3],
    ['L’échauffement', 'Warm-up', 'Deux mouvements suffisent', 'Two moves are enough', 'Échauffement', 'Warm-up', 6, 0],
    ['La position', 'Position', 'De profil, corps entier', 'Side view, whole body', 'Dos droit', 'Straight back', 6, 5],
    ['Le mouvement', 'The move', 'Deux répétitions lentes', 'Two slow reps', '', '', 7, 8],
    ['L’erreur à éviter', 'Common mistake', 'Montre l’erreur, puis corrige', 'Show the mistake, then fix it', 'À éviter', 'Avoid this', 6, 4],
    ['La version facile', 'Easier version', 'Même angle que le mouvement', 'Same angle as the move', 'Plus facile', 'Easier', 6, 0],
    ['La série', 'Full set', 'Rythme normal', 'Normal pace', '… répétitions', '… reps', 7, 0],
    ['La fin', 'Outro', 'Souffle, regarde la caméra', 'Breathe, look at the camera', '', '', 3, 0]] },
  tutorial: { n: ['Tutoriel', 'Tutorial'], last: 0, still: [0, 1], steps: [
    ['Le résultat', 'The result', 'Filme-le à la fin, montre-le en premier', 'Film it last, show it first', 'On va faire : …', 'We will make: …', 4, 3],
    ['Le matériel', 'What you need', 'Tout sur la table, vu d’en haut', 'Everything on the table, from above', 'Matériel : …', 'You need: …', 6, 4],
    ['Étape 1', 'Step 1', 'Une seule action par plan', 'One action per shot', '1. …', '1. …', 8, 6],
    ['Étape 2', 'Step 2', 'Garde le même cadre', 'Keep the same frame', '2. …', '2. …', 8, 6],
    ['Étape 3', 'Step 3', 'Approche-toi des mains', 'Move closer to the hands', '3. …', '3. …', 8, 0],
    ['Étape 4', 'Step 4', 'Garde le même cadre', 'Keep the same frame', '4. …', '4. …', 8, 0],
    ['Le point difficile', 'The tricky part', 'Ralentis le geste', 'Slow down', 'Attention', 'Careful here', 7, 0],
    ['La vérification', 'The check', 'Montre comment savoir si c’est bon', 'Show how to tell it is right', '', '', 6, 0],
    ['Le rendu final', 'Final look', 'Fais le tour lentement', 'Move around slowly', '', '', 5, 6]] },
  travel: { n: ['Voyage', 'Travel'], still: [4, 6, 8], steps: [
    ['Le départ', 'Leaving', 'Sac, porte, clés', 'Bag, door, keys', 'Direction …', 'Off to …', 3, 3],
    ['Le trajet', 'The ride', 'Par la fenêtre, téléphone stable', 'Out of the window, phone steady', '', '', 4, 3],
    ['L’arrivée', 'Arriving', 'Marche vers le lieu', 'Walk towards the place', '', '', 4, 0],
    ['Le lieu', 'The place', 'Plan large, très lent', 'Wide shot, very slow', '', '', 5, 3],
    ['Un détail', 'A detail', 'Une matière, une couleur', 'A texture, a colour', '', '', 4, 0],
    ['La rue', 'The street', 'Plan fixe, laisse passer les gens', 'Still shot, let people pass', '', '', 4, 0],
    ['Le repas', 'The meal', 'D’en haut, avant de manger', 'From above, before eating', '', '', 4, 0],
    ['Le moment fort', 'The highlight', 'Filme ta réaction aussi', 'Film your reaction too', '', '', 5, 3],
    ['La vue', 'The view', 'Au lever ou au coucher du soleil', 'At sunrise or sunset', '', '', 4, 3],
    ['Le retour', 'Heading back', 'Même plan que le départ', 'Same shot as leaving', '', '', 3, 0]] }
};
