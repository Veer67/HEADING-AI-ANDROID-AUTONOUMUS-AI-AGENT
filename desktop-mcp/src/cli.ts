#!/usr/bin/env node
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import crypto from "node:crypto";
import http from "node:http";
import path from "node:path";
import { DesktopAuthManager } from "./security.js";
import { createHeadingDesktopMcpServer } from "./server.js";
import { pairWithAndroidPhone, runStdioPhoneBridge } from "./phoneBridge.js";

export const MAX_HTTP_BODY_BYTES = 1_048_576;

export async function readLimitedJsonBody(
  req: AsyncIterable<Buffer | string>,
  maxBytes: number = MAX_HTTP_BODY_BYTES
): Promise<{ status: number; body?: unknown; error?: string }> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > maxBytes) {
      return { status: 413, error: "Request entity too large" };
    }
    chunks.push(buf);
  }
  const rawBody = Buffer.concat(chunks).toString("utf8").trim();
  if (!rawBody) return { status: 200, body: undefined };
  try {
    return { status: 200, body: JSON.parse(rawBody) };
  } catch {
    return { status: 400, error: "Malformed JSON request body" };
  }
}

function parseArgs(argv: string[]): {
  transport: "stdio" | "http";
  mode: "desktop" | "pair-phone" | "bridge-phone";
  port: number;
  host: string;
  workspaceRoot: string;
  readOnly: boolean;
  phoneUrl: string;
  pin: string;
  clientName: string;
} {
  let transport: "stdio" | "http" = "stdio";
  let mode: "desktop" | "pair-phone" | "bridge-phone" = "desktop";
  let port = 3847;
  let host = "127.0.0.1";
  let workspaceRoot = process.env.HEADING_WORKSPACE || process.cwd();
  let readOnly = false;
  let phoneUrl = "";
  let pin = "";
  let clientName = "Desktop AI";

  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === "--transport" && argv[i + 1]) {
      transport = argv[++i] === "http" ? "http" : "stdio";
    } else if (a === "--port" && argv[i + 1]) {
      port = Number(argv[++i]) || 3847;
    } else if (a === "--host" && argv[i + 1]) {
      host = argv[++i];
    } else if (a === "--workspace" && argv[i + 1]) {
      workspaceRoot = path.resolve(argv[++i]);
    } else if (a === "--read-only") {
      readOnly = true;
    } else if (a === "--pair-phone" && argv[i + 1]) {
      mode = "pair-phone";
      phoneUrl = argv[++i];
    } else if (a === "--pin" && argv[i + 1]) {
      pin = argv[++i];
    } else if (a === "--name" && argv[i + 1]) {
      clientName = argv[++i];
    } else if (a === "--bridge-phone") {
      mode = "bridge-phone";
    }
  }
  return { transport, mode, port, host, workspaceRoot, readOnly, phoneUrl, pin, clientName };
}

async function runStdio(workspaceRoot: string, readOnly: boolean): Promise<void> {
  const server = createHeadingDesktopMcpServer({
    workspaceRoot,
    allowWriteTools: !readOnly
  });
  const transport = new StdioServerTransport();
  await server.connect(transport);
  // Write informational logs ONLY to stderr so stdout remains clean JSON-RPC
  process.stderr.write(`[heading-desktop-mcp] stdio server ready (workspace=${workspaceRoot})\n`);
}

async function runHttp(host: string, port: number, workspaceRoot: string, readOnly: boolean): Promise<void> {
  const auth = new DesktopAuthManager();
  const bootstrapToken = process.env.HEADING_MCP_TOKEN || crypto.randomBytes(24).toString("hex");
  auth.registerDirectToken("default-cli", "Local Authorized Client", bootstrapToken, ["*"]);

  const httpServer = http.createServer(async (req, res) => {
    try {
      if (req.url === "/health" && req.method === "GET") {
        res.writeHead(200, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ ok: true, server: "@heading-ai/desktop-mcp", transport: "streamable-http" }));
        return;
      }

      const authHeader = req.headers.authorization || "";
      const token = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
      const client = token ? auth.verifyBearerToken(token) : null;
      if (!client) {
        res.writeHead(401, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "Unauthorized: valid Bearer token required" }));
        return;
      }
      if (!auth.checkRateLimit(client.clientId)) {
        res.writeHead(429, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: "Rate limit exceeded" }));
        return;
      }

      const server = createHeadingDesktopMcpServer({
        workspaceRoot,
        allowWriteTools: !readOnly
      });
      const transport = new StreamableHTTPServerTransport({
        sessionIdGenerator: undefined
      });
      res.on("close", () => {
        transport.close().catch(() => undefined);
        server.close().catch(() => undefined);
      });
      await server.connect(transport);

      const bodyResult = await readLimitedJsonBody(req);
      if (bodyResult.status !== 200) {
        res.writeHead(bodyResult.status, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: bodyResult.error || "Bad request" }));
        return;
      }
      await transport.handleRequest(req, res, bodyResult.body);
    } catch (err) {
      if (!res.headersSent) {
        res.writeHead(500, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ error: err instanceof Error ? err.message : "Internal MCP HTTP error" }));
      }
    }
  });

  httpServer.listen(port, host, () => {
    process.stderr.write(
      `[heading-desktop-mcp] Streamable HTTP listening at http://${host}:${port}/mcp\n` +
      `[heading-desktop-mcp] Ephemeral Bearer Token (use HEADING_MCP_TOKEN env var to customize): ${bootstrapToken}\n`
    );
  });
}

const opts = parseArgs(process.argv.slice(2));
if (opts.mode === "pair-phone") {
  pairWithAndroidPhone({
    baseUrl: opts.phoneUrl,
    pin: opts.pin,
    clientName: opts.clientName
  }).then(({ config, savedPath, mcpSnippet }) => {
    process.stdout.write(
      `Paired with HEADING Android MCP Hub!\n` +
      `Client ID: ${config.clientId}\n` +
      `Scopes:    ${config.scopes.join(", ")}\n` +
      `Saved To:  ${savedPath} (mode 0600)\n\n` +
      `Add to Cursor / Claude Desktop mcpServers config:\n${mcpSnippet}\n`
    );
  }).catch((err) => {
    process.stderr.write(`Pairing failed: ${err instanceof Error ? err.message : String(err)}\n`);
    process.exit(1);
  });
} else if (opts.mode === "bridge-phone") {
  runStdioPhoneBridge().catch((err) => {
    process.stderr.write(`Phone MCP bridge error: ${err instanceof Error ? err.message : String(err)}\n`);
    process.exit(1);
  });
} else if (opts.transport === "http") {
  runHttp(opts.host, opts.port, opts.workspaceRoot, opts.readOnly).catch((err) => {
    process.stderr.write(`Fatal error: ${String(err)}\n`);
    process.exit(1);
  });
} else {
  runStdio(opts.workspaceRoot, opts.readOnly).catch((err) => {
    process.stderr.write(`Fatal error: ${String(err)}\n`);
    process.exit(1);
  });
}
