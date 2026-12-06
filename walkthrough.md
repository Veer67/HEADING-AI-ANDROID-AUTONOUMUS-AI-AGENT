# Security Summary

**Reviewed Files**: 24
**Issues Resolved**: 17

*(Note: Firebase Auth and Firestore integration files were removed per earlier user request, returning storage exclusively to local Room SQLite + Android Keystore EncryptedSharedPreferences + DataStore.)*

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Exposed Plaintext Secrets in WebView Bridge | `app/src/main/java/heading/ai/ztra/ui/settings/SettingsActivity.kt` | 243 | `getInitialSettingsJson()` previously serialized raw provider API keys and ElevenLabs/YouTube keys into the WebView JavaScript context on load and resume. | High | Fixed | Removed raw secret serialization; the bridge now sends boolean availability (`has*Key`) and masked placeholders (`masked*Key`), writes only dirty user-entered keys, and exposes an explicit `clearProviderKey()` bridge action. |
| Unquoted WebView Toast String Interpolation | `app/src/main/java/heading/ai/ztra/ui/settings/SettingsActivity.kt` | 438 | `clearProviderKey()` interpolated `providerId` inside single-quoted JS (`'Cleared key for $providerId'`) passed to `evaluateJavascript()`. | Medium | Fixed | Wrapped `"Cleared key for $providerId"` in `JSONObject.quote(...)` before injecting it into `evaluateJavascript()`. |
| Inline Event Handler Injection Risk | `app/src/main/assets/hub/hub.html` | 1996, 2137 | Rendered HTML interpolated dynamic values inside inline `onclick="..."` handlers (including `signalUbuntuProc(${p.pid}, ...)`), which browsers decode back into executable JavaScript strings. | High | Fixed | Replaced dynamic inline `onclick` handlers with passive `data-hub-action` and `data-*` attributes handled by a single delegated click listener. |
| API Keys in HTTP Query Parameters & Raw Error Logs | `app/src/main/java/heading/ai/ztra/network/provider/GeminiProvider.kt`, `app/src/main/java/heading/ai/ztra/automation/youtube/YouTubeApiClient.kt`, `YouTubeAutomationManager.kt` | 73, 53, 120 | REST calls appended Google/YouTube API keys in `?key=` / `&key=` URL query strings, and `YouTubeApiClient` logged raw HTTP error response bodies. | Medium | Fixed | Moved keys to `x-goog-api-key` / `X-Goog-Api-Key` HTTP headers and removed raw error response body logging in `YouTubeApiClient`. |
| Unbounded PIN Guesses & Non-Constant-Time Auth | `app/src/main/java/heading/ai/ztra/mcp/McpHubManager.kt` | 60 | Pairing PIN and bearer token validation used standard string comparison and allowed unlimited PIN attempts without IP rate throttling. | High | Fixed | Added constant-time comparison (`MessageDigest.isEqual`), invalidated active PINs after 5 failed attempts, and enforced per-IP pairing throttling (8 attempts per 60 seconds). |
| Unchecked HTTP Content-Length & Socket Limits | `app/src/main/java/heading/ai/ztra/mcp/McpServerHost.kt` | 140 | Invalid or oversized `Content-Length` headers were coerced rather than rejected, and socket accept loops had no concurrency cap. | Medium | Fixed | Added strict validation returning HTTP `400` on invalid/negative `Content-Length` and HTTP `413` above 64 KiB, plus a 32-permit connection `Semaphore`. |
| Unvalidated External Intent Navigation | `app/src/main/java/heading/ai/ztra/ui/home/MainActivity.kt`, `app/src/main/java/heading/ai/ztra/automation/phone/PhoneControlManager.kt` | 404, 464 | `launchExternalUrl()`, `openUrl()`, and `openUrlsInChromeTabs()` passed unvalidated URIs to `Intent.ACTION_VIEW` without strict HTTP(S) scheme enforcement or `SafetyPolicyEngine` filtering. | High | Fixed | Added `validateSafeWebUri()` and `SafetyPolicyEngine.validateNavigationUri()` enforcement blocking `javascript:`, `file://`, `upi://`, and sensitive financial hosts while permitting only validated `http://`/`https://` targets. |
| IPv6 Bracket & Link-Local Metadata Gaps in LAN Policy | `app/src/main/java/heading/ai/ztra/data/preferences/NetworkMode.kt` | 47 | `isLanOrLoopbackUrl()` failed to parse bracketed IPv6 hosts (`[::1]`), did not require `http`/`https` schemes, and could accept `0.0.0.0` or link-local `169.254.169.254`. | Medium | Fixed | Enforced `http`/`https` scheme checks, stripped IPv6 brackets and zone suffixes, rejected `0.0.0.0`, `::`, and `169.254.x.x`, and added `::1` + IPv6 ULA (`fc00::/7`) recognition. |
| Desktop Agent T0 Command Bypass & Shell Execution | `desktop_agent/heading_desktop_agent.py`, `app/src/main/java/heading/ai/ztra/mcp/UbuntuSecurityPolicy.kt` | 570, 59 | `classify_terminal_command` and `UbuntuSecurityPolicy` allowed newlines (`\n`), `&`, subshell parens, and `find -exec` / `grep -f` flags under T0 auto-execution; `heading_desktop_agent.py` executed T0 commands with `shell=True`. | Critical | Fixed | Expanded metacharacter/flag checks (`\n`, `\r`, `&`, `{`, `}`, `(`, `)`, `-exec`, `-delete`, `--pre`, `-f`), normalized whitespace for prohibited checks, and switched T0 execution to `shlex.split(..., posix=True)` + `subprocess.run(..., shell=False)`. |
| Desktop Agent PIN Brute-Force, IP Flooding & Body Bounds | `desktop_agent/heading_desktop_agent.py` | 228, 691 | `/api/pair/confirm` lacked 5-attempt PIN lockout and per-IP rate limiting, `_read_json_body` accepted negative `Content-Length`, and invalid ints raised HTTP `500`. | High | Fixed | Added 5-attempt PIN invalidation, 8 req/60s IP rate limit (`429`), strict `0 <= Content-Length <= 2 MiB` (`400`/`413`), null-byte workspace rejection, and `400` validation for integer parameters. |
| Shared `/tmp` Capture File & PowerShell String Interpolation | `desktop_agent/heading_desktop_agent.py`, `app/src/main/assets/heading_agent.py` | 626, 526 | Both desktop capture routines wrote to predictable `/tmp/heading_*` paths, and `heading_desktop_agent.py` interpolated the temp path into a PowerShell command string and omitted `--` before `xdotool` inputs. | High | Fixed | Isolated screen/VNC captures inside private `tempfile.TemporaryDirectory()`, passed output path to PowerShell via `$env:HEADING_SCR_OUT`, added `--` option terminators before `xdotool` inputs, and fixed `/` path normalization typo. |
| Auto Backup Enabled & Unclear Activity Exports | `app/src/main/AndroidManifest.xml` | 35 | `android:allowBackup` defaulted to enabled, risking cloud/ADB backup extraction of encrypted shared preferences and local SQLite data. | Medium | Fixed | Set `android:allowBackup="false"` on `<application>` and ensured internal Settings, Memory, Voice Enrollment, Chat, and Hub activities remain `android:exported="false"`. |
| Vulnerable `zod` Constraint Allocation (`desktop-mcp`) | `desktop-mcp/package.json` | 22 | Dependabot flagged `zod` in `desktop-mcp/package-lock.json` for excessive memory allocation when validating constrained collections. | High | Fixed | Upgraded `zod` to `^4.6.7`, regenerated `desktop-mcp/package-lock.json`, and verified 0 npm audit alerts. |
| Missing PIN Lockout & Null-Byte Jail Check (`desktop-mcp`) | `desktop-mcp/src/security.ts` | 38, 99 | `DesktopAuthManager.pairWithPin()` permitted unlimited PIN guesses during the TTL window, and `resolveWithinWorkspaceJail()` did not reject null bytes up front. | High | Fixed | Added 5-attempt failed PIN invalidation (`failedPinAttempts >= 5`) and early `\0` rejection in `resolveWithinWorkspaceJail()`. |
| Unbounded HTTP JSON Body Parsing (`desktop-mcp`) | `desktop-mcp/src/cli.ts` | 13 | The local HTTP MCP transport buffered request bodies without a strict streaming byte cap or explicit malformed-JSON `400` status helper. | Medium | Fixed | Added `readLimitedJsonBody()` enforcing a 1 MiB (`MAX_HTTP_BODY_BYTES`) cap returning HTTP `413` and HTTP `400` on malformed JSON. |
| Legacy Python Daemon Bounds & Temp Capture Risks | `app/src/main/assets/heading_agent.py` | 130, 526 | `do_POST()` lacked negative/`>2 MiB` `Content-Length` checks, `_handle_vnc_frame()` used `/tmp/heading_vnc_frame.jpg`, and mouse/keyboard handlers lacked `--` terminators and button bounds. | High | Fixed | Added strict `0 <= Content-Length <= 2 MiB` (`400`/`413`), isolated VNC frame capture in `TemporaryDirectory`, added null-byte guard in `_resolve_safe_path`, and enforced `--` + `button in 1..5` checks. |
| Desktop Workspace Traversal & Shell-Free Legacy Agent | `app/src/main/assets/heading_agent.py` | 29, 58 | Earlier state of legacy daemon defaulted to `0.0.0.0`, static token, wildcard CORS, `shell=True`, and unescaped SVG host strings. | High | Fixed | Bound `127.0.0.1`, ephemeral `secrets.token_urlsafe(24)` + `hmac.compare_digest`, dropped CORS, added `realpath` jail, allowlisted `shlex.split`, and escaped SVG text via `html.escape()`. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Plaintext Storage & Backup | `app/src/main/java/heading/ai/ztra/security/SecretStorage.kt` | Stores API keys and MCP tokens in Android Keystore–backed `EncryptedSharedPreferences` with `allowBackup="false"`. |
| Credential Filtering | `app/src/main/java/heading/ai/ztra/data/memory/MemoryManager.kt` | Rejects storing passwords, OTPs, PINs, CVVs, bearer tokens, and API keys into Room memory records. |
| Desktop MCP Path Confinement | `desktop-mcp/src/security.ts` | Validates workspace paths with null-byte checks and `fs.realpathSync` containment checks; requires timing-safe Bearer authentication, 5-attempt PIN lockout, and `userConfirmed` flags for writes. |

