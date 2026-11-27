---
name: heading-aistudio-workflow
description: Use Google AI Studio Build mode to develop HEADING in small, verifiable stages.
---

# HEADING Google AI Studio Workflow Skill

## Choose the correct build target
- For native Android, select Android in Build mode. Expect Kotlin + Jetpack Compose and the documented Android project constraints.
- For a standalone web app, select the web-app option. Do not confuse the web app's React/Node runtime with a native Android app.
- For a hybrid Android WebView app, explicitly request an Android Kotlin host plus bundled HTML/CSS/JS assets and a secure native bridge. Verify the generated project actually includes these pieces.

## Project constraints to respect
- Current documented Android Build mode supports a single-activity, single-module, Jetpack Compose Android project.
- Java/XML UI and C/C++ NDK code are not supported by the Android generator.
- Do not assume server-side runtime features exist in a native Android target.
- Large local AI models must be stored outside the APK and managed as optional downloads, not bundled in `assets`.
- Before adding a dependency, verify it supports the existing Kotlin, AGP, compile SDK and min SDK versions.

## Prompting workflow
1. Ask the agent to inspect the project and report its file tree, package, Gradle/Kotlin/Compose versions and current screen architecture.
2. Ask for a short plan and exact file list before a large change.
3. Work one vertical slice at a time: theme → navigation shell → one screen → reusable components → state wiring → tests.
4. For hybrid UI, first build a WebView shell that loads local bundled assets offline. Then add one harmless bridge operation. Only then add real native capabilities.
5. For each change, request minimal diffs and preservation of unrelated behavior.
6. Ask the agent to run the available build/tests. If it cannot run them, require an explicit “not run” status.
7. Export/download a ZIP checkpoint after each stable milestone.

## Mandatory reporting
- Exact files read, added, modified and removed.
- Dependencies changed and why.
- Actual build/test commands and outcomes.
- Screens or states inspected.
- Known limitations and TODOs.
- No fake “working”, “tested”, “production-ready” or “fully offline” claims.

## Originality and provenance
- Do not cosmetically disguise inherited or third-party code.
- Preserve license/attribution obligations.
- For new UI components, write original implementation and document the use of external libraries/assets.
