package dev.fazepod.tools

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

internal class AndroidFinderAudio(
    private val context: Context,
    private val address: () -> String?,
) : FinderAudio {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    // Media usage follows the media volume and route. Alarm usages would also ring on the phone.
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var focus: AudioFocusRequest? = null
    private var track: AudioTrack? = null
    private var target: AudioDeviceInfo? = null
    private var lost: (() -> Unit)? = null

    private val routing = AudioRouting.OnRoutingChangedListener { if (onRoute() == false) lost?.invoke() }
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { it.id == target?.id }) lost?.invoke()
        }
    }

    /** Android sends it before moving the sound to the phone speaker, earlier than the other two. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            lost?.invoke()
        }
    }

    /** Hearing aids are left out on purpose. AirPods use A2DP, newer headsets may use LE Audio. */
    private fun output(): AudioDeviceInfo? {
        val wanted = address()
        return manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) &&
                (wanted == null || it.address.equals(wanted, ignoreCase = true))
        }
    }

    override fun hasRoute() = output() != null

    override fun requestFocus(onLoss: () -> Unit): Boolean {
        if (manager.mode != AudioManager.MODE_NORMAL) return false
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                // Android lowers the tone by itself for a short notification.
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLoss()
            }, handler)
            .build()
        if (manager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focus = request
        return true
    }

    override fun abandonFocus() {
        focus?.let(manager::abandonAudioFocusRequest)
        focus = null
    }

    override fun play(tone: Tone, onRouteLost: () -> Unit): Boolean {
        val device = output() ?: return false
        return try {
            // A static track needs no writer thread, and its finite loop ends the tone even if the app hangs.
            val player = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(ToneSynth.RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(tone.samples.size * Short.SIZE_BYTES)
                .build()
            track = player
            target = device
            val ready = player.write(tone.samples, 0, tone.samples.size) == tone.samples.size &&
                player.setLoopPoints(tone.loopStart, tone.frames, tone.loops) == AudioTrack.SUCCESS &&
                player.setPreferredDevice(device)
            if (ready) {
                lost = onRouteLost
                player.addOnRoutingChangedListener(routing, handler)
                manager.registerAudioDeviceCallback(devices, handler)
                listenToNoisy()
                player.play()
            } else {
                stop()
            }
            ready
        } catch (error: RuntimeException) {
            Log.w("FazePod.Tools", "tone=${error.javaClass.simpleName}")
            stop()
            false
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag") // The flag exists since API 33. Only Android can send it.
    private fun listenToNoisy() {
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(noisy, filter)
    }

    override fun onRoute(): Boolean? {
        val device = track?.routedDevice ?: return null
        return device.type == target?.type && device.address == target?.address
    }

    override fun gain(value: Float) {
        track?.setVolume(value)
    }

    override fun stop() {
        if (lost != null) {
            lost = null
            manager.unregisterAudioDeviceCallback(devices)
            // Not registered if play failed halfway.
            try { context.unregisterReceiver(noisy) } catch (ignored: IllegalArgumentException) {}
        }
        track?.let {
            it.removeOnRoutingChangedListener(routing)
            if (it.playState == AudioTrack.PLAYSTATE_PLAYING) it.pause()
            it.release()
        }
        track = null
        target = null
    }

    override fun volume(): Float {
        val lowest = manager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        val range = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) - lowest
        if (range <= 0) return 0f
        return ((manager.getStreamVolume(AudioManager.STREAM_MUSIC) - lowest).toFloat() / range).coerceIn(0f, 1f)
    }
}