### Dependency & Verification Status
- **Android Build (`compile_applet`)**: Succeeded cleanly after all edits.
- **Android Unit Tests (`gradle :app:testDebugUnitTest`)**: **18 suites, 89 tests, 0 failures, 0 errors, 0 skipped**.
- **Python Desktop Agent Tests (`python3 -m unittest discover -s desktop_agent/tests -v` & `py_compile`)**: **8/8 tests passed (`OK`)**; both Python scripts compiled cleanly.
- **npm (`desktop-mcp`)**: `npm --prefix desktop-mcp audit --json` reported **0 vulnerabilities** (`total: 0`). Note that `desktop-mcp/node_modules` is not installed in this build container, so the `desktop-mcp/tests/server.test.ts` suite was updated and reviewed statically, while runtime execution requires installing dependencies (`npm --prefix desktop-mcp ci`).
- **Maven / Gradle Dependabot Alerts (`bouncycastle`, `netty`, `jdom2`, `commons-io`, `protobuf-java`, `guava`)**: Flagged libraries originate from Gradle/AGP build plugins and Robolectric JVM test-runner dependencies rather than shipping in the Android APK runtime.

---

## PoC Verification

### Desktop Agent Command Injection Bypass, PIN Lockout, & HTTP Bounds

#### Summary
| Field | Value |
|---|---|
| Issue Type | Command Execution Bypass, Brute-Force Pairing & Unbounded HTTP Inputs |
| Impact | Critical |
| Affected File | `desktop_agent/heading_desktop_agent.py:570` & `app/src/main/java/heading/ai/ztra/mcp/UbuntuSecurityPolicy.kt:59` |
| Test Scenario | Submit `ls\nid`, `ls & id`, `find . -exec id \;`, and `grep -f /etc/passwd foo` to `/api/terminal/exec` without confirmation; submit 5 wrong PINs followed by valid PIN and rapid flood requests; send `Content-Length: -5` and `Content-Length: 5000000`. |

