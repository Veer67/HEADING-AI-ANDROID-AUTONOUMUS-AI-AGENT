import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import { execFile } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { promisify } from "node:util";
import { z } from "zod";
import {
  resolveWithinWorkspaceJail,
  sha256Hex,
  validatePreviewCommand
} from "./security.js";

const execFileAsync = promisify(execFile);

export interface DesktopMcpOptions {
  workspaceRoot: string;
  allowWriteTools?: boolean;
}

export function createHeadingDesktopMcpServer(options: DesktopMcpOptions): McpServer {
  const workspaceRoot = path.resolve(options.workspaceRoot);
  if (!fs.existsSync(workspaceRoot)) {
    fs.mkdirSync(workspaceRoot, { recursive: true });
  }

  const server = new McpServer({
    name: "@heading-ai/desktop-mcp",
    version: "1.9.15"
  });

  server.registerTool(
    "heading_system_info",
    {
      title: "Measured Workstation System Info",
      description: "Read measured host OS platform, architecture, CPU cores, free/total RAM, and uptime.",
      inputSchema: {}
    },
    async () => {
      const info = {
        platform: os.platform(),
        release: os.release(),
        arch: os.arch(),
        cpus: os.cpus().length,
        totalRamMb: Math.round(os.totalmem() / (1024 * 1024)),
        freeRamMb: Math.round(os.freemem() / (1024 * 1024)),
        uptimeSec: Math.round(os.uptime()),
        workspaceRoot
      };
      return {
        content: [{ type: "text", text: JSON.stringify(info, null, 2) }]
      };
    }
  );

  server.registerTool(
    "heading_workspace_list",
    {
      title: "List Authorized Workspace Files",
      description: "List files inside the jailed workspace directory (blocks path escapes and secret files).",
      inputSchema: {
        relativePath: z.string().optional().default(".")
      }
    },
    async ({ relativePath }) => {
      const targetDir = resolveWithinWorkspaceJail(workspaceRoot, relativePath);
      const entries = fs.readdirSync(targetDir, { withFileTypes: true })
        .filter((d) => !d.name.startsWith(".env") && d.name !== ".git")
        .slice(0, 200)
        .map((d) => {
          const full = path.join(targetDir, d.name);
          const stat = fs.statSync(full);
          return {
            name: d.name,
            isDirectory: d.isDirectory(),
            sizeBytes: d.isDirectory() ? 0 : stat.size
          };
        });
      return {
        content: [{ type: "text", text: JSON.stringify({ directory: targetDir, entries }, null, 2) }]
      };
    }
  );

  server.registerTool(
    "heading_workspace_read",
    {
      title: "Read Authorized Workspace File",
      description: "Read up to 32 KB of UTF-8 text from a file strictly inside the workspace jail.",
      inputSchema: {
        relativePath: z.string().min(1)
      }
    },
    async ({ relativePath }) => {
      const targetFile = resolveWithinWorkspaceJail(workspaceRoot, relativePath);
      if (!fs.existsSync(targetFile) || fs.statSync(targetFile).isDirectory()) {
        throw new Error(`File not found: ${relativePath}`);
      }
      const raw = fs.readFileSync(targetFile, "utf8").slice(0, 32768);
      return {
        content: [{ type: "text", text: raw }]
      };
    }
  );

  server.registerTool(
    "heading_workspace_write",
    {
      title: "Write Authorized Workspace File",
      description: "Write UTF-8 text inside the workspace jail and verify SHA-256 read-back (requires userConfirmed=true).",
      inputSchema: {
        relativePath: z.string().min(1),
        content: z.string(),
        userConfirmed: z.boolean().default(false)
      }
    },
    async ({ relativePath, content, userConfirmed }) => {
      if (options.allowWriteTools === false) {
        throw new Error("Write tools are disabled by server read-only policy.");
      }
      if (!userConfirmed) {
        throw new Error("Explicit confirmation (userConfirmed=true) is required before writing workspace files.");
      }
      const targetFile = resolveWithinWorkspaceJail(workspaceRoot, relativePath);
      fs.mkdirSync(path.dirname(targetFile), { recursive: true });
      fs.writeFileSync(targetFile, content, "utf8");
      const verify = fs.readFileSync(targetFile, "utf8");
      const hash = sha256Hex(verify);
      if (hash !== sha256Hex(content)) {
        throw new Error("Post-write SHA-256 verification failed.");
      }
      return {
        content: [
          {
            type: "text",
            text: JSON.stringify({
              status: "verified",
              path: path.relative(workspaceRoot, targetFile),
              bytes: Buffer.byteLength(content, "utf8"),
              sha256Prefix: hash.slice(0, 12)
            })
          }
        ]
      };
    }
  );

  server.registerTool(
    "heading_command_preview",
    {
      title: "Run Allowlisted Read-Only Diagnostic Command",
      description: "Execute strictly allowlisted non-destructive diagnostic commands (e.g. git status, pwd, node -v).",
      inputSchema: {
        command: z.string().min(1)
      }
    },
    async ({ command }) => {
      const check = validatePreviewCommand(command);
      if (!check.allowed) {
        throw new Error(check.reason);
      }
      const parts = command.trim().split(/\s+/);
      const bin = parts[0];
      const args = parts.slice(1);
      const { stdout, stderr } = await execFileAsync(bin, args, {
        cwd: workspaceRoot,
        timeout: 8000,
        maxBuffer: 1024 * 256
      });
      return {
        content: [{ type: "text", text: (stdout || stderr || "(empty output)").trim() }]
      };
    }
  );

  server.registerResource(
    "desktop-status",
    "heading://desktop/status",
    {
      title: "HEADING Desktop MCP Status",
      description: "Current host platform, memory, and workspace jail policy",
      mimeType: "application/json"
    },
    async (uri) => ({
      contents: [
        {
          uri: uri.href,
          text: JSON.stringify({
            server: "@heading-ai/desktop-mcp",
            version: "1.9.15",
            platform: os.platform(),
            workspaceRoot,
            allowWriteTools: options.allowWriteTools !== false
          }, null, 2)
        }
      ]
    })
  );

  server.registerPrompt(
    "heading_security_brief",
    {
      title: "HEADING Security & Boundary Brief",
      description: "Summarize active workspace jail boundaries and MCP tool scopes."
    },
    async () => ({
      messages: [
        {
          role: "user",
          content: {
            type: "text",
            text: `Inspect workspace '${workspaceRoot}' using heading_workspace_list and confirm no secret files are exposed.`
          }
        }
      ]
    })
  );

  return server;
}
