# HEADING AI — Phone, Browser & Termux Automation Setup

## Enable Android UI automation

1. Install the HEADING APK built from this source.
2. Open Android **Settings → Accessibility → Installed apps / Downloaded apps → HEADING** and enable the HEADING Accessibility Service.
3. Grant ordinary runtime permissions only for features you intend to use.
4. Keep the target app visible and the phone unlocked while a UI task runs. The visual/accessibility engine inspects the current screen between actions.

## How multi-step tasks should run

For a task such as “open Chrome, open my existing Base44 tab, change the requested setting, save it, and verify it”, HEADING should save an ordered task plan first, then work one action at a time:

`Plan → inspect → act → wait → inspect → verify step → next step → final verification`

The original goal, plan, completed steps, last result and screen summary are saved separately from the chat transcript. Normal response turn completion and WebSocket reconnects do not erase the task. A failed step stays pending. HEADING must not ask you to repeat the entire command just because the conversation turn ended.

## Cross-app and website coverage

The UI layer is generic, not Base44-only. It can attempt interactions in any app or site with accessible visible controls. Support still depends on what the app exposes to Android AccessibilityService. Apps with custom-rendered controls, secure windows, sign-in challenges or incomplete accessibility labels may need manual input.

Supported keyboard actions include `enter`, `tab`, `shift+tab`, directional focus movement, `back`, `home`, `recents`, and `notifications` where the focused control exposes those actions. This does not equal arbitrary hardware-key injection into every app.

## Optional Termux bridge (read-only diagnostics)

The native bridge intentionally permits only a small read-only diagnostic allowlist. It does not run arbitrary shell scripts, install packages or edit/delete files.

1. In Termux, make sure the file `~/.termux/termux.properties` contains:

   ```properties
   allow-external-apps=true
   ```

2. In Android Settings, open **Apps → HEADING AI → Permissions → Additional permissions** and grant **Run commands in Termux environment**.
3. Use Termux 0.109 or newer for command-result callbacks.
4. Use `run_termux_command` only for the allowlisted read-only diagnostics described in `TASK_AUTOMATION_V3.md`.
5. HEADING captures stdout, stderr and exit code through Termux's result callback. If the callback times out or is missing, the result is unverified; HEADING must not invent output.

The bridge runs background diagnostics; it does not open an interactive Termux session or grant general shell/file-editing access.

Termux's official RUN_COMMAND integration reference: https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent

## Important limits

- This is not unrestricted control of every Android app. It depends on the Accessibility Service being enabled, permissions, and the target app exposing accessible UI.
- Android restrictions may block background launches or secure-screen interaction.
- Some dialogs, custom controls, CAPTCHA, account verification and MFA require manual action.
- HEADING must pause before purchases, payments, destructive deletion, sending/posting/sharing, sensitive permission grants, or account/security changes when confirmation is needed.
- HEADING must never claim completion until it has a successful action result and fresh verification evidence (visible UI state for app/site changes, or actual captured output and exit code for the limited Termux diagnostics).
- The project ZIP contains source code, not a tested APK. Build and test it on your own device before relying on automation.
