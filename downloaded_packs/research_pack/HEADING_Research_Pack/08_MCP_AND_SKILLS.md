# 08 — Model Context Protocol (MCP), Tools and Skills

## 1. What MCP is

MCP is an open protocol connecting AI clients to tools and context providers. It standardizes discovery and invocation; it does not make a tool safe, offline or trusted. HEADING must place its own authorization and audit layer around MCP.

Official sources: https://modelcontextprotocol.io/ • https://github.com/modelcontextprotocol/modelcontextprotocol • https://modelcontextprotocol.io/specification/ • https://cheatsheetseries.owasp.org/cheatsheets/MCP_Security_Cheat_Sheet.html

## 2. Transports and offline behaviour

- `stdio`: client launches local server and exchanges protocol messages through stdin/stdout. Can be offline if executable, dependencies and data are local.
- `Streamable HTTP`: local/localhost/LAN server can work without public internet; hosted endpoint requires connectivity.
- Legacy HTTP+SSE exists in older servers. Check current official transport guidance and server compatibility; do not assume legacy support is current.

Transport is connectivity, not permission.

## 3. HEADING MCP architecture

- Registry: known server identity, source and metadata.
- Installer: validates package/source, version and hash/signature if available.
- Runner: isolated process/session per local server.
- Schema cache: stores tool schemas and fingerprints.
- Policy adapter: classifies each MCP tool and scopes it.
- Secret broker: resolves named secret references at connection/call time.
- Audit: server ID, tool name, safe argument summary, approval, result code.
- Health: connectivity, tool list, latency, last error and auth expiry.

## 4. MCP risks

Tool/schema drift, tool shadowing, misleading results, malicious package updates, prompt injection in resources/results, credential exfiltration, overscoped OAuth, localhost request forgery and confused deputy. Mitigate with explicit server enablement, source/publisher/version view, schema change alerts, least privilege, process isolation, secrets by reference, argument/result validation, untrusted-output marking, audit and server revoke.

Unknown MCP tools should default to ask or deny, not auto-allow.

## 5. Skills vs tools

A skill is an instruction/workflow bundle; an MCP tool is executable capability. A skill may explain how to use tools but cannot grant permission. Track source, version, author, license, activation and file hash. Treat third-party SKILL.md content as untrusted prompt material, not executable authority.

## 6. MCP UI

Show server name/publisher/source/version, transport, health, enabled state, tool list and risk levels, scope, secret names/status (never values), last used/updated, schema diff, disable/revoke/remove. A generated skill must not disable security policy or modify tool permissions silently.

## 7. Useful repositories

- Playwright MCP: https://github.com/microsoft/playwright-mcp
- Filesystem reference server: https://github.com/modelcontextprotocol/servers/tree/main/src/filesystem
- GitHub MCP: https://github.com/github/github-mcp-server
- Server registry: https://registry.modelcontextprotocol.io/ (verify current status/publisher)
- OWASP MCP security guide above.

For each integration record license, transport, permissions, network need, secret scope, maintenance and advisories.