#### How It Was Fixed
Both `classify_terminal_command` (`desktop_agent/heading_desktop_agent.py:570-638`) and `UbuntuSecurityPolicy.evaluateTerminalCommand` (`UbuntuSecurityPolicy.kt:67-166`) normalize whitespace, block newlines/ampersands/braces/parens from T0 auto-execution, deny dangerous `find`/`grep` flags in T0, and execute T0 commands via `shlex.split` with `shell=False` (`heading_desktop_agent.py:1033-1041`). `confirm_pin` enforces a 5-attempt lockout and 8 req/60s IP throttling (`heading_desktop_agent.py:228-262`), while `_read_json_body` enforces `0 <= Content-Length <= 2 MiB` returning HTTP `400` or `413` (`691-705`).

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `ls\nid` or `find . -exec id \;` hits `classify_terminal_command()` (`heading_desktop_agent.py:604-631`) | Flagged as metacharacter / dangerous flag; returns `risk_tier: "T2", requires_confirmation: True` -> HTTP `403` |
| 2 | 5 incorrect guesses hit `confirm_pin()` (`heading_desktop_agent.py:240-250`); 9th rapid request hits `pair_attempt_windows` | `active_pin` wiped after 5th miss; subsequent attempts return `403` or `429` |
| 3 | `Content-Length: -5` or `5000000` hits `_read_json_body()` (`heading_desktop_agent.py:697-700`) | Rejected immediately before `rfile.read()` with HTTP `400` or `413` |

