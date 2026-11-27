# HEADING AI — Pro UI Templates, Open-Jarvis References & Offline Stack

This catalog is a curated index. Use projects as visual/architectural references; do not copy code into HEADING unless the license and provenance have been reviewed and attribution obligations are preserved.

## 1) Kotlin / Jetpack Compose ready-made UI references

- Google Compose Samples: https://github.com/android/compose-samples
  - Jetchat: chat layout, message list, input composer, state patterns.
  - Jetsnack: custom design system, polished surfaces, custom layouts and animations.
  - Reply: adaptive navigation and Material 3 patterns.
  - Jetcaster: Room, storage and architecture examples.
- Material 3 for Compose: https://developer.android.com/develop/ui/compose/designsystems/material3
- Compose animation docs: https://developer.android.com/develop/ui/compose/animation
- Now in Android: https://github.com/android/nowinandroid
- Android UI catalog / samples: https://github.com/android/compose-samples

Recommended use in HEADING: build original Home, Chat and Settings screens using a shared Compose design system; borrow patterns, not branded layouts/assets.

## 2) HTML / CSS / JavaScript UI kits and templates

- daisyUI: https://daisyui.com/ — semantic Tailwind component classes, themes, chat/message components. Skill command shown by project: `npx skills add saadeghi/daisyui`.
- Tail-Kit: https://www.tailwind-kit.com/ — Tailwind components and templates; check each item's license before reuse.
- Square UI: https://github.com/zerostaticthemes/square-ui — shadcn/Tailwind dashboard and page layouts; React/Next-oriented, so adapt patterns rather than drop into a vanilla WebView unchanged.
- shadcn/ui templates: https://www.shadcn.io/template — full templates and smaller blocks; check each author's repository/license.
- MDN Learn Web Development: https://developer.mozilla.org/en-US/docs/Learn_web_development

Recommended use in HEADING: prefer lightweight local HTML/CSS/JS or a small component layer. Avoid CDN fonts, remote icon packs and runtime network dependencies so the WebView UI loads in airplane mode.

## 3) Open Jarvis — Android AI-agent reference

- Tokenarc Open Jarvis: https://github.com/tokenarc/open-jarvis
- Repository README: https://github.com/tokenarc/open-jarvis/blob/main/README.md

The README describes a Compose-based Android agent with accessibility-driven app interaction, OCR/screen vision, voice input/output, memory, local-model support, skills, MCP, screen-watch mode, scheduler and verification loop. The repository labels its license MIT. Treat feature status and RAM/performance figures as maintainer claims until independently built and tested on the target phone.

Use it to study high-level module boundaries and workflows. Do not copy its code into HEADING if the goal is independent implementation; keep it as a reference and record the review in project notes.

Important distinction: Stanford's OpenJarvis research framework is a separate project and is not the same Android app:
- https://open-jarvis.github.io/OpenJarvis/

## 4) Offline AI / local model runtime

- LiteRT-LM Android skill: https://developer.android.com/agents/skills/device-ai/litert/litert-lm/skill
- LiteRT-LM Android guide: https://ai.google.dev/edge/litert-lm/android
- LiteRT overview: https://developers.google.com/edge/litert/overview

Key implementation constraints: keep model weights outside the APK and download/manage them separately; initialize model engines off the main thread; serialize ownership of Engine/Conversation; pin a tested dependency version; benchmark CPU/GPU on the actual Samsung device. A text-only LLM is not automatically a vision model.

## 5) Offline voice

- sherpa-onnx repository: https://github.com/k2-fsa/sherpa-onnx
- Android examples: https://github.com/k2-fsa/sherpa-onnx/tree/master/android
- Android Kotlin API docs: https://k2-fsa.github.io/sherpa/onnx/android/index.html

Supports local ASR/STT, TTS, VAD and related speech features on Android/ARM64. Select Hindi/Hinglish-capable models and measure model size, latency and memory on the phone before committing.

## 6) Offline screen awareness and task execution

- MediaProjection: https://developer.android.com/reference/android/media/projection/MediaProjection
- MediaProjection guide: https://developer.android.com/media/grow/media-projection
- AccessibilityService: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- WebViewAssetLoader: https://developer.android.com/develop/ui/views/layout/webapps/load-local-content
- WebView messaging: https://developer.android.com/develop/ui/views/layout/webapps/native-api-access-jsbridge
- Room: https://developer.android.com/training/data-storage/room
- WorkManager: https://developer.android.com/develop/background-work/background-tasks/persistent

Design principle: use local MediaProjection frames and Accessibility UI-tree/events inside the same device; no Wi-Fi/hotspot/second device is needed for local screen awareness. Respect user consent, foreground-service requirements, secure-window restrictions and Android accessibility policies. Prefer explicit native APIs for actions where available; require confirmation for sensitive or irreversible actions and verify results.

## 7) Suggested Google AI Studio / coding-agent skill workflow

1. Add the relevant SKILL.md files from this pack to the project context or paste their instructions into the coding agent. Do not assume every agent automatically installs them.
2. Start with `compose-ui` for native screens or `html-ui` for the WebView chat surface.
3. Use `webview-bridge` only after the UI works independently.
4. Use the offline AI and offline voice resources in sections 4–5 as separate implementation milestones; keep model downloads outside the APK.
5. Use Open Jarvis in section 3 as a feature checklist only, not as a source-code donor.
6. Ask the agent to inspect the existing HEADING source first, produce a file-by-file plan, and wait for approval before editing.
7. Require actual build/test evidence; never accept invented status or performance numbers.

## License and provenance warning

A public GitHub repository is not automatically free of reuse obligations. Check the root LICENSE, bundled licenses, asset licenses and notices for every selected component/template. Keep a THIRD_PARTY_NOTICES.md and CODE_PROVENANCE.md. The existing HEADING source's own license/attribution obligations must also be preserved.
