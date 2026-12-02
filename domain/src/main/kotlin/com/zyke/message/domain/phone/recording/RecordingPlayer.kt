package com.zyke.message.domain.phone.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where playback is: which recording, how far, how fast. [failed] when the file could not be played. */
data class PlaybackState(
    val id: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playing: Boolean = false,
    val speed: Float = 1f,
    val failed: Boolean = false
) {
    /** How far along, 0 to 1. */
    val fraction: Float get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

/** Plays one recording at a time. Implemented in `data/phone/recording` over `MediaPlayer`; nothing is streamed or sent anywhere. */
interface RecordingPlayer {
    val state: StateFlow<PlaybackState>
    fun play(id: String, path: String)
    fun pause()
    fun resume()
    fun seekTo(fraction: Float)
    fun setSpeed(speed: Float)
    fun release()
}

object NoRecordingPlayer : RecordingPlayer {
    override val state: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState())
    override fun play(id: String, path: String) = Unit
    override fun pause() = Unit
    override fun resume() = Unit
    override fun seekTo(fraction: Float) = Unit
    override fun setSpeed(speed: Float) = Unit
    override fun release() = Unit
}

/** Makes a player for a screen (each Recordings screen owns one and releases it). */
fun interface RecordingPlayerFactory {
    fun create(): RecordingPlayer
}

/** The installed [RecordingPlayerFactory]; [NoRecordingPlayer] players until the `Application` installs one (and in the demo, which has no audio). */
object AppRecordingPlayers : RecordingPlayerFactory {
    @Volatile private var installed: RecordingPlayerFactory = RecordingPlayerFactory { NoRecordingPlayer }

    fun install(factory: RecordingPlayerFactory) { installed = factory }

    override fun create(): RecordingPlayer = installed.create()
}

/** The speeds the player offers, in the order a tap on the speed button steps through. */
object PlaybackSpeeds {
    val all: List<Float> = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)

    /** The speed after [current] (back to 1x after the last). */
    fun next(current: Float): Float {
        val at = all.indexOfFirst { it == current }
        return all[(at + 1).mod(all.size)]
    }

    /** `1x`, `1.5x`, `0.75x`. */
    fun label(speed: Float): String {
        val whole = speed == speed.toInt().toFloat()
        return (if (whole) speed.toInt().toString() else speed.toString().trimEnd('0')) + "x"
    }
}
