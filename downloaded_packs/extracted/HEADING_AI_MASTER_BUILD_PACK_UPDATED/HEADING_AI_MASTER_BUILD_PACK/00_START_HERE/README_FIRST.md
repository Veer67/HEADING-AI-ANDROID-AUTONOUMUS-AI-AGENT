# HEADING AI — Master Google AI Studio Build Pack

Pack date: 11 November 2026  
Purpose: guide Google AI Studio through a source-preserving audit and staged implementation of HEADING AI / JARVIS.

## What is included
- The 10 Nov Google AI Studio starter pack.
- Latest 8 Nov HEADING UI research ZIP and Kotlin/HTML research ZIP.
- HEADING UI skills pack (Compose, HTML UI, WebView bridge, UI quality, AI Studio workflow).
- HEADING Milestone 2 audit/source ZIP.
- AURA Android 1.0.582 archive, clearly marked reference-only and AGPL-3.0.
- Two inspected HEADING UI image references.
- Updated product architecture, online/offline feature specifications, memory synchronization, device intelligence, UI analysis, prompts, testing and upload instructions.

## Recommended Google AI Studio upload order
1. Create/open the existing HEADING project in Google AI Studio Build mode.
2. Upload `07_REFERENCE_ARCHIVES/HEADING-AI-milestone-2-audit.zip` as the existing project source to audit. Do not start from a blank project.
3. Upload `00_START_HERE/AI_STUDIO_PROJECT_RULES.md` and `01_MASTER_PLAN/MASTER_BUILD_PLAN.md`.
4. Upload the relevant documents from `03_ARCHITECTURE/` and `04_FEATURE_SPECS/`.
5. Upload the two PNGs from `08_UI_IMAGES/` as visual references (attach the actual images, not only their filenames).
6. Upload `05_UI_UX/UI_REFERENCE_ANALYSIS.md` and the selected UI skills archive. If the environment cannot inspect nested ZIP files, extract the relevant `SKILL.md` files and upload them individually.
7. Send `02_PROMPTS/01_AUDIT_ONLY_PROMPT.md`. Require an audit report before authorizing edits.
8. Review the audit and approve a file-by-file implementation plan. Then use prompts 02 onward one milestone at a time.

## Do not upload everything blindly
The milestone audit ZIP is the project under audit. The AURA ZIP is not HEADING source and must never be merged into the HEADING project. The starter/research/UI skills archives are guidance. If Google AI Studio has upload or context limits, upload only the source project, master rules, current milestone docs and UI images first; add the rest as needed.

## Critical constraints
- Preserve existing working HEADING code and its license notices.
- HEADING AI and JARVIS share core capabilities but keep separate app IDs, package namespaces, icons and brand assets.
- Primary visual navigation: Home, Chat, Settings. Agent, Device, Memory, Model and Security are secondary modules reachable from Home/Settings.
- Remove Remote Desktop from the new product navigation/scope. Do not add a remote desktop feature. Do not destructively delete old code during audit; report legacy code and ask before removal.
- Termux is not a dependency for offline inference. The optional diagnostic bridge in the old audit is not required by this plan.
- Online memory must be persisted to local storage and immediately available to offline models after successful local commit. Offline-created memory changes sync back when online.
- Never claim a feature is supported until API limits, implementation and tests are verified.

## Device baseline
Target reference device: Samsung Galaxy M14 5G, SM-M146B, Android 15, ARM64, 6 GB RAM, 128 GB storage. Treat this as a target test profile, not proof that every model or sensor is supported. Measure actual device capability at runtime.

## Files to read first
- `AI_STUDIO_PROJECT_RULES.md`
- `../01_MASTER_PLAN/MASTER_BUILD_PLAN.md`
- `../02_PROMPTS/01_AUDIT_ONLY_PROMPT.md`
- `../03_ARCHITECTURE/TARGET_ARCHITECTURE.md`
- `../04_FEATURE_SPECS/UNIFIED_MEMORY_SPEC.md`
- `../05_UI_UX/UI_REFERENCE_ANALYSIS.md`
