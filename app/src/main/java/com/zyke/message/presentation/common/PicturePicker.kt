package com.zyke.message.presentation.common

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle

/**
 * The one way to give something a picture, wherever a picture can be set (a sender, a receiver, an account): tapping
 * its photo opens a sheet to choose where from, the person's own photos or a Google image search for [label] inside
 * the app. [key] is what the picture is kept under. [label] is the name the person sees (their nickname when they gave one,
 * see [com.zyke.message.domain.nickname.PictureSearchQuery]), never the sender's raw header or an account number;
 * [alternative] is the name in the message, offered as a second search. Returns what to call to start, or null where pictures
 * are not available.
 */
@Composable
fun rememberPicturePicker(key: String, label: String, alternative: String? = null, logoName: String? = null): (() -> Unit)? {
    val store = LocalImageStore.current ?: return null
    // Demo mode: no photos from the gallery and no web search.
    if (com.zyke.message.domain.demo.AppDemo.active) return null
    val context = LocalContext.current
    val logoList = remember(context) { (context.applicationContext as com.zyke.message.ZykeMessagesApplication).container.logoList }
    // 0 nothing open, 1 choosing where from, 2 searching the web.
    var step by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            // Saved by the store, not on this screen's scope: it must finish even if the screen has gone by the time the photo comes back.
            store.saveChosenDetached(key, uri) { saved ->
                // A photo from the phone has no web address: an address recorded for the earlier picture no longer describes this one.
                if (saved) logoName?.let(logoList::forget)
                else Toast.makeText(context, "Couldn't use that image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (step == 1) {
        AppBottomSheet({ step = 0 }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add a picture", Modifier.heading(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                PictureSource("From this phone", "Choose a photo from your gallery") {
                    step = 0
                    launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                PictureSource("From the web", "Search Google Images for \"$label\" and tap the one you want") { step = 2 }
            }
        }
    }
    if (step == 2) {
        ImageSearchSheet(
            query = label, alternative = alternative, store = store, onDismiss = { step = 0 },
            onUse = { bitmap, address ->
                store.saveChosenBitmapDetached(key, bitmap) { saved ->
                    if (saved) {
                        // Remember where the picture came from (the web address, never the picture), for "Export logo list" in Settings.
                        if (logoName != null) {
                            if (address == null || !logoList.record(logoName, address)) logoList.forget(logoName)
                        }
                        step = 0
                    } else {
                        Toast.makeText(context, "Couldn't use that image", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
    return { step = 1 }
}

@Composable
private fun PictureSource(title: String, description: String, onClick: () -> Unit) {
    FintechCard(onClick = onClick) {
        RowTitle(title)
        Caption(description, maxLines = 2)
    }
}
