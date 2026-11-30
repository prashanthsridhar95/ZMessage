package com.zyke.message.presentation.backup

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Text
import com.zyke.message.R
import com.zyke.message.presentation.motion.enterOnce
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole
import com.zyke.message.presentation.messages.components.Caption
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Shown once on a fresh install, before the first screen: a calm "Welcome back" that offers to bring a setup back
 * from this phone's Android backup (when Android restored the file) or from the person's Google Drive, or to start
 * fresh. Nothing is restored without the PIN, and nothing is sent anywhere until the person picks Google Drive.
 */
@Composable
internal fun WelcomeBack(onFinished: () -> Unit) {
    val viewModel = LocalWelcomeBack.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val finished by rememberUpdatedState(onFinished)
    DisposableEffect(viewModel) {
        viewModel.onIntent(WelcomeBackContract.Intent.Shown)
        onDispose { viewModel.onIntent(WelcomeBackContract.Intent.Hidden) }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                WelcomeBackContract.Effect.Finished -> finished()
            }
        }
    }
    var restore by remember { mutableStateOf<RestoreSource?>(null) }
    var chosenFile by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickFile = rememberRestoreFilePicker { chosenFile = it; restore = RestoreSource.FILE }
    // If the backup parts cannot be built for any reason, Welcome still works: it offers "Start fresh" only.
    val restorable = state.available
    val phoneFileMade = state.phoneBackupMadeAt

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xxl, vertical = Spacing.xxxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        // The same hero as the permission pages: an icon tile, the headline, one line of promise; it rises in once.
        val gate = com.zyke.message.presentation.motion.rememberEnterGate()
        com.zyke.message.presentation.common.StateIcon(R.drawable.ic_wallet_24, Modifier.enterOnce(gate, 0))
        Text(
            "Welcome back?",
            Modifier.semantics { heading() }.enterOnce(gate, 1),
            style = TypeRole.headline, color = MaterialTheme.colorScheme.primary
        )
        Caption("Bring your setup back, if you used Zyke Message before. Your messages stay on the phone.", Modifier.enterOnce(gate, 2), maxLines = 3)
        com.zyke.message.presentation.common.LearnMore("Your plan, limits, cards, goals, reminders, events, names and settings come back. Your messages are read again by themselves.")
        val made = phoneFileMade
        if (restorable && made != null) {
            val whenMade = if (made > 0) " made " + DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()).format(java.time.Instant.ofEpochMilli(made).atZone(ZoneId.systemDefault())) else ""
            Caption("Android brought back a backup$whenMade. You need the PIN you chose.", maxLines = 3)
            AppButton("Restore your setup from this phone's backup", { restore = RestoreSource.PHONE }, Modifier.fillMaxWidth())
        }
        if (restorable) {
            AppButton(
                "Restore from Google Drive", { restore = RestoreSource.DRIVE }, Modifier.fillMaxWidth(),
                style = if (made != null) ButtonStyle.OUTLINE else ButtonStyle.PRIMARY
            )
            Caption("Signing in to Google only happens if you choose this. Only the app's own hidden folder in your Drive is read.", maxLines = 3)
            AppButton("Restore from a file", pickFile, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
            Caption("A backup file you saved: from your backup folder, or an export. You need the PIN or passphrase.", maxLines = 3)
        }
        AppButton("Start fresh", { viewModel.onIntent(WelcomeBackContract.Intent.StartFreshTapped) }, Modifier.fillMaxWidth(), style = if (!restorable) ButtonStyle.PRIMARY else ButtonStyle.OUTLINE)
        if (made != null) Caption("Starting fresh also removes the old backup file from this phone.", maxLines = 2)
        // One quiet line, not a gate: the terms are one tap away and nothing here blocks the person.
        Caption("By continuing you agree to the Terms and Privacy.", maxLines = 2)
        com.zyke.message.presentation.settings.SeeWhatIsSentLink(label = "Read the terms and privacy")
    }
    if (restorable) restore?.let { RestoreFlow(it, { restore = null; chosenFile = null }, chosenFile) }
}
