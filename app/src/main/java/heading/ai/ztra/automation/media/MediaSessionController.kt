package heading.ai.ztra.automation.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent

/**
 * Safe Android Media Playback Controller using standard AudioManager media key events.
 * Requires zero hidden/private permissions and works across music/video players that honor
 * Android's standard media session transport controls.
 */
class MediaSessionController(private val context: Context) {

    enum class MediaCommand(val keyCode: Int, val label: String) {
        PLAY_PAUSE(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause"),
        PLAY(KeyEvent.KEYCODE_MEDIA_PLAY, "Play"),
        PAUSE(KeyEvent.KEYCODE_MEDIA_PAUSE, "Pause"),
        NEXT(KeyEvent.KEYCODE_MEDIA_NEXT, "Next Track"),
        PREVIOUS(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous Track"),
        STOP(KeyEvent.KEYCODE_MEDIA_STOP, "Stop")
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun isMusicActive(): Boolean = try {
        audioManager.isMusicActive
    } catch (_: Exception) {
        false
    }

    fun dispatchCommand(command: MediaCommand): Pair<Boolean, String> {
        return try {
            val down = KeyEvent(KeyEvent.ACTION_DOWN, command.keyCode)
            val up = KeyEvent(KeyEvent.ACTION_UP, command.keyCode)
            audioManager.dispatchMediaKeyEvent(down)
            audioManager.dispatchMediaKeyEvent(up)
            true to "Dispatched ${command.label} media key event."
        } catch (e: Exception) {
            false to "Failed dispatching ${command.label}: ${e.message ?: "unknown error"}"
        }
    }
}
