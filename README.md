# Cadro

Filme des vidéos courtes par petites sections, à la voix ou au doigt. Android, sans compte ni réseau. Un compte facultatif relie un assistant et partage des modèles.

*Film short videos section by section, by voice or by touch. Android, no account, no network. An optional account links an assistant and shares templates.*

- Produit : [PRODUCT.md](PRODUCT.md)
- Architecture : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- Feuille de route : [docs/ROADMAP.md](docs/ROADMAP.md)
- Maquette : `docs/maquette/index.html`

## Construire

JDK 17 et le SDK Android 37 suffisent. `./gradlew :apps:android:assembleDebug` télécharge les modèles de voix
(environ 80 Mo), vérifie leur empreinte et construit l'APK.

## Composants tiers

Vosk et ses petits modèles français et anglais (Apache 2.0), AndroidX (Apache 2.0), polices Manrope et Geist
Mono (OFL).
