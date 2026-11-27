# 19 — Research Limitations and Decision Log

## What was checked

- Aura repository, metadata, README, package manifest, Python agent manifest, architecture overview, security threat model, key ADRs and selected tool/harness source files were inspected through GitHub interfaces.
- Playwright and Browser Use project READMEs were reviewed for advertised integrations and local/cloud distinctions.
- AIOPE README and LICENSE were reviewed; BSL 1.1 restrictions are recorded.
- Official Android, LiteRT-LM, Windows UI Automation, XDG Portal, MCP and OWASP resource URLs were identified and included in source index.
- Frontend skill/repository sources were identified; exact individual skills/licenses should be rechecked before distribution/reuse.

## What was not fully verified

- Every file in every repository was not exhaustively read. This is a targeted architecture study, not a line-by-line audit of Aura, Playwright, Browser Use, AIOPE or skill libraries.
- Aura's published testing/benchmark claims were not independently rerun.
- No installer/APK was downloaded or executed here.
- No Android phone, Ubuntu machine or Windows desktop was connected for runtime testing.
- No performance benchmark was run on the Galaxy M14; device recommendations are not measured performance claims.
- No provider API keys were tested.
- HEADING source code was not attached in this request, so current integration points must be established by Google AI Studio after upload.

## Decision log

| Decision | Recommendation | Reason |
|---|---|---|
| Frontend | HTML/CSS/Vanilla JS | User requirement and WebView compatibility |
| Android visual toolkit | No Jetpack Compose UI | User explicitly dislikes Compose UI |
| Android backend | Kotlin bridge allowed for OS/runtime | Web UI cannot securely call all Android platform APIs |
| Desktop control | Separate installable Linux/Windows agent | Control must execute on target OS |
| Remote transport | TLS-authenticated structured RPC | Local stdio and remote pairing are different trust models |
| Browser | Playwright first | Reliable DOM/accessibility interaction |
| Desktop semantics | AT-SPI Linux, UIA Windows | Semantic controls before coordinates |
| Screen control | Consent/portal/API + visible Stop | OS privacy boundary |
| Local inference | LiteRT-LM candidate Android; Ollama/llama.cpp desktop | Hardware-appropriate routes |
| Local state | SQLite + scoped workspace | Durable and auditable tasks |
| MCP | Official current spec/SDK plus HEADING policy | MCP isn't an authorization layer |
| Verification | Independent postcondition checks | Prevent false success claims |
| Safety | Deterministic T0–T3 policy | Model is not the permission authority |

## Questions Google AI Studio must answer from the actual project

1. Existing package/module structure and entry point?
2. Which current features work, partially work, are broken or only planned?
3. Is current UI WebView or native screens?
4. Can project build/tests run, and what exact output?
5. How are provider credentials stored?
6. Is a local inference adapter present?
7. What are current voice/STT/TTS providers and fallbacks?
8. Does anything depend on Termux or VNC?
9. What is target SDK/permission manifest?
10. Which desktop OS/distributions are first-release targets?
11. Is LAN-only pairing sufficient for first desktop proof of concept?
12. Which ZIPs/images/Drive resources are actually accessible?

Answer from supplied source evidence, not guesses.
