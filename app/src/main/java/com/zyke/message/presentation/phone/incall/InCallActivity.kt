package com.zyke.message.presentation.phone.incall

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.contacts.AppContactPhotos
import com.zyke.message.domain.contacts.AppContacts
import com.zyke.message.domain.contacts.NoContactPhotos
import com.zyke.message.domain.contacts.NoContactsRepository
import com.zyke.message.domain.phone.incall.AppCallContextSources
import com.zyke.message.domain.phone.incall.AppInCall
import com.zyke.message.domain.phone.incall.DemoInCall
import com.zyke.message.domain.phone.incall.DemoScenario
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.domain.phone.screening.AppTranscriber
import com.zyke.message.domain.phone.screening.DemoCallTranscriber
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.NoSuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.presentation.phone.LocalPhonePhotos
import com.zyke.message.presentation.phone.recording.registerMicrophoneRequest
import com.zyke.message.presentation.suite.SuiteAppActivity
import com.zyke.message.presentation.suite.SuiteIntents
import kotlinx.coroutines.launch
import com.zyke.message.presentation.phone.incall.InCallContract.Effect
import com.zyke.message.presentation.phone.incall.InCallContract.Intent as CallIntent

/**
 * The call screen of Zyke Phone as the default phone app (docs/SUITE.md, phase 2): shown over the lock screen, wakes the phone for a call,
 * a task of its own. Not exported and without a filter: only the call service's notifications and the "Test the call screen" button start it,
 * by name. Opened with the demo flag it runs a made-up call ([DemoInCall]) and touches no telecom API; otherwise it shows the phone's calls
 * through the call ports and closes itself at once when there are none. The Answer button of a notification arrives as an extra and answers
 * only a call that is still ringing. This class only wires the ports in and closes the window.
 */
class InCallActivity : SuiteAppActivity(SuiteApps.PHONE) {
    private val demoMode: Boolean by lazy { intent.getBooleanExtra(InCallIntents.EXTRA_DEMO, false) }

    private val requestMicrophone = registerMicrophoneRequest(this) { granted ->
        viewModel.onIntent(CallIntent.MicrophoneAnswered(granted))
    }

    private val viewModel: InCallViewModel by viewModels {
        if (demoMode) {
            val demo = DemoInCall(System::currentTimeMillis).also { it.start(DemoScenario.INCOMING) }
            InCallViewModel.Factory(
                demo, demo, NoContactsRepository, NoSuiteNavigator, true, System::currentTimeMillis,
                recording = RecordingParts.demo(System::currentTimeMillis), transcriber = DemoCallTranscriber()
            )
        } else {
            InCallViewModel.Factory(
                AppInCall.repository, AppInCall.controller, AppContacts, AppSuiteNavigator, false, System::currentTimeMillis,
                recording = RecordingParts.real(), sources = AppCallContextSources,
                dialing = intent.getStringExtra(InCallIntents.EXTRA_DIALING), transcriber = AppTranscriber.transcriber
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        showOverLockScreen()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.effects.collect { effect ->
                    when (effect) {
                        Effect.Finish -> finishAndRemoveTask()
                        Effect.RequestMicrophone -> requestMicrophone()
                        is Effect.OpenThread -> openThread(effect.address)
                        Effect.Unlock -> unlockIfLocked()
                    }
                }
            }
        }
        answerIfAsked(intent)
    }

    override fun onNewIntent(intent: Intent) {
        // A made-up call and a real one never share a screen: the other kind gets a fresh window.
        if (intent.getBooleanExtra(InCallIntents.EXTRA_DEMO, false) != demoMode) {
            finishAndRemoveTask()
            startActivity(intent)
            return
        }
        super.onNewIntent(intent)
        answerIfAsked(intent)
        intent.getStringExtra(InCallIntents.EXTRA_DIALING)?.let { viewModel.onIntent(CallIntent.Dialing(it)) }
    }

    /**
     * A call answered on the lock screen stays behind it, as in every phone app, until the person leaves the call screen for something else
     * (Message, Call back, Contacts): only then is the lock screen asked to open, and the person unlocks as usual. Nothing is asked when the
     * phone is not locked.
     */
    private fun unlockIfLocked() {
        val keyguard = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager ?: return
        if (keyguard.isKeyguardLocked) runCatching { keyguard.requestDismissKeyguard(this, null) }
    }

    /** Opens Zyke Message on the conversation with [address] (here, or through its link door when it is its own app). */
    private fun openThread(address: String) {
        val open = if (SuitePackages.isLocal(SuiteApps.MESSAGES, packageName)) SuiteIntents.messagesIntent(this, threadAddress = address)
            else SuiteIntents.messagesDoorIntent(address)
        val opened = runCatching { startActivity(open) }.isSuccess
        // Zyke Message is not installed: the phone's own messages app, on the same number.
        if (!opened) runCatching { startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.fromParts("smsto", address, null))) }
    }

    private fun answerIfAsked(from: Intent) {
        val callId = from.getStringExtra(InCallIntents.EXTRA_CALL_ID)
        if (demoMode || callId == null) return
        when {
            from.getBooleanExtra(InCallIntents.EXTRA_TRANSCRIBE, false) -> viewModel.onIntent(CallIntent.AnswerAndTranscribe(callId))
            from.getBooleanExtra(InCallIntents.EXTRA_ANSWER, false) -> viewModel.onIntent(CallIntent.AnswerFromNotification(callId))
        }
    }

    /** Over the lock screen and waking the phone: a manifest flag from Android 8.1, window flags before. */
    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    @Composable
    override fun Content(link: SuiteLink?) {
        CompositionLocalProvider(LocalPhonePhotos provides (if (demoMode) NoContactPhotos else AppContactPhotos)) {
            InCallRoute(viewModel)
        }
    }
}
