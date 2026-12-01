package com.zyke.message.presentation.contacts

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.common.LocalPageHost
import com.zyke.message.presentation.common.LocalSheetHost
import com.zyke.message.presentation.common.PageHost
import com.zyke.message.presentation.common.PageHostLayer
import com.zyke.message.presentation.common.PrivateSnackbarHost
import com.zyke.message.presentation.common.ProvideResponsive
import com.zyke.message.presentation.common.SheetHost
import com.zyke.message.presentation.common.SheetHostLayer

/**
 * The whole Zyke Contacts app: the home at the bottom, pages (a contact, the editor, duplicates, settings) pushed above it, and the
 * `SuiteLink` the app was opened with. The stack is remembered across rotation. Each page's view model is created from [deps] and kept
 * for as long as the page is on the stack. It reads no container: everything arrives through [deps].
 */
@Composable
fun ContactsApp(deps: ContactsDeps, link: SuiteLink?) {
    val activity = LocalContext.current as ComponentActivity
    val pageHost = remember { PageHost() }
    val sheetHost = remember { SheetHost() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val stack = rememberSaveable(saver = listSaver(save = { list -> list.map { it.encode() } },
        restore = { saved -> restoreStack(saved) })) {
        mutableStateListOf<ContactsScreen>()
    }
    var counter by rememberSaveable { mutableIntStateOf(1) }
    val nextUid = { counter++ }
    val nav = remember(stack) {
        ContactsNav(
            open = { stack.add(it) },
            back = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) },
            replaceWithDetail = { id ->
                if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                stack.add(ContactsScreen.Detail(counter++, ContactRef.Id(id)))
            },
            snackbar = snackbar, scope = scope
        )
    }
    LaunchedEffect(link) { ContactsScreen.forLink(counter++, link)?.let { stack.add(it) } }
    val home = remember { ViewModelProvider(activity, ContactsHomeViewModel.Factory(deps))["home", ContactsHomeViewModel::class.java] }
    val restore: (ContactDraft) -> Unit = { home.onIntent(ContactsHomeContract.Intent.RestoreTapped(it)) }
    ProvideResponsive(isLowEnd = false) {
        CompositionLocalProvider(
            LocalPageHost provides pageHost, LocalSheetHost provides sheetHost, LocalAppSnackbar provides snackbar,
            LocalContactPhotos provides ContactPhotoBridge.of(deps)
        ) {
            Box(Modifier.fillMaxSize()) {
                ContactsHomeRoute(home, nav, nextUid)
                stack.toList().forEach { screen -> key(screen.uid) { PageFor(screen, activity, deps, nav, restore, nextUid) } }
                PageHostLayer(pageHost)
                SheetHostLayer(sheetHost)
                PrivateSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }
    }
}

private fun restoreStack(saved: List<String>): androidx.compose.runtime.snapshots.SnapshotStateList<ContactsScreen> =
    mutableStateListOf<ContactsScreen>().apply { saved.mapNotNullTo(this) { ContactsScreen.decode(it) } }

@Composable
private fun PageFor(
    screen: ContactsScreen,
    activity: ComponentActivity,
    deps: ContactsDeps,
    nav: ContactsNav,
    onUndo: (ContactDraft) -> Unit,
    nextUid: () -> Int
) {
    when (screen) {
        is ContactsScreen.Detail -> ContactDetailRoute(model(activity, screen, ContactDetailViewModel.Factory(deps)), screen.ref, nav,
            onUndo, nextUid)
        is ContactsScreen.Editor -> ContactEditorRoute(model(activity, screen, ContactEditorViewModel.Factory(deps)), screen, nav)
        is ContactsScreen.Duplicates -> DuplicatesRoute(model(activity, screen, DuplicatesViewModel.Factory(deps)), nav, nextUid)
        is ContactsScreen.Prefs -> ContactsPrefsRoute(model(activity, screen, ContactsPrefsViewModel.Factory(deps)), nav)
    }
}

@Composable
private inline fun <reified VM : ViewModel> model(activity: ComponentActivity, screen: ContactsScreen,
    factory: ViewModelProvider.Factory): VM =
    remember(screen.uid) { ViewModelProvider(activity, factory)["${screen.javaClass.simpleName}-${screen.uid}", VM::class.java] }
