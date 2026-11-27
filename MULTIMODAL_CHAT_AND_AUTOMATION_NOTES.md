# HEADING AI: multimodal chat and automation integration notes

## New file
- `app/src/main/assets/chat.html` is a separate, mobile-friendly Gemini chat page with multi-file selection, attachment chips, text/code/PDF/image/audio/video handling, conversation history in the current page, model selection, and user-provided API key configuration.

## Gemini attachment behavior
- The page sends text/code files as text parts and PDF/image/audio/video files as inline media parts to Gemini `generateContent`.
- Inline media is capped at 20 MB per file in this page. Larger uploads need a backend/Gemini Files API flow.
- Office documents, ZIPs and other arbitrary binary formats are not directly sent as raw inline media; convert them to supported formats first.
- API model availability, MIME support, quotas, file-size limits and region restrictions are controlled by Google and the API account.
- API key is stored in local browser storage. This is suitable only for local/private testing; a production app should use a secure backend or a short-lived key arrangement.

## Navigation / app integration
- Asset path: `file:///android_asset/chat.html` (or load via the app's existing WebView asset mechanism).
- The page is added as a new asset and does not rename the app, change package IDs, alter logos, or replace existing screens.
- To make it reachable from the native UI, wire a button/menu item to an Activity/WebView that loads the asset and implement Android WebView file selection if files should come from the native picker. This integration is not claimed complete by adding the asset alone.

## Website and Ubuntu automation safety
- General website automation should be domain-agnostic (not Base44-only) and use visible browser/UI actions, with per-site handling where necessary. It must not bypass login, CAPTCHA, access controls, or confirmation steps.
- Ubuntu control from Android needs a user-installed/authorized Termux integration or authenticated SSH connection. A web page cannot independently execute arbitrary Ubuntu shell commands. Keep command execution behind explicit user confirmation and an allowlist; never expose an unauthenticated shell endpoint.

## Verification status
- This note documents the new chat asset. It does not claim a successful Gradle build, native navigation integration, live Gemini API test, or Ubuntu connection test.
