package heading.ai.ztra.automation.device

import android.content.Context
import android.graphics.Rect
import android.hardware.input.InputManager
import android.view.InputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PointerMode(val disclosureLabel: String) {
    IN_APP_SIMULATED("In-App Simulated Visual Pointer"),
    HARDWARE_MOUSE_TRACKED("Connected Bluetooth/USB Hardware Mouse Pointer")
}

enum class CursorActionState(val badgeLabel: String) {
    IDLE(""),
    MOVING("MOVE"),
    TAPPING("TAP"),
    LONG_PRESSING("HOLD"),
    TYPING("TYPING"),
    SCROLLING("SCROLL"),
    BLOCKED("BLOCKED")
}

data class PointerOverlayState(
    val visible: Boolean = false,
    val cursorEnabled: Boolean = true,
    val x: Float = 0f,
    val y: Float = 0f,
    val endX: Float = 0f,
    val endY: Float = 0f,
    val actionState: CursorActionState = CursorActionState.IDLE,
    val actionBadge: String = "",
    val highlightBounds: Rect? = null,
    val pulseSeq: Long = 0L,
    val pinnedVisible: Boolean = false,
    val updatedAtMs: Long = 0L,
    val mode: PointerMode = PointerMode.IN_APP_SIMULATED,
    val hasHardwareMouse: Boolean = false,
    val hardwarePointerDevices: List<String> = emptyList(),
    val lastActionNote: String = "Pointer inactive"
)

/**
 * Visual pointer and automation cursor controller.
 * Drives both hardware mouse discovery and the live floating cyan HUD cursor
 * for taps, scrolling, input-field focus rings, and text entry.
 */
class PointerOverlayController(private val context: Context) {

    private val _state = MutableStateFlow(PointerOverlayState())
    val state: StateFlow<PointerOverlayState> = _state.asStateFlow()

    fun setCursorEnabled(enabled: Boolean) {
        val current = _state.value
        _state.value = if (!enabled) {
            current.copy(
                cursorEnabled = false,
                visible = false,
                pinnedVisible = false,
                actionState = CursorActionState.IDLE,
                actionBadge = "",
                highlightBounds = null,
                lastActionNote = "Automation cursor disabled"
            )
        } else {
            current.copy(
                cursorEnabled = true,
                lastActionNote = if (current.visible) current.lastActionNote else "Automation cursor ready"
            )
        }
    }

    fun refreshHardwarePointerDevices(): List<String> {
        val detected = try {
            val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
            im?.inputDeviceIds?.toList()?.mapNotNull { id ->
                val dev = im.getInputDevice(id) ?: return@mapNotNull null
                val isMouse = (dev.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE
                if (isMouse) "${dev.name} (id:$id)" else null
            }.orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        _state.value = _state.value.copy(
            hasHardwareMouse = detected.isNotEmpty(),
            hardwarePointerDevices = detected,
            mode = if (detected.isNotEmpty()) PointerMode.HARDWARE_MOUSE_TRACKED else PointerMode.IN_APP_SIMULATED
        )
        return detected
    }

    fun showPointer(x: Float, y: Float, label: String = "CURSOR") {
        refreshHardwarePointerDevices()
        val cur = _state.value
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = cur.cursorEnabled,
            pinnedVisible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.MOVING,
            actionBadge = label,
            highlightBounds = null,
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Pointer positioned at (${cx.toInt()}, ${cy.toInt()})"
        )
    }

    fun movePointer(dx: Float, dy: Float) {
        val cur = _state.value
        val nextX = (cur.x + dx).coerceAtLeast(0f)
        val nextY = (cur.y + dy).coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = cur.cursorEnabled,
            pinnedVisible = true,
            x = nextX,
            y = nextY,
            endX = nextX,
            endY = nextY,
            actionState = CursorActionState.MOVING,
            actionBadge = "MOVE",
            highlightBounds = null,
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Moved cursor to (${nextX.toInt()}, ${nextY.toInt()})"
        )
    }

    fun moveCursorTo(x: Float, y: Float, label: String = "MOVE", bounds: Rect? = null) {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.MOVING,
            actionBadge = label.take(24),
            highlightBounds = bounds?.let { Rect(it) },
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Cursor moved to (${cx.toInt()}, ${cy.toInt()}) [$label]"
        )
    }

    fun showTapAt(x: Float, y: Float, label: String = "TAP", bounds: Rect? = null) {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.TAPPING,
            actionBadge = label.ifBlank { "TAP" }.take(24),
            highlightBounds = bounds?.let { Rect(it) },
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Cursor tap at (${cx.toInt()}, ${cy.toInt()}) [$label]"
        )
    }

    fun showLongPressAt(x: Float, y: Float, label: String = "HOLD", bounds: Rect? = null) {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.LONG_PRESSING,
            actionBadge = label.ifBlank { "HOLD" }.take(24),
            highlightBounds = bounds?.let { Rect(it) },
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Cursor long press at (${cx.toInt()}, ${cy.toInt()})"
        )
    }

    fun showTypingAt(x: Float, y: Float, label: String = "TYPING", bounds: Rect? = null) {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.TYPING,
            actionBadge = label.ifBlank { "TYPING" }.take(24),
            highlightBounds = bounds?.let { Rect(it) },
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Cursor typing at (${cx.toInt()}, ${cy.toInt()})"
        )
    }

    fun showSwipe(startX: Float, startY: Float, endX: Float, endY: Float, label: String = "SCROLL") {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        _state.value = cur.copy(
            visible = true,
            x = startX.coerceAtLeast(0f),
            y = startY.coerceAtLeast(0f),
            endX = endX.coerceAtLeast(0f),
            endY = endY.coerceAtLeast(0f),
            actionState = CursorActionState.SCROLLING,
            actionBadge = label.ifBlank { "SCROLL" }.take(24),
            highlightBounds = null,
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Cursor swipe (${startX.toInt()},${startY.toInt()}) -> (${endX.toInt()},${endY.toInt()})"
        )
    }

    fun showBlockedAt(x: Float, y: Float, label: String = "BLOCKED", bounds: Rect? = null) {
        val cur = _state.value
        if (!cur.cursorEnabled) return
        val cx = x.coerceAtLeast(0f)
        val cy = y.coerceAtLeast(0f)
        _state.value = cur.copy(
            visible = true,
            x = cx,
            y = cy,
            endX = cx,
            endY = cy,
            actionState = CursorActionState.BLOCKED,
            actionBadge = label.ifBlank { "BLOCKED" }.take(24),
            highlightBounds = bounds?.let { Rect(it) },
            pulseSeq = cur.pulseSeq + 1L,
            updatedAtMs = System.currentTimeMillis(),
            lastActionNote = "Protected field blocked at (${cx.toInt()}, ${cy.toInt()}) [$label]"
        )
    }

    fun clearTransientHighlight() {
        val cur = _state.value
        _state.value = cur.copy(
            actionState = CursorActionState.IDLE,
            actionBadge = if (cur.pinnedVisible) "CURSOR" else "",
            highlightBounds = null
        )
    }

    fun hidePointer() {
        _state.value = _state.value.copy(
            visible = false,
            pinnedVisible = false,
            actionState = CursorActionState.IDLE,
            actionBadge = "",
            highlightBounds = null,
            lastActionNote = "Pointer hidden"
        )
    }
}
