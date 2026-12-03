package com.zyke.message.presentation.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons

/** The "more" button of Zyke Phone's title bars: Recorded calls, Settings and the Default phone app page. Opening it asks nothing of the system. */
@Composable
internal fun PhoneMenu(onIntent: (Intent) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        SuiteGlyphButton(SuiteIcons.More, "More options", { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Recorded calls") },
                onClick = {
                    open = false
                    openRecordings(context)
                }
            )
            DropdownMenuItem(
                text = { Text("Settings") },
                onClick = {
                    open = false
                    onIntent(Intent.OpenSettings)
                }
            )
            DropdownMenuItem(
                text = { Text(DefaultPhoneCopy.MENU_ENTRY) },
                onClick = {
                    open = false
                    onIntent(Intent.OpenDefaultPhone)
                }
            )
        }
    }
}
