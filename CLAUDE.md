# Atestar - project notes

Android app (Kotlin + Jetpack Compose) with Portuguese fuel prices. Base language: English;
then pt, es. Reply to the user in European Portuguese.

- Plan: `docs/design.md` (UI) and `docs/architecture.md` (layers, cache, "economical" formula).
  Implement only after the user approves the architecture.
- Data: DGEG API, sample in `docs/postos-sample.csv`. Show DGEG as source + last update date.
- No UI literals in code: string resources en/pt/es (a test checks keys match).
- Keep README.md and README.pt.md in sync.
- Environment (Windows): tools via Scoop (default location); `python3`, not `python`;
  never run freshly built executables from `%TEMP%` (Bitdefender).
- No `git init`, commit or push without explicit approval. Build outputs go to `builds/`.

- Build/test: set JAVA_HOME (scoop temurin21-jdk) and ANDROID_HOME (scoop android-clt), then `cd src; .\gradlew.bat :app:testDebugUnitTest`. Tests live in `tests/unit` (JVM) and `tests/android` (Room DAO, needs emulator: `.\gradlew.bat :app:connectedDebugAndroidTest`). compileSdk 37.2 (needed by current Compose).
