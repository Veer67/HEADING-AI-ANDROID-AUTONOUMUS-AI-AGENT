package heading.ai.ztra.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Explicit user confirmation gate for T2/T3 agent actions.
 * Never auto-approves OS permission dialogs, purchases, destructive deletes, or external sends.
 */
class UserConfirmationManager {

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    @Volatile
    private var pendingDeferred: CompletableDeferred<Boolean>? = null

    suspend fun requestConfirmation(
        request: PendingConfirmationRequest,
        timeoutMs: Long = 30_000L
    ): Boolean {
        pendingDeferred?.complete(false)
        val deferred = CompletableDeferred<Boolean>()
        pendingDeferred = deferred
        _pendingConfirmation.value = request

        val approved = withTimeoutOrNull(timeoutMs) {
            deferred.await()
        } ?: false

        if (_pendingConfirmation.value?.requestId == request.requestId) {
            _pendingConfirmation.value = null
        }
        if (pendingDeferred === deferred) {
            pendingDeferred = null
        }
        return approved
    }

    fun respond(approved: Boolean) {
        val current = _pendingConfirmation.value
        _pendingConfirmation.value = null
        pendingDeferred?.complete(approved)
        pendingDeferred = null
        if (current == null) return
    }

    fun clearPending() {
        _pendingConfirmation.value = null
        pendingDeferred?.complete(false)
        pendingDeferred = null
    }
}
