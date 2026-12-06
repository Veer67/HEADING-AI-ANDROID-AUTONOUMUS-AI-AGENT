import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import readline from "node:readline";

export interface PhonePairingConfig {
  baseUrl: string;
  clientId: string;
  token: string;
  clientName: string;
  scopes: string[];
  pairedAt: string;
}

export type FetchLike = typeof fetch;

export function defaultPairingConfigPath(): string {
  return path.join(os.homedir(), ".heading-mcp", "phone-pairing.json");
}

export function savePhonePairingConfig(
  config: PhonePairingConfig,
  configPath: string = defaultPairingConfigPath()
): string {
  const dir = path.dirname(configPath);
  fs.mkdirSync(dir, { recursive: true, mode: 0o700 });
  fs.writeFileSync(configPath, JSON.stringify(config, null, 2), { encoding: "utf8", mode: 0o600 });
  try {
    fs.chmodSync(configPath, 0o600);
  } catch {
    // Windows ACLs ignore POSIX chmod
  }
  return configPath;
}

export function loadPhonePairingConfig(
  configPath: string = defaultPairingConfigPath()
): PhonePairingConfig | null {
  const envUrl = (process.env.HEADING_PHONE_URL || "").trim().replace(/\/+$/, "");
  const envClientId = (process.env.HEADING_CLIENT_ID || "").trim();
  const envToken = (process.env.HEADING_PHONE_TOKEN || "").trim();
  if (envUrl && envClientId && envToken) {
    return {
      baseUrl: envUrl,
      clientId: envClientId,
      token: envToken,
      clientName: "Env Bridge Client",
      scopes: [],
      pairedAt: new Date().toISOString()
    };
  }

  if (!fs.existsSync(configPath)) return null;
  const raw = fs.readFileSync(configPath, "utf8");
  const parsed = JSON.parse(raw) as Partial<PhonePairingConfig>;
  if (!parsed.baseUrl || !parsed.clientId || !parsed.token) {
    return null;
  }
  return {
    baseUrl: parsed.baseUrl.replace(/\/+$/, ""),
    clientId: parsed.clientId,
    token: parsed.token,
    clientName: parsed.clientName || "HEADING Desktop Client",
    scopes: Array.isArray(parsed.scopes) ? parsed.scopes : [],
    pairedAt: parsed.pairedAt || ""
  };
}

export async function pairWithAndroidPhone(options: {
  baseUrl: string;
  pin: string;
  clientName?: string;
  scopes?: string[];
  configPath?: string;
  fetchImpl?: FetchLike;
}): Promise<{ config: PhonePairingConfig; savedPath: string; mcpSnippet: string }> {
  const fetchFn = options.fetchImpl ?? fetch;
  const cleanBase = options.baseUrl.trim().replace(/\/+$/, "");
  if (!cleanBase.startsWith("http://") && !cleanBase.startsWith("https://")) {
    throw new Error("Android MCP URL must start with http:// or https://");
  }
  const cleanPin = options.pin.trim();
  if (!/^\d{6}$/.test(cleanPin)) {
    throw new Error("A 6-digit pairing PIN from HEADING Hub is required.");
  }

  const scopes = options.scopes && options.scopes.length > 0
    ? options.scopes
    : ["device_status", "perceive_screen", "memory_query", "file_list", "browser_read"];

  const resp = await fetchFn(`${cleanBase}/pair`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      clientName: options.clientName || "Desktop AI",
      pin: cleanPin,
      scopes
    })
  });

  const bodyText = await resp.text();
  const payload = bodyText ? JSON.parse(bodyText) as Record<string, unknown> : {};
  if (!resp.ok) {
    throw new Error(String(payload.error || `HTTP ${resp.status} pairing failed`));
  }

  const clientId = String(payload.clientId || "");
  const token = String(payload.token || "");
  if (!clientId || !token) {
    throw new Error("HEADING Android Hub did not return clientId and token.");
  }

  const config: PhonePairingConfig = {
    baseUrl: cleanBase,
    clientId,
    token,
    clientName: options.clientName || "Desktop AI",
    scopes: Array.isArray(payload.scopes) ? (payload.scopes as string[]) : scopes,
    pairedAt: new Date().toISOString()
  };

  const savedPath = savePhonePairingConfig(config, options.configPath);
  const mcpSnippet = JSON.stringify(
    {
      mcpServers: {
        "heading-android": {
          command: "node",
          args: ["desktop-mcp/dist/cli.js", "--bridge-phone"]
        }
      }
    },
    null,
    2
  );

  return { config, savedPath, mcpSnippet };
}

export async function forwardPhoneJsonRpc(
  rawLine: string,
  config: PhonePairingConfig,
  fetchImpl: FetchLike = fetch
): Promise<string | null> {
  const trimmed = rawLine.trim();
  if (!trimmed) return null;

  let reqObj: Record<string, unknown>;
  try {
    reqObj = JSON.parse(trimmed) as Record<string, unknown>;
  } catch {
    return JSON.stringify({
      jsonrpc: "2.0",
      id: null,
      error: { code: -32700, message: "Malformed JSON-RPC input" }
    });
  }

  const method = String(reqObj.method || "");
  const hasId = Object.prototype.hasOwnProperty.call(reqObj, "id") && reqObj.id !== undefined;
  if (method.startsWith("notifications/") && !hasId) {
    return null;
  }

  try {
    const resp = await fetchImpl(`${config.baseUrl}/mcp`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Authorization": `Bearer ${config.token}`,
        "x-heading-client-id": config.clientId
      },
      body: trimmed
    });
    const text = await resp.text();
    if (!text) {
      return hasId
        ? JSON.stringify({
            jsonrpc: "2.0",
            id: reqObj.id ?? null,
            error: { code: -32002, message: `Empty response from phone (${resp.status})` }
          })
        : null;
    }
    return text.replace(/\r?\n/g, " ").trim();
  } catch (err) {
    if (!hasId) return null;
    return JSON.stringify({
      jsonrpc: "2.0",
      id: reqObj.id ?? null,
      error: {
        code: -32002,
        message: err instanceof Error ? err.message : "Failed reaching HEADING Android MCP server"
      }
    });
  }
}

export async function runStdioPhoneBridge(options?: {
  configPath?: string;
  fetchImpl?: FetchLike;
  input?: NodeJS.ReadableStream;
  output?: NodeJS.WritableStream;
}): Promise<void> {
  const config = loadPhonePairingConfig(options?.configPath);
  if (!config) {
    throw new Error(
      `No Android phone pairing found at ${options?.configPath ?? defaultPairingConfigPath()}. ` +
      "Run: node desktop-mcp/dist/cli.js --pair-phone http://<PHONE_LAN_IP>:8765 --pin <6_DIGIT_PIN>"
    );
  }

  const rl = readline.createInterface({
    input: options?.input ?? process.stdin,
    crlfDelay: Infinity
  });
  const out = options?.output ?? process.stdout;
  const fetchFn = options?.fetchImpl ?? fetch;

  process.stderr.write(
    `[heading-desktop-mcp] Stdio->Phone MCP bridge connected (${config.baseUrl}, client=${config.clientId})\n`
  );

  for await (const line of rl) {
    const reply = await forwardPhoneJsonRpc(line, config, fetchFn);
    if (reply !== null) {
      out.write(reply + "\n");
    }
  }
}