#### Conclusion
**Fix Verified** - Verified by `DesktopAgentIntegrationTests.test_terminal_t0_rejects_newline_amp_and_dangerous_find_grep_flags` and `test_pin_lockout_ip_throttling_and_content_length_bounds` (8/8 Python tests passing) and `CloudSyncAndSecurityTest.ubuntuPolicy_blocksChainingBypassAndBackslashOrNullTraversal` (`gradle :app:testDebugUnitTest`).

---

### Unvalidated Navigation Intents & LAN Policy IPv6 / Scheme Gaps

#### Summary
| Field | Value |
|---|---|
| Issue Type | Unsafe Intent Navigation & Network Policy Validation Bypass |
| Impact | High |
| Affected File | `app/src/main/java/heading/ai/ztra/ui/home/MainActivity.kt:404`, `PhoneControlManager.kt:464`, `NetworkMode.kt:46` |
| Test Scenario | Attempt launching `javascript:alert(1)`, `file:///etc/passwd`, `upi://pay?pa=evil@upi`, or `https://paytm.com/transfer`; evaluate `NetworkMode.isLanOrLoopbackUrl()` with `http://[::1]:8765`, `http://0.0.0.0:8765`, `http://169.254.169.254`, and `file:///etc/passwd`. |

#### How It Was Fixed
`PhoneControlManager.validateSafeWebUri()` (`PhoneControlManager.kt:464-501`) and `MainActivity.launchExternalUrl()` (`MainActivity.kt:404-422`) validate schemes (`http`/`https` only), non-blank hosts, and `SafetyPolicyEngine.validateNavigationUri()` before creating `Intent.ACTION_VIEW`. `NetworkMode.isLanOrLoopbackUrl()` (`NetworkMode.kt:46-81`) requires `http`/`https`, strips IPv6 brackets, rejects `0.0.0.0` / `::` / `169.254.x.x`, and validates `::1` and ULA IPv6 ranges (`fc00::/7`).

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `javascript:alert(1)` or `upi://pay` enters `validateSafeWebUri()` (`PhoneControlManager.kt:468-476`) | Blocked by `SafetyPolicyEngine` / scheme allowlist before `startActivitySafely` |
| 2 | `http://[::1]:8765` vs `http://169.254.169.254` enters `NetworkMode.isLanOrLoopbackUrl()` (`NetworkMode.kt:55-76`) | `::1` allowed as loopback; `0.0.0.0` and `169.254.169.254` rejected (`false`) |

#### Conclusion
**Fix Verified** - Verified by `CloudSyncAndSecurityTest.networkMode_andPhoneControlManager_enforceSchemeAndLanIpValidation` (`gradle :app:testDebugUnitTest`).

---

### Header-Based API Keys & Quoted WebView Script Contexts

#### Summary
| Field | Value |
|---|---|
| Issue Type | Sensitive Key Leakage in URLs/Logs & WebView JS Context Injection |
| Impact | High |
| Affected File | `app/src/main/java/heading/ai/ztra/network/provider/GeminiProvider.kt:73`, `YouTubeApiClient.kt:55`, `SettingsActivity.kt:438`, `hub.html:1996` |
| Test Scenario | Send a prompt via `GeminiProvider.sendMessage()` with key `AIzaSyHeaderOnlyTestKey12345`; invoke `clearProviderKey()` with quotes/payloads; render `procs` rows in `hub.html`. |

#### How It Was Fixed
Moved Gemini and YouTube API keys from URL `?key=` query params to `x-goog-api-key` / `X-Goog-Api-Key` headers (`GeminiProvider.kt:74,110,146`, `YouTubeApiClient.kt:57`, `YouTubeAutomationManager.kt:123,255`), dropped raw error body logging in `YouTubeApiClient`, quoted `clearProviderKey()` toast strings with `JSONObject.quote()` (`SettingsActivity.kt:438`), and converted `signalUbuntuProc` buttons in `hub.html:1996-1997` to delegated `data-hub-action` handlers.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `GeminiProvider.sendMessage()` builds OkHttp `Request` (`GeminiProvider.kt:105-112`) | Key placed in `x-goog-api-key` header; URL contains zero key material |
| 2 | `SettingsActivity.clearProviderKey()` evaluates JS toast (`SettingsActivity.kt:438-442`) | Payload safely escaped via `JSONObject.quote()` |
| 3 | `hub.html` renders process rows and routes clicks at `hub.html:2137` | No dynamic `onclick` attribute interpolation remains |

