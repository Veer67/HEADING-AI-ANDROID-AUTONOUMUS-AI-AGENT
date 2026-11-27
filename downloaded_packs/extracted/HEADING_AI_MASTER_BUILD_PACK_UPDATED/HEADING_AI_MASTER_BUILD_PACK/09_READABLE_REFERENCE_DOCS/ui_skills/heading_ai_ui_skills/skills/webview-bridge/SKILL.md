---
name: heading-webview-bridge
description: Safely embed HEADING's bundled HTML UI in Android WebView and connect it to Kotlin.
---

# HEADING WebView Bridge Skill

## Architecture
- Android owns permissions, screen capture, accessibility services, local model inference, storage, task execution and security decisions.
- HTML owns presentation and user interaction only.
- Use `WebViewAssetLoader` to load packaged assets through an HTTPS-like app asset origin (commonly `https://appassets.androidplatform.net/assets/...`).
- Do not use `file://` or `data:` as the main local-app origin when WebViewAssetLoader is available.

## Bridge
- Prefer AndroidX WebKit `WebViewCompat.addWebMessageListener` with a strict allowed-origin rule for the exact local asset origin.
- Register the listener before loading the page.
- Check `WebViewFeature.isFeatureSupported` and define a safe fallback if unavailable.
- Avoid `addJavascriptInterface` for privileged operations; it has weaker origin isolation and can expose an object to all frames.
- Define a versioned, allowlisted message protocol. Example operation names: `chat.send`, `chat.cancel`, `ui.getStatus`, `settings.openModelManager`.
- Validate message size, JSON schema, operation name and arguments. Reject unknown operations.
- Return structured success/error responses with request IDs. Never treat a UI message as authorization for sensitive actions.
- Native Kotlin must independently enforce permissions, approvals, state checks and safety policy.

## WebView hardening
- Disable file access and universal file access unless a narrowly justified feature requires otherwise.
- Disallow mixed content and unsafe external navigation.
- Keep the privileged app UI on its local origin. Open untrusted external URLs in a separate browser/custom tab, not in the privileged WebView.
- Do not expose shell, arbitrary file reads/writes, arbitrary intents or unrestricted accessibility actions to JavaScript.
- Sanitize all data crossing the bridge. Render model/user content as text by default.

## Lifecycle and performance
- Respect Activity/Compose lifecycle, pause/resume, memory pressure and WebView destruction.
- Avoid repeated WebView creation during recomposition; keep lifecycle ownership explicit.
- Keep message payloads small. For images/audio, use bounded binary transfer or native-side processing rather than Base64-encoding large frames into strings.
- Test bridge calls, invalid messages, iframe/navigation rejection, offline cold start and process recreation.

## Completion report
Document the exact local origin, allowed operations, permission boundaries, fallback behavior and tests actually run.
