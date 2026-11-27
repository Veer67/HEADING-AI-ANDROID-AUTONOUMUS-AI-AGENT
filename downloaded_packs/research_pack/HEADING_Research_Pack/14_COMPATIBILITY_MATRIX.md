# 14 — Compatibility and Feasibility Matrix

Legend: `Yes*` means possible with prerequisites, permissions and OS support. `Limited` means a constrained scenario. `No` means not available there without another execution endpoint.

| Capability | Android WebView alone | Android + native bridge | Ubuntu agent | Windows agent | Fully offline? |
|---|---:|---:|---:|---:|---:|
| HTML chat UI | Yes | Yes | N/A | N/A | Yes |
| Local chat model | No | Yes* | Yes* | Yes* | Yes |
| Cloud chat model | No | Yes* | Yes* | Yes* | No |
| Local history | Limited | Yes | Yes | Yes | Yes |
| Local PDF/text RAG | No | Yes* | Yes* | Yes* | Yes |
| App-owned files | No | Yes | Yes | Yes | Yes |
| Arbitrary Android files | No | SAF scoped | N/A | N/A | Yes* |
| Android screen capture | No | MediaProjection consent | N/A | N/A | Yes* |
| Android global input | No | Limited/sensitive platform access | N/A | N/A | Limited |
| Ubuntu window discovery | No | No | Yes* | N/A | Yes |
| Linux semantic UI | No | No | AT-SPI* | N/A | Yes |
| Windows semantic UI | No | No | N/A | UIA* | Yes |
| Desktop screenshot | No | No | Portal/session permission | Capture/session permission | Yes* |
| Desktop mouse/keyboard | No | No | X11/portal | Supported input route | Yes* |
| Browser DOM automation | No | In-app WebView only | Playwright* | Playwright* | Local pages yes; live web no |
| Local MCP stdio | No | Backend possible | Yes | Yes | Yes* |
| Hosted MCP | No | Yes* | Yes* | Yes* | No |
| Desktop over LAN | No | Yes* | Agent endpoint | Agent endpoint | Public internet not required |
| Desktop over internet | No | Yes* | Agent + relay | Agent + relay | No |
| Install desktop agent | No | Guide/download | `.deb`/AppImage | Installer | Initial download needed |
| Scheduled phone work | No | WorkManager constraints | N/A | N/A | Yes* |
| Desktop background task | No | N/A | User-session service | User-session service | Yes* |

## Critical limits

- WebView UI cannot replace OS agent.
- Android inference depends on model format, accelerator, RAM and runtime.
- MediaProjection captures but does not grant arbitrary control.
- AccessibilityService requires transparent disclosure and platform-policy compliance.
- Wayland requires portal/session-aware approach; X11 assumptions do not transfer.
- Browser automation requires installed supported browser/runtime.
- LAN works without internet only if local network and both devices remain available.
- Live websites and hosted services are not offline capabilities.
