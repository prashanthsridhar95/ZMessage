package com.zyke.message.data.phone.recording

import android.media.MediaPlayer
import android.media.PlaybackParams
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
 */
class MediaPlayerRecordingPlayer : RecordingPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutable = MutableStateFlow(PlaybackState())
    private var player: MediaPlayer? = null
    private var ticker: Job? = null

    override val state: StateFlow<PlaybackState> get() = mutable

    override fun play(id: String, path: String) {
        drop()
        val media = MediaPlayer()
        val opened = runCatching {
            media.setDataSource(path)
            media.setOnCompletionListener {
                ticker?.cancel()
                mutable.value = mutable.value.copy(playing = false, positionMs = mutable.value.durationMs)
            }
            media.setOnErrorListener { _, _, _ ->
                mutable.value = mutable.value.copy(playing = false, failed = true)
                true
            }
            media.prepare()
            speedOn(media, mutable.value.speed)
            media.start()
        }.isSuccess
        if (!opened) {
            runCatching { media.release() }
            mutable.value = PlaybackState(id = id, speed = mutable.value.speed, failed = true)
            return
        }
        player = media
        mutable.value = PlaybackState(id = id, durationMs = media.duration.toLong(), playing = true, speed = mutable.value.speed)
        follow()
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
        player?.let { runCatching { it.stop() }; runCatching { it.release() } }
        player = null
    }

    private companion object {
        const val POLL_MS = 250L
    }
}
