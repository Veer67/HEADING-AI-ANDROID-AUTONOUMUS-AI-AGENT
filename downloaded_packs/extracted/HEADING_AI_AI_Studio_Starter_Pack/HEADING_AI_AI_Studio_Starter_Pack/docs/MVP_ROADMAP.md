# MVP Roadmap

## Phase 0 — Audit and plan
- Inspect existing project.
- Establish clean build baseline.
- Inventory permissions, dependencies, data stores and features.
- Map proposed architecture onto actual code.
- Approve milestones.

## Phase 1 — Foundation
- Preserve navigation and working chat.
- Stabilize UI state architecture.
- Provider interfaces and capability metadata.
- Room-backed shared logical memory.
- Local/cloud mode indicators.
- Credential-handling plan.

## Phase 2 — Secure device integration
- Pairing protocol and desktop companion prototype.
- Authentication, encryption, allowlisted tools and revocation.
- Tool permission policy and audit events.
- No unrestricted shell or open VNC.

## Phase 3 — Vision and voice
- MediaProjection consent/foreground/stop flow.
- Local frame handling and OCR.
- STT/TTS adapters and Android fallback.
- Explicit cloud-upload consent.

## Phase 4 — Device awareness
- USB metadata detection.
- Network state and opt-in speed test.
- Supported thermal status reporting.
- Active app/window context within platform limits.

## Phase 5 — Verification and release
- UI, unit, integration and security tests.
- Low-memory and thermal testing on target phone.
- Privacy policy and legal review.
- Release build, signing and store policy review.

## Priority
P0: source preservation, build baseline, shared memory, provider abstraction, permission policy.  
P1: secure pairing, vision, voice, local model proof.  
P2: USB, speed test, thermal telemetry, advanced automation.  
Later: Windows companion, encrypted sync, advanced multimodal features, public plugin ecosystem.

A short sprint should produce a tested vertical slice, not a claim that every feature is globally production-ready.
