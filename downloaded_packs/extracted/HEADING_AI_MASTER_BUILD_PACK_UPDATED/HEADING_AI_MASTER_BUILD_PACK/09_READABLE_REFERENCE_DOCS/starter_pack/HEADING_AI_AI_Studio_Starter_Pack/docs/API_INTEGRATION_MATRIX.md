# API & Integration Matrix

| Feature | Candidate official API / technology | Required proof before adoption | MVP decision |
|---|---|---|---|
| Screen capture | Android MediaProjection | Consent flow, foreground service, visible indicator, stop/revoke, OS-version behavior | P1 |
| Accessibility actions | Android AccessibilityService | Legitimate user-facing purpose, explicit enablement, Play policy review, narrow actions | P1; restricted |
| Voice STT | Android SpeechRecognizer; cloud STT providers | Hindi/Hinglish support, offline behavior, streaming, privacy, cost, terms | P1 |
| Voice TTS | Android TextToSpeech; cloud TTS providers | Voices/languages, streaming, licensing, latency, cost | P1 |
| Speech-to-speech | Provider-specific real-time/audio APIs | Current availability, consent, interruptions, latency, retention terms | Later |
| Local LLM | LiteRT or compatible Android runtime | M14 memory/thermal benchmark, license, quantization, model compatibility | P1 proof |
| Local OCR | ML Kit Text Recognition or platform alternative | Language support, offline status, package size, accuracy | P1 |
| Cloud vision | Provider vision API | Explicit frame upload consent, data retention and capability | P2 |
| Memory | Room + DataStore | Migration tests, backup/export/delete behavior | P0 |
| Credentials | Android Keystore | Threat model and secure storage review | P0 |
| USB | Android USB Host APIs | Real device test, permission flow, device compatibility | P1 |
| Network status | ConnectivityManager / NetworkCapabilities | Distinguish connected network from verified internet access | P0 |
| Speed test | Controlled download/upload endpoint or reputable test provider | Consent, data usage disclosure, endpoint permission, measurement methodology | P2 |
| Temperature | PowerManager thermal status / supported sensors | Determine what device actually exposes; no fabricated degrees | P2 |
| Desktop tools | MCP + authenticated companion | Pairing, auth, tool allowlist, audit log, revocation, threat model | P1 |
| Desktop screen stream | Separate secure media transport | Authentication, encryption, consent, bandwidth, stop/revoke | Later |
| VNC/RFB | Only if justified; secure tunnel/transport | Disable by default, no public listener, auth, encryption, security review | Defer |

## Provider abstraction requirements
Every provider adapter must expose capabilities and failure modes. Avoid provider-specific calls from UI code. Use a central router and typed interfaces.

## API key handling
- Never hardcode keys in Kotlin, XML, HTML, Git, or prompt files.
- For a client-side mobile app, a bundled API key can be extracted. Prefer a backend proxy with authentication, quotas, abuse controls and secret storage for production.
- For development prototypes, use local untracked configuration and test keys only; rotate any key accidentally exposed.
- Android Keystore protects locally stored secrets at rest but does not make a bundled key safe.