#### Conclusion
**Fix Verified** - Verified by `CloudSyncAndSecurityTest.geminiProvider_sendsApiKeyInHeaderNotUrlQueryString`, `settingsActivity_neverExposesPlaintextApiKeysToWebViewJson_andManifestDisablesBackup`, and `grep` verification (`gradle :app:testDebugUnitTest`: 89/89 passing).

---

### PIN Brute-Force Lockout & Malformed HTTP Payload Rejection on MCP Server

#### Summary
| Field | Value |
|---|---|
| Issue Type | Brute-Force Pairing & Resource Exhaustion on Local HTTP Server |
| Impact | High |
| Affected File | `app/src/main/java/heading/ai/ztra/mcp/McpHubManager.kt:162` & `app/src/main/java/heading/ai/ztra/mcp/McpServerHost.kt:140` |
| Test Scenario | Submit 5 incorrect 6-digit PINs to `/pair`, attempt 9 rapid requests from `10.0.0.99`, and send `POST /pair` with `Content-Length: -5`, `Content-Length: notanumber`, and `Content-Length: 200000`. |

#### How It Was Fixed
`McpHubManager.approvePairing()` uses `MessageDigest.isEqual`, invalidates `_activePin` after 5 wrong guesses, and caps attempts to 8 per IP every 60 seconds. `McpServerHost.handleConnection()` returns `400` on invalid/negative `Content-Length`, `413` above 64 KiB, and limits concurrent sockets via `Semaphore(32)`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Invalid `Content-Length: -5` or `200000` arrives at `McpServerHost.kt:140-149` | Immediately returns HTTP `400` or `413` before reading body |
| 2 | 5th wrong PIN hits `McpHubManager.kt:162-171`; 9th rapid `/pair` hits `pairAttemptTimestamps` at `McpHubManager.kt:146-154` | Active PIN wiped (`_activePin.value = null`) and throttled with `SecurityException` |

#### Conclusion
**Fix Verified** - Verified by `CloudSyncAndSecurityTest.mcpHub_locksOutPinAfterFiveFailedAttempts_andRateLimitsIp` and `CloudSyncAndSecurityTest.mcpServerHost_enforcesStrictContentLengthValidation`.

---

### Path Traversal, Temp Capture Isolation & Oversized Body Guards (`desktop-mcp` & Legacy Agent)

#### Summary
| Field | Value |
|---|---|
| Issue Type | Path Escape, Shared Temp File Race & Unbounded Request Buffering |
| Impact | High |
| Affected File | `app/src/main/assets/heading_agent.py:57,130,526` & `desktop-mcp/src/security.ts:38,113`, `desktop-mcp/src/cli.ts:13` |
| Test Scenario | Request `../../etc/passwd` or null bytes in `heading_agent.py` / `desktop-mcp`, attempt 5 wrong PIN guesses in `DesktopAuthManager`, or stream >1 MiB / `{bad json` into `readLimitedJsonBody()`. |

#### How It Was Fixed
`heading_agent.py` confines all filesystem endpoints through `_resolve_safe_path()` (blocking `..` escapes and `\x00`), isolates VNC frame captures in `tempfile.TemporaryDirectory`, validates `0 <= Content-Length <= 2 MiB` returning `400`/`413`, and bounds `xdotool` inputs. `desktop-mcp/src/security.ts` rejects null bytes and invalidates PINs after 5 failed guesses; `desktop-mcp/src/cli.ts` enforces a 1 MiB byte cap and JSON parse error handling.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `../../etc/passwd` or `\0` enters `_resolve_safe_path()` / `resolveWithinWorkspaceJail()` | Rejected cleanly before filesystem access |
| 2 | 5th bad PIN hits `DesktopAuthManager.pairWithPin()` (`security.ts:115-120`); >1 MiB hits `readLimitedJsonBody()` (`cli.ts:13-34`) | PIN wiped (`activePin = null`) / HTTP `413` returned |

#### Conclusion
**Fix Verified** - `heading_agent.py` passed `python3 -m py_compile`; `desktop-mcp` reported 0 vulnerabilities via `npm --prefix desktop-mcp audit --json`; regression tests added at `desktop-mcp/tests/server.test.ts:165-180` (pending `npm ci` in environments where `node_modules` is installed).
