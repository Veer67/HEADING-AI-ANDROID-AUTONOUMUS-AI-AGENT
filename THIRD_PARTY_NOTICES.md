# Third-Party Notices & Clean-Room License Boundaries

## 1. Upstream Project Source License (`TAMCL v1.0`)
- Original upstream baseline documented in `SOURCE_ORIGIN.md` and `LICENSE`:
  - **Repository:** `https://github.com/techgptx/Playlist` (`v1.0.0`, `Part 6`)
  - **License:** TECH GPTx SOURCE CODE & CONTENT CREATOR LICENSE (`TAMCL v1.0`)
  - Attribution and source origin notices (`LICENSE`, `SOURCE_ORIGIN.md`, and App Information notices) remain intact in this codebase as required by TAMCL v1.0 Section 2.
- All UI components, icons, dark-navy / cyan theme (`HeadingTheme`), neural reactor Canvas orb (`HeadingOrb`), safety engine (`SafetyPolicyEngine`), and independent modules built for **HEADING AI** (Veer Prajapati) are cleanly separated and never impersonate or copy another brand's assets.

## 2. Reference Research License Boundary (`AURA`)
- `downloaded_packs/extracted/aura-android-use-1.0.582/` is distributed under **GNU Affero General Public License v3.0 (AGPL-3.0)** with a Section 7 `LICENSE-EXCEPTION.md` covering Google Play services / Firebase / ML Kit.
- **Strict Compliance Rule Enforced:** Zero source files, XML layouts, drawables, or code structures from `aura-android-use-1.0.582` were copied or linked into HEADING AI (`app/`). `MCP_REFERENCE_BEHAVIOUR_MAP.md` and `SafetyPolicyEngine` are clean-room independent implementations written from public MCP JSON-RPC 2.0 protocol concepts.
- If the project owner ever considers incorporating AGPL-3.0 components, qualified legal counsel must review distribution and copyleft obligations first.

## 3. Bundled & Declared Android Dependencies
| Library | Coordinate / Version | License |
|---|---|---|
| AndroidX Core, AppCompat, Material 3, Compose, Lifecycle, Activity | `androidx.*` | Apache-2.0 |
| AndroidX Room | `androidx.room:*:2.6.1` | Apache-2.0 |
| AndroidX Security Crypto | `androidx.security:security-crypto:1.1.0-alpha06` | Apache-2.0 |
| OkHttp | `com.squareup.okhttp3:okhttp:4.12.0` | Apache-2.0 |
| Gson | `com.google.code.gson:gson:2.10.1` | Apache-2.0 |
| Vosk Android & JNA | `com.alphacephei:vosk-android:0.3.75`, `net.java.dev.jna:5.13.0` | Apache-2.0 / LGPL-2.1 or Apache-2.0 |
| Google ML Kit Text Recognition | `com.google.mlkit:text-recognition:16.0.1` | Apache-2.0 |
| Kotlin Coroutines & Standard Library | `1.8.1` | Apache-2.0 |
| JUnit 4 & Robolectric (Test-only) | `junit:4.13.2`, `robolectric:4.14.1` | EPL-1.0 / MIT |

## 4. Inspected Design Systems, Orb Reference & Desktop MCP SDKs
| Resource | Origin / Repository | License | Usage Boundary |
|---|---|---|---|
| **UI/UX Pro Max** | `https://github.com/nextlevelbuilder/ui-ux-pro-max-skill` | MIT | Inspected 3-layer CSS token architecture; adapted cleanly to HEADING HTML/CSS variables |
| **ui-android (`ui-design-skills`)** | `https://github.com/rshzrh/ui-design-skills` | MIT | Inspected M3 token, spacing, and ban-pattern rules; documented in `DESIGN_RULES.md` |
| **Thinking Orbs** | `https://github.com/Schoolees/thinking-orbs` (adapted from Jakub Antalik) | MIT | Studied 9 cognitive orb Canvas states (`idle`, `connecting`, `listening`, `searching`, `solving`, `composing`, `responding`, `shaping`, `working`); independent HEADING Canvas 2D & Compose implementations authored |
| **Android Skills & Compose Samples** | `https://github.com/android/skills`, `android/compose-samples` | Apache-2.0 | Inspected official Adaptive, Performance, Edge-to-Edge, Testing, and LiteRT-LM guidance |
| **Model Context Protocol TypeScript SDK** | `https://github.com/modelcontextprotocol/typescript-sdk` | MIT | Used in `@heading-ai/desktop-mcp` standalone desktop server package |

