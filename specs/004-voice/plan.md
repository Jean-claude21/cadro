# Plan

- `packages/voice` : Vosk dans le processus `:voice`, modèles français et anglais dans l'application, téléchargés à la construction et vérifiés par empreinte.
- `packages/domain/voice` : la compréhension des phrases, sans Android. Elle est la même que dans l'essai du 25 décembre.
- Pendant une prise, seuls « stop » et la réserve écoutent ; le reste appartient à la vidéo.
- Un moteur qui tombe est relancé ; sinon l'écran passe au gros bouton.
