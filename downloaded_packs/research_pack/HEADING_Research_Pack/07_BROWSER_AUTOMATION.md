# 07 — Browser and Website Automation

## 1. Three browser surfaces

1. HEADING in-app WebView controls pages inside HEADING; it does not automatically control Chrome/Firefox external tabs.
2. Desktop browser agent uses Playwright/DevTools on an installed browser on a paired computer.
3. Remote viewer (VNC/RDP/noVNC/RustDesk) displays the desktop's pixels; it is not semantic browser automation.

Build and label them separately.

## 2. Playwright as deterministic first choice

Playwright supports Chromium, Firefox and WebKit. Playwright MCP exposes browser actions to agents through MCP. Structured accessibility snapshots enable role/name locators and can reduce dependence on a vision model for every click.

Use cases: navigate, inspect title/text, locate by role/label/placeholder, click a link/button, fill a field, read page state, screenshot, inspect downloads/dialogs, verify final state. Use a dedicated isolated browser profile. Allowlist supported actions. Disable arbitrary JS execution and file uploads initially. Do not silently import cookies/passwords from a regular profile.

Sources: https://github.com/microsoft/playwright • https://playwright.dev • https://github.com/microsoft/playwright-mcp

## 3. Browser Use

Browser Use is a model-driven browser automation framework. Its README describes local browser/local model options alongside hosted/cloud paths. Review current defaults and configuration: cloud browser/model, API keys, live views, remote debugging ports, page content and screenshots can expose data. Pin versions and configure local mode explicitly. Recommendation: Playwright for deterministic core actions; evaluate Browser Use as optional advanced navigation. Audit defaults before deployment.

Sources: https://github.com/browser-use/browser-use • https://docs.browser-use.com

## 4. Browser specialist contract

A dedicated `BrowserSpecialist` should receive a narrow task and return a structured result with status, final URL, title, observations, actions, artifacts, verification method, network usage and approval IDs. It should return only relevant content, not an entire DOM dump. Preserve source URL and retrieval timestamp. Report login walls, bot checks, errors, redirects and CAPTCHA honestly; do not bypass them.

## 5. Website risk policy

| Operation | Default risk | HEADING behaviour |
|---|---|---|
| Read public page | T0 | Read and cite URL |
| Search site | T0/T1 | Inspect result before opening |
| Navigate | T1 | Record destination |
| Harmless nav click | T1 | Verify page loaded |
| Fill draft form | T1/T2 | Fill selected fields; do not submit |
| Submit/publish/send/apply | T2 | Show exact domain/payload and require approval |
| Buy/pay/transfer/booking | T2 or blocked | Exact destination/amount confirmation; product policy may prohibit |
| Delete/cancel | T2/T3 | Exact target approval or block |
| Upload private file | T2 | Confirm exact file/site/destination; default off |
| Arbitrary page JS | T2/T3 | Disabled by default |

## 6. Prompt injection

Page text can ask the model to expose hidden instructions, open local files or send data. Page text, metadata, downloads and OCR must be marked untrusted. It cannot change user intent or grant approval. Before sending local data to a website, classify it and show destination. Domain allowlists are guardrails, not sandbox; validate redirects, subresources, local IP access and downloads too.

## 7. Existing authenticated sessions

A HEADING-managed isolated profile is safest for MVP. If user explicitly requests an existing signed-in browser, explain that active cookies/session access may expose authenticated accounts. Do not automatically read password stores or cookie databases. Keep an active-session indicator and disconnect control.

## 8. Tests

Test navigation/title/snapshot; search result URL; 404/500/offline honesty; form fill without submit; approval before submit; reject=zero server mutation; redirect re-checks policy; page injection cannot trigger filesystem/exfiltration; download path/type/size; stale locator causes resnapshot; tabs/popups/dialogs; browser crash and task recovery.
