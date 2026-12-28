package dev.fazepod.media

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent

class PausePolicy {
    private var previous: Int? = null
    private var pausedAt: Long? = null

    fun update(count: Int?, playing: Boolean, resume: Boolean, now: Long): Int? {
        val before = previous
        previous = count
        // Players keep reporting audio for a moment after our pause. Only later playback is the user's choice.
        val settling = pausedAt?.let { now - it < SETTLE } ?: false
        if (count == null || before == null || !resume || (playing && !settling)) pausedAt = null
        if (count == null || before == null) return null
        if (count < before && playing) {
            if (resume) pausedAt = now
            return KeyEvent.KEYCODE_MEDIA_PAUSE
        }
        if (count > before) {
            val time = pausedAt ?: return null
            pausedAt = null
            if (now - time in 500..30000) return KeyEvent.KEYCODE_MEDIA_PLAY
        }
        return null
    }

    companion object {
        const val SETTLE = 2_000L
    }
}

interface Player {
    fun isPlaying(): Boolean
    fun isRoutedTo(address: String): Boolean
    fun press(key: Int)
}

class AudioPlayer(context: Context) : Player {
    private val audio = context.getSystemService(AudioManager::class.java)

    override fun isPlaying() = audio.isMusicActive

    override fun isRoutedTo(address: String) = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && it.address == address
    }

    override fun press(key: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }
}

class AutoPause(private val player: Player, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val policy = PausePolicy()

    fun update(count: Int?, resume: Boolean) {
        policy.update(count, count != null && player.isPlaying(), resume, clock())?.let(player::press)
    }
}
