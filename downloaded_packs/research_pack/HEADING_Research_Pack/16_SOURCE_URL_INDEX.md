# 16 — Research Source Index (Direct URLs)

**Reviewed:** 13 November 2026. Re-check the current branch, release, docs and license before implementation. A GitHub URL using `main` or `master` moves over time; pin a commit SHA/release in the project's dependency inventory.

## A. Aura — desktop assistant architecture and implementation

| Source | URL | Why it matters |
|---|---|---|
| Aura repository | https://github.com/fischersase/aura | Main Windows/Linux desktop assistant; repo states MIT license |
| Aura README | https://raw.githubusercontent.com/fischersase/aura/main/README.md | Installers, local/cloud models, agent and permission model |
| Architecture overview | https://github.com/fischersase/aura/blob/main/docs/architecture/overview.md | Electron + Python sidecar + JSON-RPC + OS adapters |
| Threat model | https://github.com/fischersase/aura/blob/main/docs/security/threat-model.md | Prompt injection, MCP, data and supply-chain risks |
| Privacy | https://github.com/fischersase/aura/blob/main/docs/security/privacy.md | Local data and privacy design |
| Approval guard ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0003-approvals-in-the-harness.md | Tool-boundary risk and approvals |
| Perception hierarchy ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0005-perception-api-before-pixels.md | API → accessibility → browser DOM → pixel fallback |
| Local model ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0007-local-default-model.md | Desktop local model performance notes |
| Context management ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0004-context-within-a-task.md | Long-task context and compaction |
| Browser specialist ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0009-browser-specialist.md | Playwright MCP, profile isolation and risk tiers |
| AT-SPI ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0010-desktop-apps-via-at-spi.md | Linux semantic UI controls |
| GNOME Wayland ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0011-wayland-gnome-extension.md | Wayland window management and limits |
| Windows backend ADR | https://github.com/fischersase/aura/blob/main/docs/adr/0012-windows-backend.md | UI Automation, Win32, PowerShell, adapter separation |
| Package manifest | https://github.com/fischersase/aura/blob/main/package.json | Electron packaging/install targets |
| Python agent dependencies | https://github.com/fischersase/aura/blob/main/agent/pyproject.toml | Agent package/runtime details |
| Agent root | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/agents/root.py | Tool catalogue and specialists |
| Tier definitions | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/harness/tiers.py | T0–T3 metadata |
| Guard | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/harness/guard.py | Validation, approval, taint and plan guard |
| Policy engine | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/policy/engine.py | Allow/ask/deny rules |
| Screen tool | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/tools/screen.py | Screenshot implementation |
| Pointer tool | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/tools/pointer.py | Pointer input and post-action image check |
| Browser tool | https://github.com/fischersase/aura/blob/main/agent/src/aura_agent/tools/browser.py | Browser integration |
| Desktop tools | https://github.com/fischersase/aura/tree/main/agent/src/aura_agent/tools | File, app, UI, shell and task APIs |
| Platform backends | https://github.com/fischersase/aura/tree/main/agent/src/aura_agent/platform | Linux/Windows implementations |

## B. Android agent example — licensing is restrictive

| Source | URL | Why it matters |
|---|---|---|
| AIOPE repository | https://github.com/XNet-NGO/aiope | Android on-device agent, tools, browser, RAG and MCP; conceptual reference only |
| AIOPE README | https://github.com/XNet-NGO/aiope/blob/main/README.md | Feature and architecture claims |
| AIOPE license | https://github.com/XNet-NGO/aiope/blob/main/LICENSE | BSL 1.1 restrictions; do not create derivative work before change date without separate permission |
| AIOPE manual | https://github.com/XNet-NGO/aiope/tree/main/docs/manual | Further feature docs; inspect individual pages |

## C. Local inference and agent runtimes

| Source | URL | Why it matters |
|---|---|---|
| LiteRT-LM | https://developers.google.com/edge/litert-lm | On-device LLM inference and tool functions |
| LiteRT-LM Android | https://developers.google.com/edge/litert-lm/android | Android runtime integration |
| LiteRT overview | https://developers.google.com/edge/litert/overview | Supported runtime context |
| Google ADK Kotlin | https://github.com/google/adk-kotlin | Android agent framework research; backend only for HEADING UI |
| Ollama | https://ollama.com/ | Desktop local model runner |
| Ollama tool support | https://ollama.com/blog/tool-support | Tool/function calling |
| Ollama API docs | https://github.com/ollama/ollama/blob/main/docs/api.md | Local inference API |
| llama.cpp | https://github.com/ggml-org/llama.cpp | GGUF inference and quantization |
| llama.cpp server | https://github.com/ggml-org/llama.cpp/tree/master/tools/server | Local server reference |
| Open Interpreter | https://github.com/openinterpreter/openinterpreter | Local computer/shell agent research; audit safety defaults |
| Open Interpreter terminal docs | https://www.openinterpreter.com/docs/terminal | Terminal execution and approvals context |
| LangGraph persistence | https://docs.langchain.com/oss/python/langgraph/persistence | Durable checkpoints and state persistence |
| Gemma 4 model info | https://gemma.ai/models/gemma-4/ | Model memory estimates; validate device fit |

## D. Browser and website automation

| Source | URL | Why it matters |
|---|---|---|
| Browser Use | https://github.com/browser-use/browser-use | Model-driven browser agent |
| Browser Use docs | https://docs.browser-use.com | Local/cloud setup and configuration caveats |
| Playwright | https://github.com/microsoft/playwright | Browser automation API |
| Playwright docs | https://playwright.dev | Locators, contexts, tracing and APIs |
| Playwright MCP | https://github.com/microsoft/playwright-mcp | MCP-based browser tools |
| Playwright CLI | https://github.com/microsoft/playwright-cli | Agent-oriented browser CLI/preview |
| Chrome DevTools Protocol | https://chromedevtools.github.io/devtools-protocol/ | Browser instrumentation/control protocol |

