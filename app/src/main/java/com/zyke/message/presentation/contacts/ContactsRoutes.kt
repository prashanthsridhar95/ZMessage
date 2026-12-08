package com.zyke.message.presentation.contacts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.suite.ContactRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val READ_CONTACTS = "android.permission.READ_CONTACTS"
private const val READ_CALL_LOG = "android.permission.READ_CALL_LOG"
/** The longest side a picked picture is decoded at for framing: sharp enough for a 720 px square from a part of it. */
private const val PICK_SIDE = 2048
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
    // The picked picture waits here while the person frames it (PhotoCropper); only the square they keep reaches the editor.
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        nav.scope.launch {
            val picture = withContext(Dispatchers.IO) { pictureOf(context, uri) }
            if (picture != null) cropping = picture else nav.say("Could not use that picture")
        }
    }
    cropping?.let { picture ->
        PhotoCropper(
            picture, name = listOf(state.given, state.family).filter { it.isNotBlank() }.joinToString(" "),
            onDone = { square ->
                cropping = null
                nav.scope.launch {
                    val bytes = withContext(Dispatchers.Default) { jpeg(croppedBitmap(picture, square)) }
                    viewModel.onIntent(ContactEditorContract.Intent.PhotoPicked(bytes))
                }
            },
            onCancel = { cropping = null }
        )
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

/**
 * The picked picture to frame: upright (a camera photo's rotation applied, Android 9 and later), at most [PICK_SIDE] px on its longer side
 * so a large photo fits in memory, and in ordinary memory so it can be cut. Null when it cannot be read.
 */
private fun pictureOf(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val longer = maxOf(info.size.width, info.size.height)
            if (longer > PICK_SIDE) {
                val scale = PICK_SIDE.toFloat() / longer
                val width = (info.size.width * scale).toInt().coerceAtLeast(1)
                decoder.setTargetSize(width, (info.size.height * scale).toInt().coerceAtLeast(1))
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PICK_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
} catch (_: java.io.IOException) {
    null
} catch (_: SecurityException) {
    null
} catch (_: OutOfMemoryError) {
    null
}

/** [bitmap] as the JPEG bytes the editor saves. */
private fun jpeg(bitmap: Bitmap): ByteArray =
    ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, it) }.toByteArray()
