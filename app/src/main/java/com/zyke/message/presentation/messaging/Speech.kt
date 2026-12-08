package com.zyke.message.presentation.messaging

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle

/*
 * Speech in and out, both by the phone's own services; Zyke records nothing and keeps nothing. Typing by voice hands the microphone to the
 * phone's speech-to-text screen (so Zyke Message needs no microphone permission) and asks it to work offline when it can. Reading aloud uses
 * the phone's text-to-speech voice.
 */

/**
 * Returns a function that opens the phone's speech-to-text screen. [onResult] gets what was said, or null when the phone has no
 * speech-to-text at all; nothing comes back when the person cancels.
 */
@Composable
internal fun rememberDictation(onResult: (String?) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val said = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (result.resultCode == Activity.RESULT_OK && !said.isNullOrEmpty()) latest(said)
    }
    return remember(launcher) {
        {
            val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your message")
            try {
                launcher.launch(ask)
            } catch (missing: ActivityNotFoundException) {
                latest(null)
            }
        }
    }
}

/**
 * The phone's text-to-speech, started on the first [speak] (so opening a message binds nothing) and shut down with the screen.
 * [speaking] is true while it reads; [unavailable] once the phone said it has no voice.
 */
internal class ReadAloud(private val context: Context) {
    var speaking by mutableStateOf(false)
        private set
    var unavailable by mutableStateOf(false)
        private set
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(text: String) {
        val engine = tts
        if (engine == null) {
            pending = text
            speaking = true
            tts = TextToSpeech(context.applicationContext) { status -> started(status) }
            return
        }
        if (!ready) { pending = text; return }
        speaking = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
    }

    fun stop() {
        pending = null
        tts?.stop()
        speaking = false
    }

    fun shutdown() {
        pending = null
        tts?.shutdown()
        tts = null
        ready = false
        speaking = false
    }

    private fun started(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            unavailable = true
            speaking = false
            return
        }
        ready = true
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { speaking = true }
            override fun onDone(utteranceId: String?) { speaking = false }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speaking = false }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { speaking = false }
        })
        pending?.let { pending = null; engine.speak(it, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE) }
    }

    private companion object { const val UTTERANCE = "zyke-read-aloud" }
}

@Composable
internal fun rememberReadAloud(): ReadAloud {
    val context = LocalContext.current
    val reader = remember { ReadAloud(context) }
    DisposableEffect(reader) { onDispose { reader.shutdown() } }
    return reader
}

/** "Read aloud" under a message: the phone's voice reads [text]; while it reads the button says "Stop reading". */
@Composable
fun ReadAloudButton(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    val reader = rememberReadAloud()
    when {
        reader.unavailable ->
            AppButton("No reading voice on this phone", {}, modifier, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT, enabled = false)
        reader.speaking -> AppButton("Stop reading", { reader.stop() }, modifier, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
        else -> AppButton("Read aloud", { reader.speak(text) }, modifier, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
    }
}
