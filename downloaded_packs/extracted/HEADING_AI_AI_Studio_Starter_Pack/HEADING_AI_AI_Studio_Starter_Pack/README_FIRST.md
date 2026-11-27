# HEADING AI / JARVIS — Google AI Studio Starter Pack

**Package type:** Product specification, research roadmap, UI skill guide, security requirements, and AI Studio handoff instructions.  
**Not included:** Your existing Android source code, API keys, signing keys, private certificates, or a compiled APK.

## What this pack is for
Give this pack to Google AI Studio alongside the **actual existing Android project source**. It explains the intended product and sets strict rules so the AI audits first, preserves working features, researches before choosing dependencies, and implements one verified milestone at a time.

## Start here
1. Read `SYSTEM_INSTRUCTIONS.md`.
2. Upload the complete existing Android project (source ZIP or supported project files) separately.
3. Upload the files in `docs/` and `templates/`.
4. Give AI Studio `prompts/01_AUDIT_ONLY.md`.
5. Review its audit. Do not authorize implementation until you approve the architecture.
6. Continue with prompts 02–06 in order.

## Important truth
This is a **starter specification**, not a legal certification or proof that any feature works. AI Studio must verify current API support, Android version restrictions, provider terms, pricing, licensing, and build compatibility. Never claim a feature is implemented until it compiles and passes a documented test.

## Suggested upload set
- Existing project ZIP: `app/`, Gradle wrapper/configuration, Kotlin source, resources, manifest, tests, and required local modules.
- All files in `docs/`.
- `SYSTEM_INSTRUCTIONS.md`.
- Prompts in `prompts/` as needed.

## Never upload
- API keys, passwords, access tokens, signing keystores, private keys, production user data, real voice samples without explicit consent, private screen recordings, or personal documents.
- `local.properties` if it contains machine-specific paths or secrets.
- `.gradle/`, build outputs, caches, `.idea/` unless needed for a specific diagnosis, or giant generated folders.
- `google-services.json` or provider configuration containing sensitive project credentials unless the project owner has checked what it contains and explicitly intends to share it.

## Product naming
HEADING AI and JARVIS share the same core product architecture and feature capabilities. Their app names, package IDs, application IDs, icons, and branding assets are separate variants. Never silently merge their identifiers or overwrite one app's branding with the other's.
