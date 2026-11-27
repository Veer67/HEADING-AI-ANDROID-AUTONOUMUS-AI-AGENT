# HEADING AI — Task Memory & Phone Automation V3

## What changed

### 1. Persistent task execution journal

`TaskExecutionStore` saves a compact task record in app-private SharedPreferences:

- Original user goal and follow-up notes
- Ordered task plan
- Completed logical steps with verification notes
- Successful and failed tool actions
- Last tool result and latest short screen summary
- Current state: running, paused, waiting for the user, completed, or cancelled

The journal is separate from chat history. Ending a Gemini response turn, reconnecting the WebSocket, or interrupting speech no longer automatically erases the active task. Explicit stop/cancel and a verified completion are the normal ways to close it. A new plan cannot overwrite an already saved active plan, and an empty plan cannot erase it.

It does not store screenshots, passwords, OTPs or typed form contents. The text screen summary and tool evidence are trimmed and passed through basic sensitive-text redaction before saving. This is a safeguard, not a guarantee that every secret format can be detected.

### 2. Plan → act → inspect → verify

For tasks with multiple meaningful steps, HEADING should:

1. Call `save_task_plan` before touching the phone.
2. Perform one concrete action at a time.
3. Inspect the new screen after each action.
4. Call `complete_task_step` only after visible verification, in the saved order.
5. Call `task_completed` only when all plan items are verified.

The native task store rejects skipped steps, completion while setup/confirmation is pending, and completion while planned items remain. A device-action budget of 25 steps prevents an uncontrolled loop; the journal remains saved when that limit is reached.

### 3. Cross-app interaction

The existing AccessibilityService/visual orchestrator remains the general UI layer. It can work in any installed app or browser page whose visible controls are exposed to Android accessibility, not just Base44. It uses screen inspection, accessible labels/bounds, taps, scrolling and editable-field text entry. Each application can expose different or incomplete accessibility information, so support is not guaranteed for every app or custom widget.

Keyboard actions now include Android-supported focus traversal (Tab/Shift+Tab and directional focus), Enter/IME submission where supported, and system navigation. This is not unrestricted physical keyboard event injection.

### 4. Optional Termux bridge

`run_termux_command` is intentionally limited to read-only diagnostics: `pwd`, `ls`, `whoami`, `uname`, `date`, `df`, `git --version`, `git status --short`, `git diff --stat`, language/runtime version checks, and `termux-info`.

It does not provide arbitrary shell execution, file deletion, package installation or unrestricted code execution. For supported Termux versions (0.109+), HEADING requests the command result through Termux's callback PendingIntent and reads the returned stdout, stderr and exit code. A timeout, missing result bundle or non-zero exit code is reported as unverified/failed—not as success. The diagnostic is run in the background and does not open an interactive terminal session.

#### User setup

1. Install and open Termux from a trusted source and complete its first-run setup.
2. In Termux, ensure `~/.termux/termux.properties` contains:

   ```properties
   allow-external-apps=true
   ```

3. In Android Settings, open **Apps → HEADING AI → Permissions → Additional permissions** and grant **Run commands in Termux environment**. Exact menu wording varies by Android build.
4. Use Termux 0.109 or newer for result callbacks. On some Android builds, background app restrictions or battery management can still delay/kill a command; HEADING must report a missing callback as unverified.

The Termux bridge is optional; ordinary AccessibilityService navigation does not depend on it. Termux documents the RUN_COMMAND permission, `allow-external-apps` property and result callback requirements in its [RUN_COMMAND Intent guide](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent).

### 5. Honest capability boundaries

HEADING must distinguish between an attempted action, a request accepted by another app, an action completed, and a result visually verified. It must never invent successful outcomes or pretend to have unrestricted phone, keyboard, website or shell access.

Some apps hide their accessibility tree, some browser controls are custom-rendered, and Android may block background launches, secure screens, account verification, permission prompts or protected actions. CAPTCHA, sign-in/MFA, payment, posting/sending/sharing, destructive deletion, sensitive permission grants and account/security changes must pause for the user whenever required. HEADING must report the last verified step and the exact blocker.

## Manual test checklist

- Start a multi-step website settings task and verify that a plan is saved before the first action.
- Complete one step, close the conversation turn, reconnect, and verify that the original goal and pending steps remain.
- Force-stop/reopen HEADING and confirm that the saved task journal is restored in the next system prompt.
- Cause a click/type failure and confirm that the step stays pending and no false completion is reported.
- Attempt to mark step 2 complete before step 1; the task store must reject it.
- Call `task_completed` with pending steps; the task store must reject it.
- Complete all steps with a successful last action and saved post-action screen summary; completion should then succeed.
- Test Enter/Tab/arrows on an accessible form and confirm unsupported controls fail safely.
- Test Termux when the package/permission/property is missing, then when configured on Termux 0.109+. Verify that stdout/stderr/exit code are returned through the callback; timeout or missing callbacks must never be described as verified success.
- Test ordinary apps beyond Base44, such as Android Settings or a browser page, only where the target UI exposes accessibility nodes.

## Build and verification status

Static source/XML checks are run for this archive, but a full Gradle build and real-device UI automation test are still required. The current environment could not download the Gradle 8.9 distribution because `services.gradle.org` DNS resolution failed; no APK build or device-level test is claimed.
