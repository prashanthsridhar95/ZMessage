package com.zyke.message.data.phone.recording

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import com.zyke.message.data.phone.incall.ProximityScreen
import com.zyke.message.domain.phone.recording.PlaybackState
import com.zyke.message.domain.phone.recording.RecordingPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Plays a saved recording with the platform's `MediaPlayer` (no library, nothing streamed). The position is read four times a second while
 * playing. Every call is guarded: a file that cannot be played is [PlaybackState.failed], never a crash.
 *
 * Like a voice note: while a recording plays, the proximity sensor is watched. Held to the ear, the sound moves to the earpiece (a voice
 * stream in communication mode, so it is heard like a call) and the screen goes dark; taken away, it moves back to the loudspeaker and the
 * screen lights. Playback carries on from the same moment across the switch. Pausing or leaving puts the audio mode back as it was.
 */
class MediaPlayerRecordingPlayer(context: Context? = null) : RecordingPlayer {
    private val app: Context? = context?.applicationContext ?: context
    private val audio = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sensors = app?.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximity: Sensor? = runCatching { sensors?.getDefaultSensor(Sensor.TYPE_PROXIMITY) }.getOrNull()
    private val screen = app?.let { ProximityScreen(it) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(PlaybackState())
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var path: String? = null
    private var earpiece = false
    private var watching = false

    private val nearEar = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val range = event.sensor.maximumRange
            val near = event.values.firstOrNull()?.let { it < range && it < NEAR_CM } == true
            if (near != earpiece) route(near)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override val state: StateFlow<PlaybackState> get() = mutable

    override fun play(id: String, path: String) {
        drop()
        this.path = path
        val media = open(path, earpiece, startAtMs = 0L, start = true)
        if (media == null) {
            mutable.value = PlaybackState(id = id, speed = mutable.value.speed, failed = true)
            return
        }
        player = media
        mutable.value = PlaybackState(id = id, durationMs = media.duration.toLong(), playing = true, speed = mutable.value.speed)
        follow()
        watchEar(true)
    }

    /** A prepared player for [path] on the earpiece or the loudspeaker, at [startAtMs], started when asked; null when it cannot play. */
    private fun open(path: String, toEar: Boolean, startAtMs: Long, start: Boolean): MediaPlayer? {
        val media = MediaPlayer()
        val opened = runCatching {
            media.setAudioAttributes(attributes(toEar))
            media.setDataSource(path)
            media.setOnCompletionListener {
                ticker?.cancel()
                mutable.value = mutable.value.copy(playing = false, positionMs = mutable.value.durationMs)
                watchEar(false)
            }
            media.setOnErrorListener { _, _, _ ->
                mutable.value = mutable.value.copy(playing = false, failed = true)
                watchEar(false)
                true
            }
            media.prepare()
            if (startAtMs > 0L) media.seekTo(startAtMs.toInt())
            if (start) {
                speedOn(media, mutable.value.speed)
                media.start()
            }
        }.isSuccess
        if (!opened) runCatching { media.release() }
        return media.takeIf { opened }
    }

    private fun attributes(toEar: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (toEar) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Moves the sound to the earpiece ([toEar]) or back to the loudspeaker, from the same moment, and darkens or lights the screen. */
    private fun route(toEar: Boolean) {
        earpiece = toEar
        screen?.set(off = toEar)
        audioMode(toEar)
        val media = player ?: return
        val file = path ?: return
        val at = runCatching { media.currentPosition.toLong() }.getOrDefault(mutable.value.positionMs)
        val wasPlaying = mutable.value.playing
        ticker?.cancel()
        runCatching { media.stop() }
        runCatching { media.release() }
        player = open(file, toEar, at, start = wasPlaying)
        if (player == null) {
            mutable.value = mutable.value.copy(playing = false, failed = true)
            return
        }
        if (wasPlaying) follow()
    }

    private fun audioMode(toEar: Boolean) {
        val manager = audio ?: return
        runCatching {
            if (toEar) {
                manager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                        ?.let(manager::setCommunicationDevice)
                } else {
                    @Suppress("DEPRECATION")
                    manager.isSpeakerphoneOn = false
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) manager.clearCommunicationDevice()
                manager.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    /** Watches the proximity sensor while something plays; when it stops, the sound and the screen go back to normal. */
    private fun watchEar(on: Boolean) {
        val sensor = proximity ?: return
        val manager = sensors ?: return
        if (on && !watching) {
            watching = runCatching { manager.registerListener(nearEar, sensor, SensorManager.SENSOR_DELAY_NORMAL) }.getOrDefault(false)
        } else if (!on && watching) {
            runCatching { manager.unregisterListener(nearEar) }
            watching = false
            if (earpiece) {
                earpiece = false
                audioMode(false)
            }
            screen?.release()
        }
    }

    private fun speedOn(media: MediaPlayer, speed: Float) {
        runCatching { media.playbackParams = PlaybackParams().setSpeed(speed) }
    }

    private fun follow() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                val media = player ?: break
                val at = runCatching { media.currentPosition.toLong() }.getOrDefault(0L)
                mutable.value = mutable.value.copy(positionMs = at)
                delay(POLL_MS)
            }
        }
    }

    override fun pause() {
        runCatching { player?.pause() }
        ticker?.cancel()
        mutable.value = mutable.value.copy(playing = false)
        watchEar(false)
    }

    override fun resume() {
        val media = player ?: return
        val finished = mutable.value.positionMs >= mutable.value.durationMs
        runCatching {
            if (finished) media.seekTo(0)
            speedOn(media, mutable.value.speed)
            media.start()
        }
        mutable.value = mutable.value.copy(playing = true)
        follow()
        watchEar(true)
    }

    override fun seekTo(fraction: Float) {
        val media = player ?: return
        val target = (mutable.value.durationMs * fraction.coerceIn(0f, 1f)).toLong()
        runCatching { media.seekTo(target.toInt()) }
        mutable.value = mutable.value.copy(positionMs = target)
    }

    override fun setSpeed(speed: Float) {
        mutable.value = mutable.value.copy(speed = speed)
        if (mutable.value.playing) player?.let { speedOn(it, speed) }
    }

    override fun release() {
        drop()
        scope.cancel()
    }

    private fun drop() {
        ticker?.cancel()
        watchEar(false)
        player?.let { runCatching { it.stop() }; runCatching { it.release() } }
        player = null
    }

    private companion object {
        const val POLL_MS = 250L

        /** Closer than this (or the sensor's "near" reading, whichever is smaller) counts as at the ear. */
        const val NEAR_CM = 5f
    }
}
