# Reference Archive Notes

## HEADING starter pack (10 Nov 2026)
Use as the baseline product specification, security/privacy checklist, telemetry notes, API matrix, test plan and original prompt sequence. It is guidance, not proof of implementation.

## HEADING UI research (8 Nov 2026)
Use `HEADING_UI_TEMPLATE_RESEARCH_PLAN.md` and `.agents/skills/heading-reference-ui/SKILL.md` as the current UI research baseline. It explicitly prefers Kotlin Compose and optional plain HTML/CSS/JS. It excludes React/TSX/JSX/Next/Vue/Angular from the Android implementation.

## HEADING Kotlin/HTML UI research (8 Nov 2026)
Supplementary research and skill instructions. Do not treat external template links as vetted dependencies without checking current source, version and license.

## HEADING UI skills (7 Nov 2026)
Contains Compose UI, WebView bridge, HTML UI, UI quality and AI Studio workflow skills. Use relevant skills, not all at once. A WebView bridge must be minimal, allowlisted and unavailable to untrusted origins.

## HEADING Milestone 2 audit ZIP (8 Nov 2026)
This is the HEADING source archive to audit. Its README describes Gemini Live audio, orb assets and an older task automation V3 design. The archive's own notes say full Gradle build and real-device tests were not completed in that environment. Verify current state independently. It contains legacy Remote Desktop-related files; do not add Remote Desktop to the new scope, and do not delete legacy files during audit.

## AURA Android 1.0.582 — reference only
AURA is a separate project under AGPL-3.0 with a separate exception document and separate component licensing. Its own license terms and notices must be reviewed before any reuse. The HEADING provenance notes specify clean-room use: study public behavior/architecture only, do not copy AURA source/assets into HEADING. Keep this archive separate from the HEADING source upload. Do not instruct the AI to merge it into HEADING.

## UI images
The PNGs are visual references. They contain some garbled AI-generated microtext; use composition, palette and component ideas only. Recreate all text accurately and make controls functional.
