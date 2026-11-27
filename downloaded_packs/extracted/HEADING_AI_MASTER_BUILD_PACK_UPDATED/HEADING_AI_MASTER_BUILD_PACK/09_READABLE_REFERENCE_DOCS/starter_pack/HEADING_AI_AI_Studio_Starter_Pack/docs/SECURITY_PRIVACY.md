# Security & Privacy Requirements

## Threat model
Consider malicious LAN hosts, compromised desktop companion, stolen phone, malicious app content, prompt injection in webpages/files, leaked API keys, insecure WebView bridges, unauthorized screen capture, overbroad Accessibility actions, malicious MCP tools, and accidental cloud disclosure.

## Desktop / VNC security
- Do not ship an open VNC server or unauthenticated RFB listener.
- Default remote access to OFF.
- Pair only after user-initiated QR/code flow and approval on both devices.
- Use authenticated encrypted transport; rotate/revoke pairing credentials.
- Apply per-tool allowlists and least privilege.
- Bind local-only services to loopback unless a secure authenticated tunnel is established.
- Do not accept arbitrary hostnames or connect to unknown desktops automatically.
- Block private-network scanning and automatic discovery beyond explicit user-approved pairing.
- No unrestricted shell tool. Use narrow typed commands and approval gates.
- Log metadata, not secrets or screen contents.

## Screen and accessibility
- MediaProjection must use system consent and visible ongoing capture state.
- Provide prominent pause/stop and revoke controls.
- Do not capture in background without the platform's required visible user flow.
- AccessibilityService must be opt-in, explain exact purpose, and avoid collecting passwords, payment details, OTPs, private messages or unrelated content.
- Do not build covert surveillance, hidden keylogging, credential capture, or stealth control.
- Any automated text entry must be user-initiated, visible, scoped and cancellable. Sensitive fields require manual user entry.

## Cloud privacy
- Clearly label when data or images leave device.
- Ask before uploading screen frames, files, voice recordings or sensitive content.
- Minimize data sent; redact where feasible.
- Document provider retention, training use, region, subprocessors and deletion limitations.
- Provide local-only mode that truly prevents cloud calls.

## Data security
- TLS for network traffic.
- Android Keystore-backed encryption keys.
- Least-privilege storage and permissions.
- No secrets in logs, analytics, crash reports or AI memory.
- Secure database backup/export/delete.
- Session expiry, revocation and device unlinking.
- Dependency vulnerability and license checks.
- Keep audit logs useful but data-minimized.

## Incident readiness
- Security contact and vulnerability reporting process.
- Credential rotation and session revocation.
- Incident triage and user notification plan.
- Retention schedule and deletion process.
- Backup/restore and recovery tests.
