package com.zyke.message

import android.app.Application
import com.zyke.message.data.diag.BlackBox
import com.zyke.message.di.AppContainer

class ZykeMessagesApplication : Application() {
    /**
     * Built on first use rather than in [onCreate], so a failure while building it takes down the screen that asked,
     * not the whole process: the "Share logs" shortcut (a separate screen that never asks for it) keeps working.
     */
    val container: AppContainer by lazy {
        // Demo mode (see DemoMode): a process is either wholly the real app or wholly the made-up demo, decided here once.
        // The demo container is built over a DemoContext, so none of its stores can reach the real preference files.
        if (com.zyke.message.data.demo.DemoMode.active) AppContainer(com.zyke.message.data.demo.DemoContext(this), demo = true) else AppContainer(this)
    }

    /** Connects the `:domain` ports to their data implementations; cheap, and safe before anything else is started. */
    private fun installPorts() {
        val log = com.zyke.message.data.diag.DevLogAdapter(this)
        com.zyke.message.domain.diag.AppLog.install(log)
        com.zyke.message.domain.diag.AppDeveloper.install(log)
        com.zyke.message.domain.demo.AppDemo.install(com.zyke.message.data.demo.DemoModeAdapter(this, com.zyke.message.presentation.RestartActivity.Companion::restartApp))
        com.zyke.message.domain.device.AppTier.install(com.zyke.message.data.perf.DeviceTierAdapter())
        com.zyke.message.domain.trip.AppTripTracking.install(
            com.zyke.message.notifications.FlightTrackingAdapter(this),
            com.zyke.message.notifications.TrainTrackingAdapter(this),
            com.zyke.message.notifications.LiveUpdatesAdapter(this)
        )
        com.zyke.message.domain.places.AppPlaces.install(com.zyke.message.notifications.PlacesSystemAdapter(this))
        com.zyke.message.domain.privacy.AppDataEraser.install(com.zyke.message.notifications.DataEraserAdapter(this))
        com.zyke.message.domain.sharing.AppCodeSharingSystem.install(com.zyke.message.notifications.CodeSharer.Adapter(this))
        com.zyke.message.domain.balance.AppBalanceSender.install(com.zyke.message.notifications.BalanceRequester.Adapter(this))
        com.zyke.message.domain.device.AppCodeAlerts.install(com.zyke.message.notifications.CodeAlertsAdapter(this))
        com.zyke.message.domain.scheduling.AppSystemSchedules.install(com.zyke.message.notifications.SystemSchedulesAdapter(this))
        com.zyke.message.domain.diag.AppLogSharing.install(com.zyke.message.data.diag.LogShareAdapter(this))
        com.zyke.message.domain.suite.AppSuiteNavigator.install(com.zyke.message.presentation.suite.SuiteLauncher(this))
        com.zyke.message.domain.suite.AppSuiteIcons.install(com.zyke.message.data.suite.SuiteIconsAdapter(this))
        // The call ports hold no call until the phone binds the call service, which happens only while Zyke Phone is the default phone app.
        // CNAP: the caller names the network sends, kept on this phone so Recents can name a caller who is not a contact.
        com.zyke.message.domain.phone.AppNetworkCallerNames.install(com.zyke.message.data.phone.PrefsNetworkCallerNames(this))
        com.zyke.message.domain.phone.AppVoicemailNumbers.install(com.zyke.message.data.phone.PrefsVoicemailNumbers(this))
        val calls = com.zyke.message.data.phone.incall.TelecomCallBridge.of(this)
        com.zyke.message.domain.phone.incall.AppInCall.install(calls, calls)
        com.zyke.message.domain.phone.incall.AppDialerRole.install(com.zyke.message.data.phone.incall.DialerRoleAdapter(this))
        com.zyke.message.domain.phone.AppMissedCallAlerts.install(com.zyke.message.notifications.MissedCallNotifier.Alerts(this))
        // Call recording: private files, the microphone, a foreground service; Demo mode answers from memory (AppRecording).
        val recordingStorage = com.zyke.message.data.phone.recording.RecordingStorage(this)
        val recordings = com.zyke.message.data.phone.recording.FileRecordingsRepository(this, recordingStorage)
        val microphone = com.zyke.message.data.phone.recording.MicrophoneAccess(this)
        com.zyke.message.domain.phone.recording.AppRecording.install(
            com.zyke.message.data.phone.recording.MediaCallRecorder(
                this, recordingStorage, recordings, microphone, com.zyke.message.notifications.ServiceRecordingHost(this),
                System::currentTimeMillis
            ),
            recordings, com.zyke.message.data.phone.recording.RecordingPrefs(this), microphone, System::currentTimeMillis
        )
        com.zyke.message.domain.phone.screening.AppTranscriber.install(
            com.zyke.message.data.phone.screening.SpeechCallTranscriber(this, microphone)
        )
        com.zyke.message.domain.phone.recording.AppRecordingTranscriber.install(
            com.zyke.message.data.phone.screening.SpeechFileTranscriber(this)
        )
        com.zyke.message.domain.phone.recording.AppRecordingPlayers.install {
            com.zyke.message.data.phone.recording.MediaPlayerRecordingPlayer(this)
        }
        com.zyke.message.domain.phone.incall.AppCallContextSources.install(
            com.zyke.message.data.phone.CallContextAdapter({ container.callLog }, { container.messagePreviews })
        )
        val contactSettings = com.zyke.message.data.contacts.ContactsSettingsStore(this)
        com.zyke.message.domain.contacts.AppContacts.install(com.zyke.message.data.contacts.ContactsProviderReader(this, contactSettings))
        com.zyke.message.domain.contacts.AppContactPhotos.install(com.zyke.message.data.contacts.ContactPhotoAdapter(this))
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.zyke.message.data.diag.DevLog.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.zyke.message.data.diag.DevLog.d("memory") { "the whole phone is low on memory" }
    }

    override fun onCreate() {
        super.onCreate()
        // Before anything else, so even a crash while the rest starts is recorded (black box; independent of developer mode).
        BlackBox.install(this)
        // The ports the screens and view models see these through (`:domain` interfaces; the data classes do the work).
        installPorts()
        // The tiny restart helper (RestartActivity, its own process) only starts the app again; it needs none of the rest.
        if (com.zyke.message.presentation.RestartActivity.isRestartProcess()) return
        // Then: is this the demo? Everything below, and every receiver that wakes this process, goes by the answer.
        com.zyke.message.data.demo.DemoMode.init(this)
        if (!com.zyke.message.data.demo.DemoMode.active) com.zyke.message.data.demo.DemoMode.cleanUp(this)
        // Then the verbose developer log, which writes only when developer mode is on.
        runCatching { com.zyke.message.data.diag.DevLog.init(this) }.onFailure { BlackBox.mark("lifecycle", "developer log could not start: ${it.javaClass.simpleName}") }
        // Whether this is a low-end phone: a cached answer at once, worked out on a background thread the first time.
        runCatching { com.zyke.message.data.perf.LowEnd.init(this) }
        BlackBox.mark("lifecycle", "building the container")
        runCatching { container }.onFailure { BlackBox.mark("lifecycle", "container failed: ${it.javaClass.simpleName}") }
        // The stores are built on first use; start building them now, in parallel and off the main thread, so the
        // first frame is not what pays for reading each one's saved data.
        runCatching { container.warmUp() }
        BlackBox.mark("lifecycle", "start-up done")
        com.zyke.message.data.diag.DevLog.d("app") { "container ready" }
    }
}
