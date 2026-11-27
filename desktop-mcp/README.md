# @heading-ai/desktop-mcp

Independent local-first **Model Context Protocol (MCP)** server for **HEADING AI** and **JARVIS** desktop companion workflows across Linux (Ubuntu) and Windows.

## Capabilities
- **Transports**: Standard `stdio` for Claude Code, Codex, Cursor, VS Code, or authenticated **Streamable HTTP** (`127.0.0.1` localhost by default) for HEADING Android pairing.
- **Tools**:
  - `heading_system_info`: Measured host OS, architecture, CPU cores, total/free RAM, uptime.
  - `heading_workspace_list`: Directory listing strictly confined inside `--workspace`.
  - `heading_workspace_read`: UTF-8 read (capped at 32 KB) inside workspace jail.
  - `heading_workspace_write`: Consent-gated (`userConfirmed: true`) write + SHA-256 read-back verification.
  - `heading_command_preview`: Allowlisted read-only diagnostics (`pwd`, `git status`, `node -v`, `npm -v`, `python3 --version`, `uname -a`).
- **Resources & Prompts**:
  - `heading://desktop/status` JSON status resource.
  - `heading_security_brief` audit prompt.

## Quick Start

```bash
npm install
npm run build

# Stdio transport (Claude Code / Cursor / Codex / VS Code)
node dist/cli.js --transport stdio --workspace ~/heading-workspace

# Authenticated Streamable HTTP transport (HEADING Android pairing)
node dist/cli.js --transport http --port 3847 --workspace ~/heading-workspace
```
