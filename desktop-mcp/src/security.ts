import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

const BLOCKED_PATH_SEGMENTS = [
  ".ssh",
  ".aws",
  ".gnupg",
  ".kube",
  ".git",
  ".env",
  "id_rsa",
  "id_ed25519",
  "credentials.json",
  "secrets"
];

const BLOCKED_COMMANDS = [
  /\brm\s+-rf\b/i,
  /\bmkfs\b/i,
  /\bdd\s+if=/i,
  /\bcurl\b.*\|\s*(?:sh|bash)/i,
  /\bwget\b.*\|\s*(?:sh|bash)/i,
  /\bchmod\s+777\b/i,
  /\bsudo\b/i,
  /\bpowershell\s+-enc/i
];

export const ALLOWLISTED_INFO_COMMANDS = new Set<string>([
  "pwd",
  "git status",
  "node -v",
  "npm -v",
  "python3 --version",
  "uname -a"
]);

export function resolveWithinWorkspaceJail(workspaceRoot: string, requestedPath: string): string {
  if (requestedPath.includes("\0")) {
    throw new Error("Security boundary violation: null byte in path is forbidden.");
  }
  const rootReal = fs.realpathSync(path.resolve(workspaceRoot));
  const candidate = path.resolve(rootReal, requestedPath || ".");
  const relative = path.relative(rootReal, candidate);

  if (relative.startsWith("..") || path.isAbsolute(relative)) {
    throw new Error(`Security boundary violation: path '${requestedPath}' escapes authorized workspace root.`);
  }

  const normalizedLower = candidate.toLowerCase();
  for (const segment of BLOCKED_PATH_SEGMENTS) {
    if (normalizedLower.includes(`${path.sep}${segment}`) || path.basename(normalizedLower) === segment) {
      throw new Error(`Blocked sensitive path segment '${segment}'.`);
    }
  }

  if (fs.existsSync(candidate)) {
    const targetReal = fs.realpathSync(candidate);
    const relReal = path.relative(rootReal, targetReal);
    if (relReal.startsWith("..") || path.isAbsolute(relReal)) {
      throw new Error("Security boundary violation: symlink resolves outside authorized workspace.");
    }
  }
  return candidate;
}

export function validatePreviewCommand(command: string): { allowed: boolean; reason: string } {
  const clean = command.trim();
  if (!clean) {
    return { allowed: false, reason: "Command cannot be empty." };
  }
  for (const pattern of BLOCKED_COMMANDS) {
    if (pattern.test(clean)) {
      return { allowed: false, reason: `Blocked destructive/privileged command pattern: ${pattern.source}` };
    }
  }
  if (!ALLOWLISTED_INFO_COMMANDS.has(clean.toLowerCase())) {
    return {
      allowed: false,
      reason: `Command '${clean}' is not in the non-destructive read-only allowlist (${Array.from(ALLOWLISTED_INFO_COMMANDS).join(", ")}).`
    };
  }
  return { allowed: true, reason: "Approved read-only diagnostic command" };
}

export function sha256Hex(content: string): string {
  return crypto.createHash("sha256").update(content, "utf8").digest("hex");
}

export interface PairedDesktopClient {
  clientId: string;
  name: string;
  tokenHash: string;
  scopes: Set<string>;
  pairedAtMs: number;
  revoked: boolean;
}

export class DesktopAuthManager {
  private readonly clients = new Map<string, PairedDesktopClient>();
  private readonly callWindows = new Map<string, number[]>();
  private activePin: { code: string; expiresAtMs: number } | null = null;
  private failedPinAttempts = 0;
  private readonly maxCallsPer10s = 40;

  issuePairingPin(ttlMs = 120_000): { pin: string; expiresAtMs: number } {
    const code = String(crypto.randomInt(100000, 999999));
    const expiresAtMs = Date.now() + ttlMs;
    this.activePin = { code, expiresAtMs };
    this.failedPinAttempts = 0;
    return { pin: code, expiresAtMs };
  }

  pairWithPin(clientName: string, submittedPin: string, scopes: string[]): { clientId: string; token: string } {
    if (!this.activePin || Date.now() > this.activePin.expiresAtMs) {
      this.activePin = null;
      this.failedPinAttempts = 0;
      throw new Error("No active pairing PIN or PIN expired.");
    }
    const a = Buffer.from(this.activePin.code, "utf8");
    const b = Buffer.from(submittedPin.trim(), "utf8");
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      this.failedPinAttempts += 1;
      if (this.failedPinAttempts >= 5) {
        this.activePin = null;
        this.failedPinAttempts = 0;
        throw new Error("Invalid pairing PIN. Active PIN invalidated after 5 failed attempts.");
      }
      throw new Error("Invalid pairing PIN.");
    }
    const clientId = `mcp-${crypto.randomBytes(4).toString("hex")}`;
    const token = crypto.randomBytes(24).toString("hex");
    const tokenHash = sha256Hex(token);
    this.clients.set(clientId, {
      clientId,
      name: clientName || "HEADING Client",
      tokenHash,
      scopes: new Set(scopes),
      pairedAtMs: Date.now(),
      revoked: false
    });
    this.activePin = null;
    this.failedPinAttempts = 0;
    return { clientId, token };
  }

  registerDirectToken(clientId: string, name: string, token: string, scopes: string[]): void {
    this.clients.set(clientId, {
      clientId,
      name,
      tokenHash: sha256Hex(token),
      scopes: new Set(scopes),
      pairedAtMs: Date.now(),
      revoked: false
    });
  }

  verifyBearerToken(token: string, requiredScope?: string): PairedDesktopClient | null {
    const candidateHash = sha256Hex(token.trim());
    for (const client of this.clients.values()) {
      if (client.revoked) continue;
      const a = Buffer.from(client.tokenHash, "utf8");
      const b = Buffer.from(candidateHash, "utf8");
      if (a.length === b.length && crypto.timingSafeEqual(a, b)) {
        if (requiredScope && !client.scopes.has(requiredScope) && !client.scopes.has("*")) {
          return null;
        }
        return client;
      }
    }
    return null;
  }

  checkRateLimit(clientId: string): boolean {
    const now = Date.now();
    const list = (this.callWindows.get(clientId) || []).filter((ts) => now - ts < 10_000);
    if (list.length >= this.maxCallsPer10s) {
      this.callWindows.set(clientId, list);
      return false;
    }
    list.push(now);
    this.callWindows.set(clientId, list);
    return true;
  }

  revokeClient(clientId: string): boolean {
    const existing = this.clients.get(clientId);
    if (!existing) return false;
    existing.revoked = true;
    this.callWindows.delete(clientId);
    return true;
  }

  listClients(): Array<{ clientId: string; name: string; revoked: boolean; scopes: string[] }> {
    return Array.from(this.clients.values()).map((c) => ({
      clientId: c.clientId,
      name: c.name,
      revoked: c.revoked,
      scopes: Array.from(c.scopes)
    }));
  }
}