## E. Desktop OS automation and screen capture

| Source | URL | Why it matters |
|---|---|---|
| Linux AT-SPI docs | https://gnome.pages.gitlab.gnome.org/at-spi2-core/ | Accessible UI tree and actions |
| AT-SPI source | https://gitlab.gnome.org/GNOME/at-spi2-core | API and implementation |
| XDG RemoteDesktop portal | https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.RemoteDesktop.html | Consent-based screen/input session on supported desktops |
| XDG ScreenCast portal | https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.ScreenCast.html | Display selection and PipeWire stream |
| Windows UI Automation overview | https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-uiautomationoverview | Windows semantic automation |
| Windows UIA clients | https://learn.microsoft.com/en-us/windows/win32/winauto/uiauto-clientsoverview | Client APIs and interaction patterns |
| RustDesk | https://github.com/rustdesk/rustdesk | Optional remote desktop transport/viewer |
| RustDesk docs | https://rustdesk.com/docs/ | Self-host/connection guide |
| RustDesk server | https://github.com/rustdesk/rustdesk-server | Optional relay/rendezvous service |
| noVNC | https://github.com/novnc/novnc | HTML5 VNC viewer; not semantic AI control |
| websockify | https://github.com/novnc/websockify | WebSocket-to-TCP bridge for VNC |
| MeshCentral | https://github.com/Ylianst/MeshCentral | Remote device management reference |
| MeshCentral docs | https://docs.meshcentral.com/meshcentral/ | Desktop/terminal/file management |
| TigerVNC | https://github.com/TigerVNC/tigervnc | VNC reference implementation |

## F. MCP and security

| Source | URL | Why it matters |
|---|---|---|
| MCP docs | https://modelcontextprotocol.io/ | Official concepts and current docs |
| MCP specification | https://modelcontextprotocol.io/specification/ | Current protocol details; verify version |
| MCP GitHub | https://github.com/modelcontextprotocol/modelcontextprotocol | Spec, schema and docs source |
| MCP SDK organisation | https://github.com/modelcontextprotocol | Official SDKs |
| OWASP MCP Security Cheat Sheet | https://cheatsheetseries.owasp.org/cheatsheets/MCP_Security_Cheat_Sheet.html | MCP threat catalogue and mitigations |
| Playwright MCP | https://github.com/microsoft/playwright-mcp | Browser/MCP example |
| GitHub MCP server | https://github.com/github/github-mcp-server | API integration server |
| MCP registry | https://registry.modelcontextprotocol.io/ | Server discovery; verify publisher and status |

## G. Android/WebView/permissions

| Source | URL | Why it matters |
|---|---|---|
| Android WebView | https://developer.android.com/develop/ui/views/layout/webapps/webview | WebView integration and security |
| WebViewAssetLoader | https://developer.android.com/reference/androidx/webkit/WebViewAssetLoader | Local assets at controlled origin |
| MediaProjection | https://developer.android.com/media/grow/media-projection | User-consented screen capture |
| Foreground service types | https://developer.android.com/develop/background-work/services/fgs/service-types | Ongoing-work restrictions |
| WorkManager | https://developer.android.com/topic/libraries/architecture/workmanager | Persistent deferrable work |
| AccessibilityService | https://developer.android.com/reference/android/accessibilityservice/AccessibilityService | Accessibility API and lifecycle |
| Play accessibility policy | https://support.google.com/googleplay/android-developer/answer/10964491 | Disclosure and distribution policy |
| Android Keystore | https://developer.android.com/privacy-and-security/keystore | Protected cryptographic keys |
| Storage Access Framework | https://developer.android.com/guide/topics/providers/document-provider | User-selected file/folder access |

## H. Frontend/UI skill resources

| Source | URL | Why it matters |
|---|---|---|
| MDN HTML | https://developer.mozilla.org/en-US/docs/Web/HTML | Semantic markup |
| MDN CSS | https://developer.mozilla.org/en-US/docs/Web/CSS | Responsive styling/layout |
| MDN JavaScript | https://developer.mozilla.org/en-US/docs/Web/JavaScript | Vanilla JS reference |
| SvaraNova Skills | https://github.com/SvaraNova/skills | Frontend UI, motion, tokens, accessibility |
| Vercel frontend-design skill | https://github.com/vercel-labs/open-agents/blob/main/.agents/skills/frontend-design/SKILL.md | Product-quality UI design practice |
| DevSnips | https://github.com/sarthakbystander/DevSnips | Snippets including Vanilla JS; inspect license/files |
| Superbyte UI | https://github.com/superbyte23/superbyte-ui | HTML/CSS/Vanilla JS admin interface |
| Gentelella | https://github.com/ColorlibHQ/gentelella | Dashboard patterns |
| AdminLTE | https://github.com/ColorlibHQ/AdminLTE | Admin dashboard patterns |
| Skill Kit | https://github.com/Youmair/skill-kit | Palette/typography/design pattern skills; per-skill license matters |
| WCAG 2.2 | https://www.w3.org/TR/WCAG22/ | Accessibility success criteria |

## I. Source interpretation

1. GitHub README claims are not independent validation. Confirm implementation and run tests before adopting features.
2. A repository may change branch, license or APIs. Pin exact commit/release before building.
3. Prefer official vendor docs for OS permissions and API behaviour.
4. Treat skill libraries as references; check per-file license and linked assets.
5. Do not bundle a third-party repo's entire source into HEADING without license review.
