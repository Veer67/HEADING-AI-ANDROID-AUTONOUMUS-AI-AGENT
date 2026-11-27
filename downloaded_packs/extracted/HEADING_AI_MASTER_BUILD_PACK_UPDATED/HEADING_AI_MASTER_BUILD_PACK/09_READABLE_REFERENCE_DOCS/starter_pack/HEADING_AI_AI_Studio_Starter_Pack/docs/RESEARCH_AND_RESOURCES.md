# Research & Resource Guide

**Research status:** This is a source map and evaluation plan, not a claim that every URL/version has been freshly validated. AI Studio must verify current documentation, release status, pricing, terms and Android compatibility on the date of implementation.

## Official Android / Kotlin resources
| Topic | Preferred source | Use |
|---|---|---|
| Android platform | https://developer.android.com/ | Platform APIs and behavior |
| MediaProjection | https://developer.android.com/media/grow/media-projection | User-consented screen capture |
| AccessibilityService | https://developer.android.com/guide/topics/ui/accessibility/service | Accessibility use cases and restrictions |
| Foreground services | https://developer.android.com/develop/background-work/services/foreground-services | Ongoing visible work and service types |
| Android permissions | https://developer.android.com/guide/topics/permissions/overview | Runtime permission model |
| USB Host | https://developer.android.com/develop/connectivity/usb/host | USB device discovery and access |
| Thermal API | https://developer.android.com/reference/android/os/PowerManager | Thermal status; not arbitrary CPU temperature |
| Network capabilities | https://developer.android.com/reference/android/net/NetworkCapabilities | Network type/capabilities |
| ConnectivityManager | https://developer.android.com/reference/android/net/ConnectivityManager | Network state |
| Keystore | https://developer.android.com/privacy-and-security/keystore | Key protection |
| Compose | https://developer.android.com/compose | Native UI |
| Material 3 Compose | https://developer.android.com/develop/ui/compose/designsystems/material3 | UI components and theming |
| Room | https://developer.android.com/training/data-storage/room | Local database |
| DataStore | https://developer.android.com/topic/libraries/architecture/datastore | Preferences |
| App security | https://developer.android.com/privacy-and-security | Security guidance |
| WebView security | https://developer.android.com/develop/ui/views/layout/webapps/webview | WebView risks and configuration |

## AI / model resources
| Area | Resource | Evaluation |
|---|---|---|
| Gemini API | https://ai.google.dev/gemini-api/docs | Current models, modalities, tool calling, rate limits, pricing |
| Google AI Studio | https://aistudio.google.com/ | Prototyping and project assistance |
| LiteRT | https://ai.google.dev/edge/litert | On-device inference support and delegates |
| LiteRT-LM | https://ai.google.dev/edge/litert-lm | Verify availability/maturity and Android integration |
| Android ML Kit | https://developers.google.com/ml-kit | OCR and on-device ML tasks |
| OpenAI API | https://platform.openai.com/docs | Current model/audio/vision capabilities, terms and pricing |
| Anthropic API | https://docs.anthropic.com/ | Current model/tool capabilities and terms |
| DeepSeek API | https://api-docs.deepseek.com/ | API features, limits and terms |
| OpenRouter | https://openrouter.ai/docs | Provider routing, data policies, model-specific capabilities |
| Hugging Face | https://huggingface.co/docs | Model cards, licenses, runtimes and artifacts |

Do not choose a model solely by benchmark headlines. Check license, model size, quantization, context, vision, function calling, Hindi/Hinglish quality, RAM, thermal behavior, latency, offline runtime and device compatibility.

## Desktop / tool protocol resources
- MCP specification and docs: https://modelcontextprotocol.io/
- Ubuntu documentation: https://documentation.ubuntu.com/
- Microsoft Windows app development: https://learn.microsoft.com/windows/apps/
- VNC/RFB protocol background: https://www.rfc-editor.org/ (research exact relevant protocol documents before implementation).

MCP is a tool/context protocol, not a continuous video transport. Use a separately designed, authenticated media transport for screen streaming if needed.

## Privacy / security / law resources (India)
- MeitY: https://www.meity.gov.in/
- India Code: https://www.indiacode.nic.in/
- CERT-In: https://www.cert-in.org.in/
- Digital Personal Data Protection Act, 2023: locate the official Act and current rules/notifications through India Code and MeitY.
- IT Act, 2000 and applicable IT Rules: verify current amendments, rules and applicability from official sources.
- Consumer Protection / e-commerce / advertising requirements may apply depending on product distribution and claims; seek legal review.
- Google Play policy: https://support.google.com/googleplay/android-developer/ (check current User Data, Accessibility API, foreground service, permissions and Data safety requirements).

Do not rely on blogs as the final authority for legal requirements. Check commencement notifications, rules, exemptions, sector-specific obligations and current regulator guidance. A privacy policy alone does not create compliance.

## Free / low-cost hosting options to evaluate
- GitHub Pages: https://pages.github.com/ — static policy/docs hosting; check terms and repository visibility.
- Cloudflare Pages: https://pages.cloudflare.com/ — static hosting; check current free plan limits and terms.
- Netlify: https://www.netlify.com/ — static hosting; check current free plan limits and terms.

Hosting a policy page does not itself make the app compliant. Keep the policy versioned, accessible in-app, and consistent with actual data practices.

## Research record template
For each decision record:
- Question / feature.
- Official source URL.
- Date checked.
- Android OS / API level.
- Library / SDK version.
- Supported behavior.
- Restrictions and user consent.
- Security/privacy implications.
- Pricing / quota / license.
- Device test evidence.
- Decision: adopt / defer / reject.
- Confidence and unresolved questions.
