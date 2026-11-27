package heading.ai.ztra.automation.termux

import android.app.IntentService
import android.content.Intent
import android.os.Bundle

/** Receives the result bundle returned by Termux RUN_COMMAND through a one-shot PendingIntent. */
class TermuxCommandResultService : IntentService("HeadingTermuxCommandResults") {
    override fun onHandleIntent(intent: Intent?) {
        if (intent == null) return
        val executionId = intent.getIntExtra(TermuxCommandBridge.EXTRA_EXECUTION_ID, -1)
        val resultBundle: Bundle? = intent.getBundleExtra(TermuxCommandBridge.EXTRA_RESULT_BUNDLE)
        if (executionId < 0 || resultBundle == null) {
            if (executionId >= 0) {
                TermuxCommandBridge.deliverResult(
                    executionId,
                    TermuxCommandBridge.Result(
                        success = false,
                        message = "Termux returned no readable result bundle. Command output was not verified."
                    )
                )
            }
            return
        }

        val stdout = resultBundle.getString(TermuxCommandBridge.EXTRA_STDOUT).orEmpty()
        val stderr = resultBundle.getString(TermuxCommandBridge.EXTRA_STDERR).orEmpty()
        val exitCode = resultBundle.getInt(TermuxCommandBridge.EXTRA_EXIT_CODE, Int.MIN_VALUE)
        val hasTermuxError = resultBundle.containsKey(TermuxCommandBridge.EXTRA_TERMUX_ERROR)
        val termuxError = resultBundle.getInt(TermuxCommandBridge.EXTRA_TERMUX_ERROR, Int.MIN_VALUE)
        val errorMessage = resultBundle.getString(TermuxCommandBridge.EXTRA_ERROR_MESSAGE).orEmpty()
        val success = hasTermuxError && termuxError == -1 && exitCode == 0

        TermuxCommandBridge.deliverResult(
            executionId,
            TermuxCommandBridge.Result(
                success = success,
                message = when {
                    !hasTermuxError -> "Termux result omitted its internal-error status. The command result is unverified."
                    termuxError != -1 -> "Termux service error ($termuxError): ${errorMessage.ifBlank { "No further details were provided." }}"
                    exitCode == Int.MIN_VALUE -> "Termux returned output but no exit code. The command result is incomplete."
                    exitCode != 0 -> "Command finished with exit code $exitCode."
                    else -> "Command finished successfully (exit code 0)."
                },
                stdout = stdout.take(TermuxCommandBridge.MAX_CAPTURED_OUTPUT_CHARS),
                stderr = stderr.take(TermuxCommandBridge.MAX_CAPTURED_OUTPUT_CHARS),
                exitCode = exitCode.takeIf { it != Int.MIN_VALUE }
            )
        )
    }
}
