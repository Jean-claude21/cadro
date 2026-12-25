# Working in cadro

Read first: `.specify/memory/constitution.md`, then `docs/ARCHITECTURE.md` and `docs/ROADMAP.md`.
The validated mockup is `docs/maquette/index.html`: screens reproduce it.

## Rules

- One spec = one branch `NNN-slug` from `staging` = one PR to `staging`. Never push to `staging` or `main`.
  CI must be green; never merge with `--admin`.
- A feature lives in `apps/android/src/main/kotlin/digital/kete/cadro/features/<name>/` and never imports another.
- `packages/domain` has no Android import. CameraX, Vosk, Media3 and Room stay in their package.
- Every change to a project is an `Edit` through `ProjectStore.edit`.
- Generic everywhere: no topic (cooking, sport…) outside `packages/domain/.../templates`.
- No visible text in code: `res/values/strings.xml` (English) and `res/values-fr/strings.xml` (French).
- Code, comments and commits in English; `docs/` and `specs/` in French. No `Co-Authored-By` line.
- The repository is public: no secret, no personal data, no internal strategy.

## Commands

```
./gradlew check                      # unit tests, lint, architecture
./gradlew :apps:android:assembleDebug
./gradlew :apps:android:connectedDebugAndroidTest   # needs an emulator
```

The voice models are not in the repository: `./gradlew voiceModels` downloads them and checks their hash.
