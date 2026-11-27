# HEADING AI — UI Skills Pack

A reusable set of agent instructions for improving the Kotlin/Jetpack Compose UI and HTML/CSS/JavaScript UI of HEADING AI, with a workflow suitable for Google AI Studio Build mode.

## How to use

1. Open the existing HEADING project in Google AI Studio Build mode and choose **Android** for the native Kotlin/Compose project.
2. Add the existing project/source and the relevant `SKILL.md` files as reference files if the current Build mode upload flow accepts them. Otherwise paste the relevant skill content into the prompt.
3. Ask for one scoped task at a time (for example: “Apply the Compose UI skill only to the Chat screen”).
4. Ask the agent to inspect the current project before editing, preserve existing behavior, and report exact files changed and test/build evidence.
5. Keep a backup/export of the source before each larger change.

These are project-specific instructions, not a guarantee that Google AI Studio treats these files as automatically installed agent skills. Google documents native Android Build mode as Kotlin + Jetpack Compose, currently constrained to single-activity, single-module projects and without NDK/C++ support. A WebView-based HTML interface can still be implemented in Android code, but should be requested explicitly and verified in the generated source.

## Skill files

- `skills/compose-ui/SKILL.md` — Kotlin + Jetpack Compose UI architecture, visual quality, previews, accessibility and performance.
- `skills/html-ui/SKILL.md` — mobile-first HTML/CSS/JS design, responsive layout, motion, performance and offline assets.
- `skills/webview-bridge/SKILL.md` — secure local HTML loading and Kotlin ↔ JavaScript messaging.
- `skills/aistudio-workflow/SKILL.md` — fast, controlled, incremental Google AI Studio workflow.
- `skills/ui-quality/SKILL.md` — UI acceptance criteria and regression checklist.

## Official learning/reference resources

### Google AI Studio
- Android Build mode: https://ai.google.dev/gemini-api/docs/aistudio-android
- Build mode overview: https://ai.google.dev/gemini-api/docs/aistudio-build-mode
- Google announcement for native Android Build mode: https://developer.android.com/blog/posts/build-native-android-apps-in-google-ai-studio

### Kotlin and Jetpack Compose
- Compose overview and learning path: https://developer.android.com/compose
- Compose documentation: https://developer.android.com/develop/ui/compose/documentation
- Material 3 in Compose: https://developer.android.com/develop/ui/compose/designsystems/material3
- Material Theme Builder: https://m3.material.io/theme-builder
- Compose layout basics: https://developer.android.com/develop/ui/compose/layouts/basics
- State hoisting: https://developer.android.com/develop/ui/compose/state-hoisting
- Compose animation quick guide: https://developer.android.com/develop/ui/compose/animation/quick-guide
- Compose performance: https://developer.android.com/develop/ui/compose/performance
- Compose semantics/accessibility: https://developer.android.com/develop/ui/compose/accessibility/semantics
- Compose previews: https://developer.android.com/develop/ui/compose/tooling/previews
- Compose samples: https://github.com/android/compose-samples
- Now in Android sample: https://github.com/android/nowinandroid
- Official Android agent skills: https://github.com/android/skills
- Android skills overview: https://developer.android.com/tools/agents/android-skills

### HTML, CSS and JavaScript
- MDN Learn Web Development: https://developer.mozilla.org/en-US/docs/Learn_web_development
- MDN CSS layout cookbook: https://developer.mozilla.org/en-US/docs/Web/CSS/Layout_cookbook
- MDN accessibility: https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Accessibility
- MDN CSS/JavaScript accessibility: https://developer.mozilla.org/en-US/docs/Learn_web_development/Core/Accessibility/CSS_and_JavaScript
- MDN web performance: https://developer.mozilla.org/en-US/docs/Learn_web_development/Extensions/Performance
- MDN PWA caching/offline: https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Caching

### Android WebView hybrid UI
- Load local in-app HTML: https://developer.android.com/develop/ui/views/layout/webapps/load-local-content
- Secure JavaScript/native bridge: https://developer.android.com/develop/ui/views/layout/webapps/native-api-access-jsbridge
- WebViewCompat API: https://developer.android.com/reference/androidx/webkit/WebViewCompat

## Recommended HEADING design direction

- Brand: dark navy base, restrained neon-cyan accents, readable text contrast.
- Keep navigation limited to Home, Chat and Settings unless the product scope explicitly changes.
- Make the orb a visual status indicator, not a distracting always-moving animation.
- Use one shared design-token system for colors, spacing, typography, radii and elevations.
- Prefer a native Compose UI for permission-heavy and system-integrated screens. Use HTML in WebView only where the flexibility is worth the extra bridge and testing complexity.
- Do not bundle large local AI models in the APK; store/download them separately through an explicit model manager.
