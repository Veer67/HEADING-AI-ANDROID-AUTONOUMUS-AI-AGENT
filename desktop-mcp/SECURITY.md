# Security Policy — @heading-ai/desktop-mcp

1. **Workspace Jail**: All file reads, writes, and directory listings resolve real canonical paths (`fs.realpathSync`) inside `--workspace`. Symlinks escaping the workspace root and sensitive segments (`.ssh`, `.aws`, `.gnupg`, `.kube`, `.git`, `.env`, `id_rsa`, `id_ed25519`, `credentials.json`, `secrets`) are rejected.
2. **Command Safety**: Arbitrary shell execution is disabled. Only exact allowlisted read-only inspection commands (`pwd`, `git status`, `node -v`, `npm -v`, `python3 --version`, `uname -a`) run via `execFile` (no shell interpolation).
3. **Write Confirmation**: `heading_workspace_write` requires explicit `userConfirmed: true` and can be globally disabled via `--read-only`.
4. **Authentication & Transport**:
   - Streamable HTTP binds to `127.0.0.1` by default and requires pairing PIN exchange or a provisioned bearer token compared via constant-time hash verification.
   - Sliding-window rate limiting (`40 req / 10s` per paired client) and immediate token revocation are enforced.
   - Pairing PINs and bearer tokens are never logged to stdout after optional dev handoff or committed to version control.
