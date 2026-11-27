# HEADING AI — Deep Research & Engineering Resource Pack

**Research cut-off:** 13 November 2026  
**Purpose:** technical research for HEADING AI's online/offline conversation and task execution, Android WebView UI, installable Ubuntu/Linux and Windows Desktop Agent, browser automation, screen observation, cursor/input control, MCP, local memory, files, scheduling and safety architecture.

## What this pack is — and is not

This is a source-linked engineering research report and planning resource. It is not an implementation, security certification, or evidence that HEADING already has the described capabilities. Repository summaries distinguish public project claims from source files inspected. Evaluation cases in the appendices are **proposed acceptance tests**, not completed tests or measured benchmark results.

The requested 4–5 MB refers to **total extracted text content**. ZIP compression makes the archive smaller; it does not remove content. The appendices contain structured, differentiated candidate workflows and evaluation cases rather than repeated filler.

## Read in this order

1. `01_EXECUTIVE_ARCHITECTURE.md` — recommended HEADING architecture.
2. `02_AURA_SOURCE_ANALYSIS.md` — source-informed study of Aura's desktop architecture.
3. `03_ONLINE_TASK_EXECUTION.md` and `04_OFFLINE_TASK_EXECUTION.md` — online/offline execution.
4. `05_DESKTOP_AGENT_UBUNTU_WINDOWS.md`, `06_SCREEN_CURSOR_CONTROL.md`, `07_BROWSER_AUTOMATION.md` — desktop and computer-use.
5. `08_MCP_AND_SKILLS.md`, `09_ANDROID_WEBVIEW_BRIDGE.md`, `10_LOCAL_MODELS_HARDWARE.md` — integrations and device constraints.
6. `11_SECURITY_AND_PRIVACY.md` — trust, permissions, prompt injection and audit.
7. `12_HTML_CSS_JS_UI_SKILLS.md`, `13_UI_PAGE_MAP.md` — interface research.
8. `14_COMPATIBILITY_MATRIX.md`, `15_ROADMAP.md` — feasibility and phased implementation.
9. `16_SOURCE_URL_INDEX.md` — source URLs.
10. `17_GOOGLE_AI_STUDIO_MASTER_PROMPT.txt` — paste after uploading ZIP and existing project resources.
11. `appendices/` — evaluation cases, workflows, capability catalog and schemas.

## Critical decisions for HEADING

- **Frontend:** HTML5 + CSS3 + Vanilla JavaScript. Do not use Jetpack Compose to render screens. Kotlin may still be used strictly as backend/platform glue for WebView hosting, permissions, secure storage, inference and Android APIs.
- **Desktop control:** build a separately installable HEADING Desktop Agent for Ubuntu/Linux and Windows. Android WebView cannot directly inspect or control arbitrary desktop applications.
- **Execution:** one tool orchestration interface, multiple targets: Android-local, desktop-local, LAN-paired desktop and optional cloud services.
- **Offline:** local model + local tool registry + local data + persistent task queue. Do not silently send a failed local task to cloud.
- **Interaction hierarchy:** app/API integration → OS accessibility API → browser DOM/accessibility via Playwright → consented screenshot and pointer fallback.
- **Security:** deterministic code outside the model validates every consequential tool call. Use scoped permissions, risk tiers, per-action confirmations, deny rules, session indicators, Stop and audit.
- **Truthfulness:** report completion only when an independent postcondition or state read verifies it.
- **Third-party code:** research architecture and interfaces; do not copy protected implementations, branding or assets. Respect licenses.

## Licensing warning

AIOPE's inspected LICENSE states Business Source License 1.1 and explicitly prohibits modification, distribution, sublicensing and derivative works until its stated change date (2030-04-10), when it changes to Apache-2.0. Use AIOPE as conceptual research only; do not copy or adapt its code before that date unless separately licensed. Aura states MIT; preserve notices and independently implement HEADING. Re-check licenses before any reuse.

## Hardware reality

The Android device context previously supplied for HEADING is a Galaxy M14 5G with 6 GB RAM. Treat that as a design constraint, not a benchmark. A compact quantized model may support simple offline chat or narrowly scoped tool tasks after measurement. Complex desktop computer-use tasks with screenshots, long context and many tools should be delegated to a paired desktop with more memory. Do not assume model text ability implies reliable tool execution.

## Using this pack with Google AI Studio

Upload this ZIP and the existing HEADING source ZIPs/reference images. Paste `17_GOOGLE_AI_STUDIO_MASTER_PROMPT.txt`. Ask the model to inventory the actual archives, read the research pack, inspect the current source tree and produce a source-grounded gap report **before changing code or creating UI**. Do not ask it to pretend it accessed a Drive link; files must actually be attached or accessible through an authorized connector.
