# Rapport, 004 Voix

Preuve : essais automatiques sur émulateurs Android 8 et Android 14 (CI), et version signée pilotée à la voix sur un Android 14 distant, le 25 décembre 2026.

| | Résultat | Constaté |
|---|---|---|
| V1 | Réussi | Version signée, en français, caméra allumée : « filme », « filme 5 secondes », « suivant », « refais », « continue ». « Stop » et l'anglais : `VoiceTest` et essai de la phase 0, non rejoués avec la caméra |
| V2 | Réussi | `everyNumberIsUnderstoodInBothLanguages` |
| V3 | Réussi | Conversation jouée devant l'application : rien ne part ; « refais » dit pendant une prise est ignoré |
| V4 | Réussi | Modèles dans l'APK ; `ArchitectureTest` refuse la permission Internet |
| V5 | Réussi | Processus de la voix tué : bouton toujours là, moteur relancé seul en moins de 5 s, ordre suivant compris |
| V6 | Réussi sur émulateur | Ordres entendus et son présent dans la vidéo exportée. À confirmer sur un vrai téléphone : certains réservent le micro à la caméra ; la voix revient alors seule après la prise |
| V7 | Réussi | Essai montré une fois, « Je préfère filmer au doigt » présent |
| V8 | Réussi en partie | Règles de veille codées ; durée réelle sur batterie non mesurée |
