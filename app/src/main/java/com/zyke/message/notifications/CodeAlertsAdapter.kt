package com.zyke.message.notifications

import android.content.Context
import com.zyke.message.domain.device.CodeAlertFacts
import com.zyke.message.domain.classification.MessageClassifier
import com.zyke.message.domain.device.CodeAlertsSystem

/** What the phone allows for one-time-code alerts, the receiver that follows the switches and the alert channels, for the settings screens. */
class CodeAlertsAdapter(context: Context) : CodeAlertsSystem {
    private val app = context.applicationContext

    override fun facts(switchedOn: Boolean, readingPaused: Boolean): CodeAlertFacts = LiveAlerts.facts(app, switchedOn, readingPaused)

    override fun refreshReceiver() = LiveAlerts.refreshReceiver(app)

    override fun ensureChannels() = LiveAlerts.ensureChannels(app)

    override fun postTest(classifier: MessageClassifier): Boolean = LiveAlerts.postTest(app, classifier)
}
