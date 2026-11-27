# HEADING AI — Google AI Studio Starter Prompt

You are modifying the EXISTING HEADING AI Android project. Do not recreate the app from scratch.

## First response: inspect only
1. Read the supplied project files and identify the exact package/application ID, Kotlin version, AGP version, compile/min SDK, Compose BOM, Gradle setup, current navigation, theme, and existing screens.
2. Identify whether the current UI is native Compose, HTML/WebView, or a mixture.
3. Map the existing Home, Chat and Settings screens and reusable components.
4. Report the existing file tree and any build/configuration risks.
5. Do not edit files in this first pass. Do not claim to have built or tested anything.

## UI objective
Create a polished HEADING AI experience with a dark navy foundation, restrained neon-cyan accents, clean typography, consistent spacing, accessible controls, subtle motion and responsive layouts. Preserve existing brand identity and working features.

## Architecture decision
- Native Android responsibilities belong in Kotlin: app lifecycle, permissions, MediaProjection, AccessibilityService, local AI runtime, Room, provider routing and task execution.
- Visual presentation may use Jetpack Compose or bundled HTML/CSS/JavaScript in WebView, depending on the existing project architecture and the requested screen.
- If using HTML in Android, load local bundled assets through WebViewAssetLoader and use a narrowly scoped origin-allowlisted AndroidX WebMessageListener bridge. Do not expose privileged native functions directly to arbitrary JavaScript.
- Keep model files outside the APK and expose model download/manage controls in Settings.

## Required development method
- Apply the supplied Compose, HTML, WebView bridge, AI Studio workflow and UI quality SKILL.md files as project guidance.
- Work incrementally. First propose a plan and exact files to change. Wait for approval before substantial changes.
- Implement one screen or component at a time.
- Preserve existing navigation, data, integrations and behavior unless explicitly asked to change them.
- Avoid unnecessary dependency upgrades. Check compatibility with the current project versions before adding libraries.
- Use reusable components and centralized design tokens. Avoid giant source files and duplicated styles.
- Do not include mock controls that look functional but do nothing. Label unfinished functionality clearly.

## Verification requirements
After each milestone, report:
- Files inspected, added, modified and removed.
- Actual build or test commands executed and their results.
- UI states checked, including loading, empty, error, offline and permission-denied states.
- Known limitations and work not yet tested.

Never claim a build, test, installation, screen capture or physical-device test succeeded unless it actually ran and produced evidence.
