package com.zyke.message.presentation.suite

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.suite.AppSuiteIcons
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteCopy
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.suite.SuiteContract.AppRow
import com.zyke.message.presentation.suite.SuiteContract.Effect
import com.zyke.message.presentation.suite.SuiteContract.Intent
import com.zyke.message.presentation.suite.SuiteContract.State
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.motion.rememberHaptics

/**
 * The page's body for Settings. Its view model needs only domain ports that the Application installed (`AppSuiteIcons`, `AppSuiteNavigator`),
 * so it is made here, in the activity's store, and no container is involved.
 */
@Composable
fun SuiteSettingsContent(appearance: String = "", onOpenAppearance: () -> Unit = {}) {
    val activity = findActivity(LocalContext.current) ?: return
    val viewModel = remember(activity) {
        ViewModelProvider(activity, SuiteViewModel.Factory(AppSuiteIcons, AppSuiteNavigator, AppDemo.active))[SuiteViewModel::class.java]
    }
    SuiteRoute(viewModel, appearance, onOpenAppearance)
}

private fun findActivity(context: Context): ComponentActivity? = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
    .filterIsInstance<ComponentActivity>().firstOrNull()

@Composable
fun SuiteRoute(viewModel: SuiteViewModel, appearance: String = "", onOpenAppearance: () -> Unit = {}) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The phone, or a launcher, may have changed an icon while the page was behind another screen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(Intent.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is Effect.ShowMessage -> Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
            }
        }
    }
    SuiteScreen(state, viewModel::onIntent, appearance = appearance, onOpenAppearance = onOpenAppearance)
}

/** Stateless: [state] in, [onIntent] out. One card that says what this is, one with the four apps, one about accounts. */
@Composable
fun SuiteScreen(
    state: State,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
    appearance: String = "",
    onOpenAppearance: () -> Unit = {}
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        FintechCard(Modifier.fillMaxWidth()) {
            Text(SuiteCopy.INTRO_TITLE, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Caption(SuiteCopy.INTRO_BODY, Modifier.padding(top = Spacing.xs), maxLines = 6)
        }
        FintechCard(Modifier.fillMaxWidth()) {
            state.rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.sm))
                AppRowItem(row, state.demo, onIntent)
            }
        }
        if (state.demo) Caption(SuiteCopy.DEMO_NOTE, maxLines = 2)
        FintechCard(Modifier.fillMaxWidth()) {
            Text(SuiteCopy.APPEARANCE_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Caption(
                SuiteCopy.APPEARANCE_BODY + if (appearance.isEmpty()) "" else " Now: $appearance.",
                Modifier.padding(top = Spacing.xs, bottom = Spacing.md), maxLines = 6
            )
            AppButton(SuiteCopy.APPEARANCE_ACTION, onOpenAppearance, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
        }
        FintechCard(Modifier.fillMaxWidth()) {
            Text(SuiteCopy.ACCOUNTS_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Caption(SuiteCopy.ACCOUNTS_BODY, Modifier.padding(top = Spacing.xs, bottom = Spacing.md), maxLines = 6)
            AppButton(SuiteCopy.ACCOUNTS_BUTTON, { onIntent(Intent.AccountsTapped) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
        }
        Caption(SuiteCopy.HIDE_NOTE, maxLines = 3)
    }
}

@Composable
private fun AppRowItem(row: AppRow, demo: Boolean, onIntent: (Intent) -> Unit) {
    val toggleLabel = SuiteCopy.switchLabel(row.app)
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).then(
                if (row.canToggle && !demo) {
                    Modifier
                        .toggleable(
                            value = row.shown, role = Role.Switch,
                            onValueChange = {
                                haptics.tick()
                                onIntent(Intent.IconSwitched(row.app, it))
                            }
                        )
                        .semantics { contentDescription = toggleLabel }
                } else {
                    Modifier
                }
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            AppIconPreview(row.app)
            Column(Modifier.weight(1f)) {
                Text(row.app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Caption(row.app.tagline, maxLines = 3)
                Caption(row.status, maxLines = 2)
            }
            if (row.app.iconCanBeHidden) {
                Switch(checked = row.shown, onCheckedChange = null, enabled = row.canToggle && !demo)
            }
        }
        if (row.app != SuiteApps.MESSAGES) {
            AppButton(
                SuiteCopy.openLabel(row.app), { onIntent(Intent.OpenTapped(row.app)) },
                Modifier.fillMaxWidth(), style = ButtonStyle.TONAL, size = ButtonSize.COMPACT, enabled = row.canOpen
            )
        }
    }
}

/** The app's launcher icon, drawn small the way a launcher draws it: the background and the glyph, 108 units wide, the middle 72 shown in a circle. */
@Composable
private fun AppIconPreview(app: SuiteApps) {
    Box(Modifier.size(PREVIEW_SIZE).clip(CircleShape), contentAlignment = Alignment.Center) {
        Image(painter = painterResource(iconBackground(app)), contentDescription = null, modifier = Modifier.requiredSize(LAYER_SIZE))
        Image(painter = painterResource(iconGlyph(app)), contentDescription = null, modifier = Modifier.requiredSize(LAYER_SIZE))
    }
}

private val PREVIEW_SIZE = 44.dp
private val LAYER_SIZE = 66.dp

private fun iconBackground(app: SuiteApps): Int = when (app) {
    SuiteApps.MESSAGES -> R.drawable.ic_launcher_background
    SuiteApps.PHONE -> R.drawable.ic_launcher_phone_background
    SuiteApps.CONTACTS -> R.drawable.ic_launcher_contacts_background
    SuiteApps.CALENDAR -> R.drawable.ic_launcher_calendar_background
}

private fun iconGlyph(app: SuiteApps): Int = when (app) {
    SuiteApps.MESSAGES -> R.drawable.zyke_icon
    SuiteApps.PHONE -> R.drawable.ic_launcher_phone_foreground
    SuiteApps.CONTACTS -> R.drawable.ic_launcher_contacts_foreground
    SuiteApps.CALENDAR -> R.drawable.ic_launcher_calendar_foreground
}
