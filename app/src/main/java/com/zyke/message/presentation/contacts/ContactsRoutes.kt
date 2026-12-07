package com.zyke.message.presentation.contacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.suite.ContactRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

private const val READ_CONTACTS = "android.permission.READ_CONTACTS"
private const val READ_CALL_LOG = "android.permission.READ_CALL_LOG"
private const val PHOTO_SIDE = 720
private const val PHOTO_QUALITY = 88
private const val DENIED_WRITE = "Allow contacts in your phone's settings to change contacts"

/** What a route needs from the host: opening other pages, going back, and telling the person something. */
class ContactsNav(
    val open: (ContactsScreen) -> Unit,
    val back: () -> Unit,
    val replaceWithDetail: (Long) -> Unit,
    val snackbar: SnackbarHostState,
    val scope: CoroutineScope
) {
    fun say(text: String) { scope.launch { snackbar.showSnackbar(text) } }
}

@Composable
fun ContactsHomeRoute(viewModel: ContactsHomeViewModel, nav: ContactsNav, nextUid: () -> Int) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Contacts, and with them the call log for each person's recent calls (Zyke Contacts is an app of its own, apart from Zyke Phone).
    val read = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        val granted = answers[READ_CONTACTS] == true
        val rationale = (context as? android.app.Activity)?.let { ActivityCompat.shouldShowRequestPermissionRationale(it,
            READ_CONTACTS) } == true
        viewModel.onIntent(ContactsHomeContract.Intent.PermissionAnswered(granted, rationale))
    }
    LaunchedEffect(Unit) { viewModel.onIntent(ContactsHomeContract.Intent.Started) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ContactsHomeContract.Effect.RequestRead -> read.launch(arrayOf(READ_CONTACTS, READ_CALL_LOG))
                ContactsHomeContract.Effect.OpenAppSettings -> openAppSettings(context)
                is ContactsHomeContract.Effect.OpenContact -> nav.open(ContactsScreen.Detail(nextUid(), ContactRef.Id(effect.id)))
                ContactsHomeContract.Effect.NewContact -> nav.open(ContactsScreen.Editor(nextUid(), null))
                ContactsHomeContract.Effect.ShowDuplicates -> nav.open(ContactsScreen.Duplicates(nextUid()))
                ContactsHomeContract.Effect.ShowSettings -> nav.open(ContactsScreen.Prefs(nextUid()))
                is ContactsHomeContract.Effect.ShowMessage -> nav.say(effect.text)
            }
        }
    }
    BackHandler(enabled = state.openGroup != null) { viewModel.onIntent(ContactsHomeContract.Intent.GroupClosed) }
    ContactsHomeScreen(state, viewModel::onIntent)
}

@Composable
fun ContactDetailRoute(viewModel: ContactDetailViewModel, ref: ContactRef, nav: ContactsNav, onUndo: (ContactDraft) -> Unit,
    nextUid: () -> Int) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askWrite = rememberWriteGate<ContactDetailContract.Intent>({ viewModel.onIntent(it) }, { nav.say(DENIED_WRITE) })
    LaunchedEffect(ref) { viewModel.onIntent(ContactDetailContract.Intent.Started(ref)) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ContactDetailContract.Effect.Edit -> nav.open(ContactsScreen.Editor(nextUid(), effect.id))
                is ContactDetailContract.Effect.Share -> shareContact(context, effect.name, effect.vcard)
                is ContactDetailContract.Effect.WriteEmail -> writeEmail(context, effect.address)
                is ContactDetailContract.Effect.Copy -> {
                    copyToClipboard(context, effect.label, effect.text)
                    nav.say("${effect.label} copied")
                }
                is ContactDetailContract.Effect.OpenMap -> openMap(context, effect.query)
                is ContactDetailContract.Effect.OpenWebsite -> openWebsite(context, effect.url)
                is ContactDetailContract.Effect.NeedWrite -> askWrite(effect.then)
                is ContactDetailContract.Effect.Deleted -> {
                    nav.back()
                    showUndo(nav, "Deleted ${effect.name.ifEmpty { "contact" }}") { onUndo(effect.restore) }
                }
                is ContactDetailContract.Effect.ShowMessage -> nav.say(effect.text)
            }
        }
    }
    ContactDetailScreen(state, viewModel::onIntent, nav.back)
}

