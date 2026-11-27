# Agent and Automation Specification

## Task journal
Persist original goal, ordered plan, completed logical steps, tool actions/results, last verified observation, blockers and state (`running`, `paused`, `waiting_user`, `completed`, `cancelled`, `failed`). Keep it separate from chat history.

## Execution loop
1. Analyze request and identify risk.
2. Save plan before the first action.
3. Ask for required permissions/approval.
4. Perform one concrete action.
5. Inspect the resulting screen or tool response.
6. Verify the expected outcome.
7. Persist evidence and mark the step complete.
8. Continue or pause on blocker.

## Safety gates
Require confirmation for sending/posting, purchases, payment, deletion, account/security changes, sensitive permissions, sharing files/data and irreversible operations. Pause for CAPTCHA, sign-in, MFA or protected system dialogs. Never bypass platform security.

## Android UI control
Use Android-supported accessibility APIs only after the user explicitly enables the service. Operate on exposed visible controls. App-specific support varies. No universal control guarantee, covert keylogging, arbitrary input capture or stealth operation.

## MCP and connected tools
Authenticated sessions, allowlisted tools, least privilege, per-tool permission, connection health, audit logs, explicit disconnect/revoke. Never expose an unauthenticated public listener or unrestricted shell.

## Out of scope
Remote Desktop, VNC/RFB, arbitrary shell execution, hidden screen capture, stealth persistence and Termux-dependent local inference.
