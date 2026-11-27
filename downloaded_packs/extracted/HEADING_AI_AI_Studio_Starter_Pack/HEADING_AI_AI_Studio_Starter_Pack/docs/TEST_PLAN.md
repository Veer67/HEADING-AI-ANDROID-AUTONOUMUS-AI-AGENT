# Test & Acceptance Plan

For every test record: device/OS, build variant, steps, expected result, actual result, pass/fail, logs/screenshots with secrets removed, and known limitation.

## Build and regression
- Clean build from documented command.
- Existing screens and chat still work.
- No unexpected permission regressions.
- No crashes on app start, background/foreground and rotation.

## Privacy/security
- Local-only mode produces no cloud requests.
- Cloud mode clearly indicates outbound data.
- API secrets absent from source, logs and crash reports.
- Screen capture requires system consent and shows ongoing status.
- Stop ends capture promptly.
- Desktop pairing rejects unpaired/invalid identities.
- Tool allowlist blocks unapproved commands.
- Sensitive action waits for user approval.
- Session revoke blocks further access.

## Memory
- Conversation/task memory persists after process restart.
- Memory remains usable offline.
- Offline changes reconcile safely after reconnection.
- User can inspect/export/delete memory.
- Secrets never enter semantic memory.

## UI/accessibility
- All primary navigation destinations work.
- Empty/loading/error/offline/permission-denied states render.
- Screen reader labels and large font scale work.
- No fake success buttons.
- No severe jank on target hardware.

## Device-specific
- USB permission and metadata tested with actual supported devices.
- Network speed test reports endpoint, size and time.
- Thermal status reflects actual API output; no fabricated degrees.
- Local model RAM, latency, battery and thermal impact measured.
