#!/usr/bin/env node
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import crypto from "node:crypto";
import http from "node:http";
import path from "node:path";
import { DesktopAuthManager } from "./security.js";
import { createHeadingDesktopMcpServer } from "./server.js";

function parseArgs(argv: string[]): {
  transport: "stdio" | "http";
  port: number;
  host: string;
  workspaceRoot: string;
  readOnly: boolean;
} {
  let transport: "stdio" | "http" = "stdio";
  let port = 3847;
  let host = "127.0.0.1";
  let workspaceRoot = process.env.HEADING_WORKSPACE || process.cwd();
  let readOnly = false;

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
    }
  }
  return { transport, port, host, workspaceRoot, readOnly };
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

      const chunks: Buffer[] = [];
      for await (const chunk of req) {
        chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
      }
      const rawBody = Buffer.concat(chunks).toString("utf8");
      const parsedBody = rawBody ? JSON.parse(rawBody) : undefined;
      await transport.handleRequest(req, res, parsedBody);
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
if (opts.transport === "http") {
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
