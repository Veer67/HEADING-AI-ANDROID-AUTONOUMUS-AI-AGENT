# Reference Data Contracts and Integration Sketches

These are conceptual contracts, not drop-in production code. Validate with the chosen library versions and enforce strict schema validation.

## Device capability report
```json
{
  "device_id": "device-public-id",
  "agent_version": "0.1.0",
  "platform": {"os":"ubuntu", "version":"24.04", "arch":"x86_64", "session":"wayland"},
  "network": {"mode":"LAN_ONLY", "internet_available":false},
  "capabilities": [
    {"id":"app.list", "available":true, "permission":"user_session"},
    {"id":"ui.atspi.snapshot", "available":true, "permission":"accessibility_bus"},
    {"id":"screen.capture", "available":false, "permission":"portal_consent", "reason":"No active portal session"},
    {"id":"browser.playwright", "available":true, "permission":"isolated_profile"}
  ]
}
```

Client must not infer capabilities from OS name; agent reports actual runtime support.

## Task request
```json
{
  "protocol_version": 1,
  "task_id": "uuid",
  "target_device_id": "paired-device-id",
  "network_mode": "LAN_ONLY",
  "user_request": "Read the selected README and summarize it",
  "workspace_id": "user-approved-workspace-handle",
  "capability_allowlist": ["files.read", "rag.query"],
  "deadline_ms": 120000,
  "idempotency_key": "uuid"
}
```

Do not use arbitrary raw filesystem path as authority. Resolve workspace handle on agent side.

## Tool call
```json
{
  "task_id": "uuid", "step_id": "step-0003", "tool_name": "files.write",
  "tool_version": "1.0",
  "arguments": {"workspace_id":"docs","relative_path":"summary.md","content_ref":"artifact-42"},
  "expected_effect": "Create one new markdown file", "risk_tier": "T1",
  "approval_id": null, "timeout_ms": 15000
}
```

Agent recomputes risk; never trust client/model-supplied risk tier.

## Tool result
```json
{
  "task_id":"uuid", "step_id":"step-0003", "status":"succeeded",
  "result":{"relative_path":"summary.md", "sha256":"...", "size_bytes":1234},
  "verification":{"status":"passed", "method":"read_back_and_hash"},
  "network_used":false, "duration_ms":220, "error_code":null
}
```

## Approval request
```json
{
  "approval_id":"uuid", "task_id":"uuid", "tool":"browser.submit_form",
  "target":{"domain":"example.test", "page_title":"Test checkout"},
  "effect":"Submit this form with the previewed fields", "risk_tier":"T2",
  "data_categories":["personal"], "expires_at":"2026-11-13T12:00:00+05:30",
  "choices":["approve_once", "deny", "cancel_task"]
}
```

Avoid “approve forever”. Persistent rules, if introduced, must be narrow, inspectable and revocable.

## Task checkpoint
```json
{
  "task_id":"uuid", "last_completed_step":"step-0002",
  "in_flight_step":"step-0003", "in_flight_status":"unknown_after_disconnect",
  "last_verified_state_ref":"artifact-state-8", "resume_policy":"reconcile_before_retry",
  "updated_at":"2026-11-13T11:00:00+05:30"
}
```

## Network state
```json
{
  "mode":"OFFLINE_ONLY", "allowed_destinations":["local-runtime", "paired-agent-lan"],
  "cloud_model_allowed":false, "hosted_mcp_allowed":false,
  "internet_search_allowed":false, "fallback_requires_approval":true
}
```

Suggested events: `task.accepted`, `task.planned`, `task.waiting_approval`, `task.queued`, `task.started`, `tool.started`, `tool.succeeded`, `tool.failed`, `tool.blocked`, `verification.passed`, `verification.failed`, `task.paused`, `task.cancelled`, `task.completed`, `task.uncertain`, `device.connected`, `device.disconnected`, `screen.session_started`, `screen.session_stopped`, `permission.revoked`.
