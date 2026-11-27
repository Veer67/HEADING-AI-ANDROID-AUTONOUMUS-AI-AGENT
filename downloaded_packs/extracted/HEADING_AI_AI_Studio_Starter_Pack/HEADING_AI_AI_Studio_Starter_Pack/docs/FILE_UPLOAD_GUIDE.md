# What to Upload to Google AI Studio

## Upload separately: actual project
Include:
- `settings.gradle` / `settings.gradle.kts`
- Root and module `build.gradle` / `.kts`
- `gradle/libs.versions.toml` if present
- `gradlew`, `gradlew.bat`, `gradle/wrapper/` if required
- `app/src/main/` including Kotlin, resources and AndroidManifest
- Other source modules used by the app
- Tests and relevant README/build instructions

## Upload from this starter pack
- `SYSTEM_INSTRUCTIONS.md`
- All `docs/*.md`
- The relevant prompt from `prompts/`

## Exclude unless specifically needed and sanitized
- API keys, `.env`, local secrets, signing keys/keystores, passwords, tokens.
- Personal user databases, real recordings, screen captures or private documents.
- Build caches and generated outputs.
- Machine-specific paths and unrelated large folders.

## If the project is too large
Provide the project tree and upload modules in batches. Tell AI Studio which files are missing. It must not claim a complete audit while source modules are absent.
