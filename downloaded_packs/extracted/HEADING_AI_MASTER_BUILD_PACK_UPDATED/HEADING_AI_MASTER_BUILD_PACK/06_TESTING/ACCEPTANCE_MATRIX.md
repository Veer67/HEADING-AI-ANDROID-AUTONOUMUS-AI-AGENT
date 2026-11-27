# Acceptance Matrix

| Area | Minimum acceptance evidence |
|---|---|
| Existing app | Build baseline and regression test; existing working chat/voice flows preserved |
| Online AI | Provider capability/health, timeout/error/fallback, no hardcoded secrets |
| Offline AI | Airplane-mode chat and local retrieval using a verified installed model |
| Memory sync | Online record committed locally; offline retrieval; offline edit queued and synced; no duplicate/resurrection |
| Task memory | Plan survives turn end, app restart and provider switch; only verified steps complete |
| Voice | Real microphone permission, STT/TTS language availability, offline status truthful, stop works |
| Vision | User consent, visible capture notification, stop/revoke, no cloud upload without consent |
| USB | Attach/detach, permission denial, unsupported class and safe release |
| Thermal | Actual battery/thermal source; unavailable sensor shown honestly |
| Network | Passive traffic clearly labeled; active test disclosed, cancellable, bounded and timestamped |
| Automation | Approval gates, action budget, inspect/verify and blocker handling |
| UI | Small-screen layout, readable type, 48dp targets, reduced motion, actual interactions |
| Security | No keys in source/logs, allowlisted MCP, license notices preserved |
| Release | Clean build, tests, privacy/legal review and explicit owner sign-off |
