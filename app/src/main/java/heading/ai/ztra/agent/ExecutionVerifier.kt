package heading.ai.ztra.agent

import heading.ai.ztra.automation.accessibility.HeadingAccessibilityService
import heading.ai.ztra.automation.safety.PiiRedactor
import heading.ai.ztra.vision.ScreenIntelligenceCoordinator
import kotlinx.coroutines.delay
import java.security.MessageDigest

/**
 * Post-action verification engine implementing `OBSERVE AGAIN -> VERIFY`.
 * Computes structured ScreenSignature hashes and inspects actual state evidence before
 * declaring any action verified.
 */
class ExecutionVerifier(
    private val coordinator: ScreenIntelligenceCoordinator = ScreenIntelligenceCoordinator.getInstance()
) {
    suspend fun observeScreenSignature(): ScreenSignature {
        val snap = coordinator.inspectCurrentContext(runOcrIfSharing = false)
        val redactedSummary = PiiRedactor.redact(snap.summaryText.take(240))
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${snap.foregroundPackage}|${snap.screenTitle}|${snap.accessibleElementCount}|$redactedSummary".toByteArray(Charsets.UTF_8))
            .take(6)
            .joinToString("") { "%02x".format(it) }
        return ScreenSignature(
            foregroundPackage = snap.foregroundPackage,
            screenTitle = PiiRedactor.redact(snap.screenTitle),
            nodeCount = snap.accessibleElementCount,
            fingerprintHash = digest
        )
    }

    suspend fun observeCurrentSignature(): Pair<String?, String> {
        val sig = observeScreenSignature()
        return sig.foregroundPackage.ifBlank { null } to sig.toCompactString()
    }

    suspend fun verifyStep(
        step: PlannedAgentStep,
        dispatchResult: ToolDispatchResult,
        previousSignature: String
    ): VerificationResult {
        if (!dispatchResult.success) {
            return VerificationResult(
                verified = false,
                observationSummary = PiiRedactor.redact(dispatchResult.outputSummary),
                foregroundPackage = dispatchResult.targetPackage,
                screenSignature = previousSignature,
                reason = PiiRedactor.redact(dispatchResult.error.ifBlank { "Tool execution returned failure." })
            )
        }

        return when (step.toolId) {
            "device_status", "memory_query", "memory_write", "saf_list_files", "file_list", "browser_open", "media_control" -> {
                val hasEvidence = dispatchResult.evidence.isNotBlank() || dispatchResult.outputSummary.isNotBlank()
                VerificationResult(
                    verified = dispatchResult.verified && hasEvidence,
                    observationSummary = PiiRedactor.redact(dispatchResult.outputSummary),
                    foregroundPackage = dispatchResult.targetPackage,
                    screenSignature = previousSignature,
                    reason = if (hasEvidence) {
                        "Verified via direct return evidence: ${PiiRedactor.redact(dispatchResult.evidence.ifBlank { dispatchResult.outputSummary })}"
                    } else {
                        "Missing verification evidence."
                    }
                )
            }

            "launch_app" -> {
                val expected = step.args.optString("packageName", "").ifBlank { step.args.optString("appName", "") }
                val liveService = HeadingAccessibilityService.instance
                if (liveService == null) {
                    val (pkgAfter, sigAfter) = observeCurrentSignature()
                    return VerificationResult(
                        verified = dispatchResult.verified || (pkgAfter != null && sigAfter != previousSignature),
                        observationSummary = PiiRedactor.redact(dispatchResult.outputSummary),
                        foregroundPackage = pkgAfter ?: dispatchResult.targetPackage,
                        screenSignature = sigAfter,
                        reason = if (dispatchResult.verified) {
                            "Launch intent accepted; Accessibility unavailable to confirm foreground package."
                        } else {
                            "Launch intent dispatched ($expected)."
                        }
                    )
                }

                // Poll quickly for foreground package/UI transition instead of blocking a fixed 450ms
                var pkgAfter: String? = null
                var sigAfter = previousSignature
                var transitioned = false
                for (attempt in 0 until 5) {
                    delay(if (attempt == 0) 75L else 70L)
                    val (p, s) = observeCurrentSignature()
                    pkgAfter = p
                    sigAfter = s
                    transitioned = p != null && (p.contains(expected, ignoreCase = true) || s != previousSignature)
                    if (transitioned) break
                }

                VerificationResult(
                    verified = transitioned,
                    observationSummary = PiiRedactor.redact(dispatchResult.outputSummary),
                    foregroundPackage = pkgAfter ?: dispatchResult.targetPackage,
                    screenSignature = sigAfter,
                    reason = if (transitioned) {
                        "Verified foreground transition to ${pkgAfter ?: expected}"
                    } else {
                        "Launch intent dispatched, but foreground UI did not transition to '$expected'."
                    }
                )
            }

            else -> {
                // UI-mutating actions executed via VisualTaskOrchestrator already settled UI & attached evidence;
                // only apply a brief settle check if evidence is still absent.
                if (!dispatchResult.verified || dispatchResult.evidence.isBlank()) {
                    delay(75)
                }
                val (pkgAfter, sigAfter) = observeCurrentSignature()
                val signatureChanged = sigAfter != previousSignature && sigAfter.isNotBlank()
                val verified = dispatchResult.verified || dispatchResult.evidence.isNotBlank() || signatureChanged
                VerificationResult(
                    verified = verified,
                    observationSummary = PiiRedactor.redact(dispatchResult.outputSummary),
                    foregroundPackage = pkgAfter ?: dispatchResult.targetPackage,
                    screenSignature = sigAfter,
                    reason = if (verified) {
                        "Verified post-action state (${PiiRedactor.redact(dispatchResult.evidence.ifBlank { "UI signature updated" }.take(120))})"
                    } else {
                        "Screen state unchanged after action."
                    }
                )
            }
        }
    }
}
