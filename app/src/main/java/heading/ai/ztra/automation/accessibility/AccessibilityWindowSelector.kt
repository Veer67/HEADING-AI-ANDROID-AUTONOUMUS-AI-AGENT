package heading.ai.ztra.automation.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Metadata-light descriptor used so window selection priority and occlusion checks
 * can be tested deterministically in JVM/Robolectric tests without Android IPC mocks.
 */
data class WindowCandidate(
    val id: Int,
    val type: Int,
    val layer: Int,
    val packageName: String,
    val bounds: Rect,
    val isActive: Boolean = false,
    val isFocused: Boolean = false,
    val hasRoot: Boolean = true
)

/**
 * Clean-room accessibility window selector for HEADING AI.
 * - Excludes HEADING's own overlay HUD package and soft keyboard (IME) windows.
 * - Prioritizes topmost visible windows (alerts/dialogs/popups above base application).
 * - Filters out windows that are completely occluded by opaque upper windows.
 */
object AccessibilityWindowSelector {

    private val imePackageHints = setOf(
        "inputmethod", "gboard", "latinime", "swiftkey", "honeyboard", "samsung.android.honeyboard"
    )

    fun isImeWindow(type: Int, packageName: String): Boolean {
        if (type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return true
        val lower = packageName.lowercase()
        return imePackageHints.any { lower.contains(it) }
    }

    fun selectBestWindow(
        service: AccessibilityService,
        ownPackageName: String = service.packageName
    ): AccessibilityWindowInfo? {
        val rawWindows = try {
            service.windows
        } catch (_: Exception) {
            emptyList()
        }
        if (rawWindows.isEmpty()) return null

        val candidateMap = LinkedHashMap<Int, AccessibilityWindowInfo>()
        val candidates = rawWindows.mapNotNull { w ->
            val rootPkg = try {
                w.root?.packageName?.toString().orEmpty()
            } catch (_: Exception) {
                ""
            }
            val rect = Rect()
            try {
                w.getBoundsInScreen(rect)
            } catch (_: Exception) {
            }
            candidateMap[w.id] = w
            WindowCandidate(
                id = w.id,
                type = w.type,
                layer = w.layer,
                packageName = rootPkg,
                bounds = rect,
                isActive = w.isActive,
                isFocused = w.isFocused,
                hasRoot = w.root != null
            )
        }

        val chosenId = selectBestCandidateId(candidates, ownPackageName) ?: return null
        return candidateMap[chosenId]
    }

    fun selectBestRootNode(
        service: AccessibilityService,
        ownPackageName: String = service.packageName
    ): AccessibilityNodeInfo? {
        val selectedWindowRoot = try {
            selectBestWindow(service, ownPackageName)?.root
        } catch (_: Exception) {
            null
        }
        if (selectedWindowRoot != null) return selectedWindowRoot

        val fallbackActive = try {
            service.rootInActiveWindow
        } catch (_: Exception) {
            null
        }
        val activePkg = fallbackActive?.packageName?.toString().orEmpty()
        return if (activePkg.isNotBlank() && activePkg != ownPackageName) {
            fallbackActive
        } else {
            null
        }
    }

    /**
     * Pure deterministic window ranking & occlusion filter.
     * Selects the highest-priority visible non-IME, non-self window that is not completely covered
     * by an upper window.
     */
    fun selectBestCandidateId(
        windows: List<WindowCandidate>,
        ownPackageName: String
    ): Int? {
        if (windows.isEmpty()) return null

        val sortedTopDown = windows
            .filter { w ->
                w.hasRoot &&
                    w.packageName.isNotBlank() &&
                    w.packageName != ownPackageName &&
                    !isImeWindow(w.type, w.packageName) &&
                    (w.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                        w.type == AccessibilityWindowInfo.TYPE_SYSTEM ||
                        w.isActive ||
                        w.isFocused)
            }
            .sortedWith(
                compareByDescending<WindowCandidate> { it.layer }
                    .thenByDescending { if (it.isActive) 1 else 0 }
                    .thenByDescending { if (it.isFocused) 1 else 0 }
            )

        if (sortedTopDown.isEmpty()) return null

        val coveredRects = mutableListOf<Rect>()
        val visibleCandidates = mutableListOf<WindowCandidate>()

        for (candidate in sortedTopDown) {
            val wRect = candidate.bounds
            val isValidArea = wRect.width() > 0 && wRect.height() > 0
            val occluded = isValidArea && coveredRects.any { upper ->
                upper.contains(wRect)
            }
            if (!occluded) {
                visibleCandidates.add(candidate)
                if (isValidArea) {
                    coveredRects.add(Rect(wRect))
                }
            }
        }

        val candidatesToScore = visibleCandidates.ifEmpty { sortedTopDown }
        return candidatesToScore.maxWithOrNull(
            compareBy<WindowCandidate> { it.layer }
                .thenBy { if (it.isActive) 1 else 0 }
                .thenBy { if (it.isFocused) 1 else 0 }
        )?.id
    }
}
