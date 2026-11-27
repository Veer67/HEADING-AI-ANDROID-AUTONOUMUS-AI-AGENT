# Prompt 01 — Read-only audit

You are working on the existing HEADING AI Android project supplied in the source archive. Read `AI_STUDIO_PROJECT_RULES.md` and `MASTER_BUILD_PLAN.md` first.

Perform a complete READ-ONLY audit. Do not edit, delete, rename, reformat or generate project files. Inspect the full source tree, Gradle configuration, manifest, Kotlin source, assets, dependencies, permissions, storage, network clients, Gemini Live integration, voice/audio, orb UI, navigation, task automation, memory, tests and license/provenance notices.

Report:
1. Project tree/module map.
2. Exact build baseline command/output and whether it succeeds.
3. Feature matrix with status: implemented, partial, placeholder, broken, unverified or proposed. Include file-path evidence.
4. Existing online Gemini Live flow and its limitations.
5. Existing conversation/task memory and persistence behavior.
6. Existing UI/screens/navigation and visual gap against the supplied images.
7. Permissions, exported components, services, network/security and data storage review.
8. Dependency versions, licenses and compatibility risks.
9. Legacy Remote Desktop code locations (report only; do not delete or add it to new scope).
10. AURA reference is separate AGPL-3.0 software. Do not copy its code/assets into HEADING. Review its behavior/architecture only and record licensing boundaries.
11. Risks, missing source files and questions.
12. Proposed M0–M13 plan mapped to actual existing files.

Do not claim tests/builds were run unless you actually ran them. If the supplied archive is incomplete or cannot be built, state exactly what is missing. Stop after the audit and wait for the owner's approval.
