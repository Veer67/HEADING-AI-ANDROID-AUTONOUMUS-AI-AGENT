# HEADING AI — MCP Reference Behavior Map

**Design Posture:** Independent HEADING AI clean-room implementation (`heading.ai.ztra.mcp.McpHubManager` + `SafetyPolicyEngine`). No code copied from external AGPL-3.0 repositories. Inspired only by public Model Context Protocol (JSON-RPC 2.0) semantics and OpenJarvis modular separation.

## 1. Security & Trust Contract
- **Default State:** **Disabled (`mcpEnabled = false`)** at install and on fresh boot unless explicitly enabled by the user.
- **Transport Scope:** Local LAN companion pairing only (no public internet relay, no Remote Desktop / VNC).
- **Pairing Protocol:** User triggers a short-lived **6-digit PIN** valid for **120 seconds**. Submitting a wrong or expired PIN logs a blocked event and refuses token creation.
- **Credential Storage:** Per-client bearer tokens (`mcp-<8hex>`) are stored inside Android Keystore-backed `SecretStorage` (`EncryptedSharedPreferences`) and immediately erasable via one-tap `Revoke`.

## 2. Supported JSON-RPC 2.0 Methods & Scope Mapping

| Method | Request Contract | Server Behavior | Security / Safety Check |
|---|---|---|---|
| `initialize` | `{"jsonrpc":"2.0","id":1,"method":"initialize"}` | Returns `protocolVersion: "2024-11-05"`, `serverInfo` (`HEADING-AI-MCP`), and tool/resource capabilities | Requires valid `clientId` + `authToken` matching `SecretStorage` and `isEnabled == true` |
| `tools/list` | `{"jsonrpc":"2.0","id":2,"method":"tools/list"}` | Returns only tools in `SafetyPolicyEngine.toolCatalog` matching client's `allowedScopes` | Least-privilege scope filter; hides non-granted tools |
| `tools/call` | `{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"...","arguments":{...}}}` | Evaluates target tool, package, and payload via `SafetyPolicyEngine.evaluateAction()` | Hard-blocks ungranted scopes, prohibited packages (UPI/banking/authenticators), sensitive keywords (OTP/password/PIN), and **blocks unattended remote auto-confirmation** on `EXTERNAL_COMMUNICATION` / `DESTRUCTIVE_OR_SYSTEM` tools (`-32005`) |

## 3. Auditability
Every pairing attempt, revocation, authorization failure, scope rejection, and validated tool invocation records a structured `McpAuditEntry (timestampMs, clientName, toolOrMethod, allowed, summary)` surfaced live in **Settings -> MCP Hub**.
