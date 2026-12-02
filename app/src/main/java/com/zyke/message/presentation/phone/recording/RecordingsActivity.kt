package com.zyke.message.presentation.phone.recording

import android.content.Context
import android.content.Intent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.recording.AppRecordingPlayers
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.suite.SuiteAppActivity

/**
 * The Recordings screen as a page of its own (not exported, no filter): opened from the Call recording settings page, and by name from Phone's
 * History for its "Recorded" filter ([intent], optionally for one number). It only wires the recording ports in; the playback and the list are
 * [RecordingsRoute]. Demo mode shows made-up recordings with no audio.
 */
class RecordingsActivity : SuiteAppActivity(SuiteApps.PHONE) {
    private val viewModel: RecordingsViewModel by viewModels {
        RecordingsViewModel.Factory(
            AppRecording.recordings, AppRecording.coordinator, AppRecordingPlayers.create(),
            intent.getStringExtra(EXTRA_NUMBER)?.take(MAX_NUMBER), AppDemo.active
        )
    }

    @Composable
    override fun Content(link: SuiteLink?) {
        RecordingsRoute(viewModel) { finish() }
    }

    companion object {
        const val EXTRA_NUMBER = "com.zyke.message.extra.RECORDINGS_NUMBER"
        private const val MAX_NUMBER = 64

        /** The intent that opens the Recordings screen, for [number] only when given. */
        fun intent(context: Context, number: String? = null): Intent =
            Intent(context, RecordingsActivity::class.java).apply { if (number != null) putExtra(EXTRA_NUMBER, number) }
    }
}
