# 09 — Android HTML UI, WebView and Native Capability Bridge

## 1. Frontend requirement

All visual application UI should be HTML5 + CSS3 + Vanilla JavaScript. Do not use Jetpack Compose to render screens. Kotlin may be used for WebView hosting, permissions, OS APIs, secure storage, model runtime binding, services and IPC. That is platform glue, not UI framework.

## 2. WebView loading

Use AndroidX WebKit `WebViewAssetLoader` to serve packaged local assets under an origin such as `https://appassets.androidplatform.net/`. Avoid permissive `file://` access. Bundle fonts/icons/assets locally so core UI works offline. Do not load arbitrary remote websites in the same WebView instance that has privileged native bridge access.

Sources:
- https://developer.android.com/develop/ui/views/layout/webapps/webview
- https://developer.android.com/reference/androidx/webkit/WebViewAssetLoader

## 3. Native bridge security

A JavaScript bridge is privileged. `addJavascriptInterface` can expose methods to frames if configured carelessly. HEADING should:
- load only trusted local UI into the privileged WebView;
- validate origin/frame and message schema;
- expose typed methods, not reflection or generic shell execution;
- use capability IDs and scoped file handles, not arbitrary paths;
- never return raw keys/passwords to JavaScript;
- ask for screen/audio/files/notification permissions with clear explanation;
- validate arguments again on native side;
- avoid untrusted remote pages in privileged WebView;
- disable remote debugging in production;
- use request IDs, timeouts and cancellation for async bridge calls.

Possible calls: `getDeviceCapabilities`, `requestScreenCaptureSession`, `stopScreenCaptureSession`, `pickDocument`, `getModelStatus`, `startLocalTask`, `getTaskStatus`, `connectPairedDesktop`. Never expose `runCommand(commandString)` as a generic bridge.

## 4. Suggested assets structure

```text
app/src/main/assets/heading-ui/
  index.html
  pages/{home,chat,tasks,offline,models,agents,screen,browser,mcp,files,memory,settings}.html
  css/{tokens,reset,layout,components,responsive}.css
  js/{app,router,bridge,state-store,api-client}.js
  js/pages/*.js
  js/components/*.js
  assets/{icons,images,fonts}/
```

Use a predictable client-side router, shared components and design tokens. Handle Android keyboard/IME resize, safe areas, focus, scroll restore, accessibility labels, touch targets and back navigation.

## 5. Native APIs

- Storage Access Framework for user-selected docs/folders.
- WorkManager for deferrable persistent jobs.
- Foreground service only for eligible, user-visible ongoing work.
- MediaProjection for consent-based capture.
- Android Keystore for cryptographic keys.
- LiteRT-LM or another on-device inference runtime.
- On-device speech engine where available, Android TTS fallback.
- Notification APIs for user-visible task status.

Every capability is discoverable and permission-gated. Permission cards explain what is and is not enabled.

## 6. MediaProjection

Android docs describe user consent and foreground-service requirements. Android 14+ tightened session lifecycle requirements; follow current documentation and test on target API levels. Do not start capture secretly when app opens. User starts the session and sees Stop. Screen capture does not grant arbitrary input control.

Docs: https://developer.android.com/media/grow/media-projection

## 7. AccessibilityService

AccessibilityService is powerful and sensitive. Make purpose explicit, require user activation in Settings, scope events/actions narrowly and check current Play policy/disclosure requirements. Do not hide control or use accessibility deceptively. Prefer intents and app APIs when possible.

Docs:
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- https://support.google.com/googleplay/android-developer/answer/10964491

## 8. Performance and offline UI

Keep JS lightweight; lazy-load pages; use CSS containment; avoid large blur/continuous animations on a low-memory phone; don't store large screenshots as base64 in WebView state; stream in small chunks; keep long task runtime outside renderer so WebView reload does not kill it. Show model download size and memory estimate before download.
