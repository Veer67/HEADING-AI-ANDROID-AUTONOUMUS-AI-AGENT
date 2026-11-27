package heading.ai.ztra.automation.termux

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Optional, explicit bridge to the user's Termux install.
 * This version runs only allowlisted read-only diagnostics and captures the real
 * RUN_COMMAND result bundle. It is not an unrestricted shell or file editor.
 */
object TermuxCommandBridge {
    data class Result(
        val success: Boolean,
        val message: String,
        val requiresSetup: Boolean = false,
        val stdout: String = "",
        val stderr: String = "",
        val exitCode: Int? = null
    )

    const val EXTRA_EXECUTION_ID = "heading_termux_execution_id"
    const val EXTRA_RESULT_BUNDLE = "result"
    const val EXTRA_STDOUT = "stdout"
    const val EXTRA_STDERR = "stderr"
    const val EXTRA_EXIT_CODE = "exitCode"
    const val EXTRA_TERMUX_ERROR = "err"
    const val EXTRA_ERROR_MESSAGE = "errmsg"
    const val MAX_CAPTURED_OUTPUT_CHARS = 6000

    private const val TERMUX_PACKAGE = "com.termux"
    private const val RUN_PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val HOME = "/data/data/com.termux/files/home"
    private const val PREFIX_BIN = "/data/data/com.termux/files/usr/bin/"
    private const val RESULT_TIMEOUT_SECONDS = 30L

    private val nextExecutionId = AtomicInteger(3000)
    private val pendingResults = ConcurrentHashMap<Int, CompletableFuture<Result>>()

    private val allowedCommands = setOf(
        "pwd", "ls", "whoami", "uname", "date", "df", "git",
        "python", "python3", "node", "npm", "pip", "termux-info"
    )

    fun deliverResult(executionId: Int, result: Result) {
        pendingResults.remove(executionId)?.complete(result)
    }

    fun runReadOnly(
        context: Context,
        command: String,
        arguments: List<String> = emptyList(),
        workingDirectory: String = "~"
    ): Result {
        val cleanCommand = command.trim().lowercase()
        if (cleanCommand !in allowedCommands) {
            return Result(false, "Command '$command' is not in HEADING's read-only Termux allowlist. No command was run.")
        }
        if (arguments.size > 8 || arguments.any { !isSafeArgument(it) }) {
            return Result(false, "Arguments were rejected by the Termux safety filter. No command was run.")
        }
        if (!isAllowedInvocation(cleanCommand, arguments)) {
            return Result(false, "This command/argument combination is not enabled in the read-only Termux bridge.")
        }
        val workDir = normalizeWorkingDirectory(workingDirectory)
            ?: return Result(false, "Working directory must be inside Termux home and cannot contain parent-directory traversal.")

        val installed = try {
            context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
        if (!installed) return Result(false, "Termux is not installed or is not visible to HEADING.", true)

        val permissionGranted = try {
            context.checkSelfPermission(RUN_PERMISSION) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        if (!permissionGranted) {
            return Result(false, "Grant HEADING the 'Run commands in Termux environment' permission in Android App permissions, then retry.", true)
        }

        val executionId = nextExecutionId.incrementAndGet()
        val resultFuture = CompletableFuture<Result>()
        pendingResults[executionId] = resultFuture

        val callbackIntent = Intent(context, TermuxCommandResultService::class.java)
            .putExtra(EXTRA_EXECUTION_ID, executionId)
        val pendingIntentFlags = PendingIntent.FLAG_ONE_SHOT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val callbackPendingIntent = try {
            PendingIntent.getService(context, executionId, callbackIntent, pendingIntentFlags)
        } catch (e: Exception) {
            pendingResults.remove(executionId)
            return Result(false, "Could not prepare the Termux result callback: ${e.message ?: "unknown Android error"}.")
        }

        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH", PREFIX_BIN + cleanCommand)
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arguments.toTypedArray())
            putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
            putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", callbackPendingIntent)
            putExtra("com.termux.RUN_COMMAND_LABEL", "HEADING read-only diagnostic")
            putExtra("com.termux.RUN_COMMAND_DESCRIPTION", "A read-only diagnostic command requested by the user through HEADING AI.")
        }

        return try {
            val component = context.startService(intent)
            if (component == null) {
                pendingResults.remove(executionId)
                Result(false, "Android did not resolve Termux's RUN_COMMAND service. Check the installed Termux build and setup.", true)
            } else {
                try {
                    resultFuture.get(RESULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                } catch (_: TimeoutException) {
                    Result(
                        false,
                        "Termux accepted the command request, but no result callback arrived within ${RESULT_TIMEOUT_SECONDS}s. Output and completion are unverified. Check Termux version (0.109+) and its RUN_COMMAND setup."
                    )
                }
            }
        } catch (e: SecurityException) {
            Result(false, "Termux rejected the request. Check RUN_COMMAND permission and allow-external-apps=true in Termux settings.", true)
        } catch (e: Exception) {
            Result(false, "Could not run the Termux diagnostic: ${e.message ?: "unknown Android error"}.")
        } finally {
            pendingResults.remove(executionId)
        }
    }

    private fun isAllowedInvocation(command: String, args: List<String>): Boolean = when (command) {
        "pwd", "whoami", "date", "termux-info" -> args.isEmpty()
        "uname" -> args.isEmpty() || args == listOf("-a")
        "df" -> args.isEmpty() || args == listOf("-h")
        "ls" -> args.size <= 4 && args.all { it == "-a" || it == "-l" || it == "-la" || it == "-al" || isSafeRelativePath(it) }
        "git" -> args == listOf("--version") || args == listOf("status", "--short") || args == listOf("diff", "--stat")
        "python", "python3", "node", "npm", "pip" -> args == listOf("--version") || args == listOf("-V")
        else -> false
    }

    private fun isSafeArgument(value: String): Boolean {
        if (value.isBlank() || value.length > 180) return false
        return value.none { it == '\u0000' || it == '\n' || it == '\r' || it == ';' || it == '|' || it == '&' || it == '$' || it == '`' || it == '>' || it == '<' }
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.startsWith("/") || path.contains("..") || path.startsWith("~")) return false
        return path.matches(Regex("[A-Za-z0-9._/-]{1,120}"))
    }

    private fun normalizeWorkingDirectory(path: String): String? {
        val clean = path.trim().ifBlank { "~" }
        if (clean == "~" || clean == HOME) return HOME
        if (clean.startsWith("~/") && !clean.contains("..") && clean.none { it == '\n' || it == '\r' || it == ';' || it == '|' || it == '&' }) {
            return "$HOME/${clean.removePrefix("~/").trimStart('/')}"
        }
        return null
    }
}