private fun showUndo(nav: ContactsNav, text: String, undo: () -> Unit) {
    nav.scope.launch {
        nav.snackbar.currentSnackbarData?.dismiss()
        if (nav.snackbar.showSnackbar(text, actionLabel = "Undo") == SnackbarResult.ActionPerformed) undo()
    }
}

@Composable
fun ContactEditorRoute(viewModel: ContactEditorViewModel, screen: ContactsScreen.Editor, nav: ContactsNav) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askWrite = rememberWriteGate<ContactEditorContract.Intent>({ viewModel.onIntent(it) }, { nav.say(DENIED_WRITE) })
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val bytes = uri?.let { photoBytes(context, it) }
        when {
            bytes != null -> viewModel.onIntent(ContactEditorContract.Intent.PhotoPicked(bytes))
            uri != null -> nav.say("Could not use that picture")
        }
    }
    LaunchedEffect(screen.uid) { viewModel.onIntent(ContactEditorContract.Intent.Started(screen.id, screen.number, screen.name)) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ContactEditorContract.Effect.PickPhoto -> pick.launch("image/*")
                is ContactEditorContract.Effect.NeedWrite -> askWrite(effect.then)
                is ContactEditorContract.Effect.Saved -> if (screen.id == null) nav.replaceWithDetail(effect.id) else nav.back()
                ContactEditorContract.Effect.Close -> nav.back()
                is ContactEditorContract.Effect.ShowMessage -> nav.say(effect.text)
            }
        }
    }
    ContactEditorScreen(state, viewModel::onIntent)
}

@Composable
fun DuplicatesRoute(viewModel: DuplicatesViewModel, nav: ContactsNav, nextUid: () -> Int) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askWrite = rememberWriteGate<DuplicatesContract.Intent>({ viewModel.onIntent(it) }, { nav.say(DENIED_WRITE) })
    LaunchedEffect(Unit) { viewModel.onIntent(DuplicatesContract.Intent.Started) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is DuplicatesContract.Effect.NeedWrite -> askWrite(effect.then)
                is DuplicatesContract.Effect.OpenContact -> nav.open(ContactsScreen.Detail(nextUid(), ContactRef.Id(effect.id)))
                is DuplicatesContract.Effect.ShowMessage -> nav.say(effect.text)
            }
        }
    }
    DuplicatesScreen(state, viewModel::onIntent, nav.back)
}

@Composable
fun ContactsPrefsRoute(viewModel: ContactsPrefsViewModel, nav: ContactsNav) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askWrite = rememberWriteGate<ContactsPrefsContract.Intent>({ viewModel.onIntent(it) }, { nav.say(DENIED_WRITE) })
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.onIntent(ContactsPrefsContract.Intent.ImportPicked(it.toString())) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        uri?.let { viewModel.onIntent(ContactsPrefsContract.Intent.ExportPicked(it.toString())) }
    }
    LaunchedEffect(Unit) { viewModel.onIntent(ContactsPrefsContract.Intent.Started) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ContactsPrefsContract.Effect.PickImport -> importer.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory",
                    "text/plain", "*/*"))
                is ContactsPrefsContract.Effect.PickExport -> exporter.launch(effect.fileName)
                is ContactsPrefsContract.Effect.NeedWrite -> askWrite(effect.then)
                is ContactsPrefsContract.Effect.ShowMessage -> nav.say(effect.text)
            }
        }
    }
    ContactsPrefsScreen(state, viewModel::onIntent, nav.back)
}

/** The picked picture as JPEG bytes no larger than the system's contact photo (720 px a side), or null when it cannot be read. */
private fun photoBytes(context: Context, uri: Uri): ByteArray? = try {
    val source = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    source?.let { bitmap ->
        val scale = minOf(1f, PHOTO_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(),
            true) else bitmap
        ByteArrayOutputStream().also { sized.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, it) }.toByteArray()
    }
} catch (_: java.io.IOException) {
    null
} catch (_: SecurityException) {
    null
}
