package com.zyke.message

import com.zyke.message.domain.dialer.WhatsAppApp
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The "Chat on WhatsApp" widget and its dial-pad sheet hand a typed number to WhatsApp and nothing else. These tests read the sources
 * and the manifest so that a change which adds network code, logs or stores a number, reads another app list or widens what the
 * widget can reach fails the build. (Widget behaviour on a real launcher, and WhatsApp's own handling of the link, are not testable here.)
 */
class WidgetPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val main = File("src/main")
    private val code = File(main, "java/com/zyke/message")
    private fun text(path: String) = File(code, path).readText()

    /** Every file that is part of the dialer, on the phone side. */
    private fun dialerFiles(): List<File> = buildList {
        addAll(File(code, "presentation/dialer").listFiles().orEmpty().filter { it.extension == "kt" })
        addAll(File(code, "data/dialer").listFiles().orEmpty().filter { it.extension == "kt" })
        add(File(code, "presentation/DialerSheetActivity.kt"))
        add(File(code, "notifications/WhatsAppDialerWidget.kt"))
        add(File(code, "presentation/settings/DialerSettingsSection.kt"))
        addAll(File("../domain/src/main/kotlin/com/zyke/message/domain/dialer").listFiles().orEmpty().filter { it.extension == "kt" })
    }

    private fun codeOnly(file: File): String = file.readLines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }.joinToString("\n")

    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(File(main, "AndroidManifest.xml")).documentElement

    @Test
    fun theDialerFilesAreWhereThePolicyLooks() {
        val names = dialerFiles().map { it.name }
        for (expected in listOf("DialerSheet.kt", "DialerViewModel.kt", "DialerContract.kt", "CountryPicker.kt", "WhatsAppLauncher.kt", "DialerSheetActivity.kt", "WhatsAppDialerWidget.kt", "DialNumber.kt", "CallingCodes.kt", "DialerPreferencesImpl.kt")) {
            assertTrue("$expected is not found", expected in names)
        }
        dialerFiles().forEach { assertTrue("${it.path} is missing", it.isFile) }
    }

    @Test
    fun noNetworkClassIsUsed_theLinkIsOnlyHandedToThePhone() {
        val network = Regex("HttpURLConnection|openConnection|java\\.net\\.|okhttp|HttpClient|Socket\\(|\\bURL\\(|URLConnection|WebView|INTERNET")
        dialerFiles().forEach { assertFalse("${it.name} touches the network", network.containsMatchIn(codeOnly(it))) }
        // The chat link is built in one place (the domain object) and opened with a plain VIEW intent.
        val launcher = text("presentation/dialer/WhatsAppLauncher.kt")
        assertTrue("Intent(Intent.ACTION_VIEW, Uri.parse(uri))" in launcher && ".setPackage(packageName)" in launcher)
        val domain = File("../domain/src/main/kotlin/com/zyke/message/domain/dialer/DialNumber.kt").readText()
        assertTrue("fun chatUri(digits: String): String = \"https://wa.me/\$digits\"" in domain)
        val links = dialerFiles().filter { Regex("https?://").containsMatchIn(codeOnly(it)) }.map { it.name }
        assertEquals(listOf("DialNumber.kt"), links)
    }

    @Test
    fun aNumberIsNeverLoggedStoredOrPutInAMessage() {
        val logging = Regex("\\bLog\\.|\\b(?:DevLog|AppLog)\\b|\\bTimber\\b|\\bLogger\\b|println\\(|printStackTrace|Crashlytics")
        dialerFiles().forEach { assertFalse("${it.name} logs", logging.containsMatchIn(codeOnly(it))) }
        // The only things written to the preference file are the country and the app; nothing in the dialer writes a file or a database.
        val prefs = text("data/dialer/DialerPreferencesImpl.kt")
        assertEquals(listOf("KEY_COUNTRY", "KEY_APP"), Regex("putString\\((\\w+),").findAll(prefs).map { it.groupValues[1] }.toList())
        val storage = Regex("openFileOutput|FileOutputStream|FileWriter|writeText|SQLite|Room|SharedPreferences\\.Editor|\\.edit\\(\\)")
        dialerFiles().filter { it.name != "DialerPreferencesImpl.kt" }.forEach { assertFalse("${it.name} stores something", storage.containsMatchIn(codeOnly(it))) }
        // The view model passes the number on only inside the link effect; the effects the screen shows carry constant words.
        val vm = codeOnly(File(code, "presentation/dialer/DialerViewModel.kt"))
        assertEquals(2, Regex("Effect\\.ShowMessage\\(").findAll(vm).count() + Regex("emitEffect\\(Effect\\.LaunchWhatsApp").findAll(vm).count())
        assertTrue("Effect.ShowMessage(NOT_INSTALLED)" in vm)
        // No saved instance state, so a typed number is not written to the system's saved state.
        for (f in listOf("presentation/dialer/DialerSheet.kt", "presentation/DialerSheetActivity.kt")) assertFalse(f, "rememberSaveable" in text(f) || "onSaveInstanceState" in text(f))
    }

    @Test
    fun theClipboardIsReadOnlyOnTheExplicitPasteTap() {
        val sheet = text("presentation/dialer/DialerSheet.kt")
        assertEquals(1, Regex("clipboard\\.getText\\(\\)").findAll(sheet).count())
        assertTrue("the read sits in the Paste button's click", Regex("AppButton\\(\"Paste\", \\{ onIntent\\(Intent\\.Paste\\(clipboard\\.getText\\(\\)").containsMatchIn(sheet))
        for (file in dialerFiles().filter { it.name != "DialerSheet.kt" }) {
            assertFalse("${file.name} reads the clipboard", Regex("ClipboardManager|getText\\(\\)|primaryClip|ClipData").containsMatchIn(codeOnly(file)))
        }
    }

    @Test
    fun theManifestAsksOnlyAboutTheTwoWhatsAppPackages() {
        val queries = manifest.getElementsByTagName("queries")
        assertEquals(1, queries.length)
        val children = (queries.item(0) as Element).childNodes.let { nodes -> (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>() }
        assertEquals("only <package> entries, no intent or provider queries", setOf("package"), children.map { it.tagName }.toSet())
        assertEquals(WhatsAppApp.entries.map { it.packageName }.toSet(), children.map { it.getAttributeNS(android, "name") }.toSet())
        assertEquals(listOf("com.whatsapp", "com.whatsapp.w4b"), WhatsAppApp.entries.map { it.packageName })
        // No broad package visibility, and no other app's package name anywhere in the code.
        assertFalse("QUERY_ALL_PACKAGES" in File(main, "AndroidManifest.xml").readText())
        val offenders = code.walkTopDown().filter { it.isFile && it.extension == "kt" && "com.whatsapp" in it.readText() }.map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
        assertEquals(1, File("../domain/src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" && "\"com.whatsapp\"" in it.readText() }.count())
    }

    @Test
    fun theWidgetAndTheSheetAreNamedAsInTheManifest() {
        val activity = ".presentation.DialerSheetActivity"
        val receiver = ".notifications.WhatsAppDialerWidget"
        val names = listOf("activity", "receiver").flatMap { tag ->
            val nodes = manifest.getElementsByTagName(tag)
            (0 until nodes.length).map { (nodes.item(it) as Element).getAttributeNS(android, "name") }
        }
        assertTrue(activity in names && receiver in names)
        assertTrue("SHEET_ACTIVITY = \"com.zyke.message$activity\"" in text("notifications/WhatsAppDialerWidget.kt"))
        assertTrue("RECEIVER_CLASS = \"com.zyke.message$receiver\"" in text("data/dialer/DialerWidgetPinnerImpl.kt"))
        // The widget is a door: it does not import the sheet, and it reads no data and no clipboard.
        val widget = codeOnly(File(code, "notifications/WhatsAppDialerWidget.kt"))
        assertFalse(Regex("ZykeMessagesApplication|container|Clipboard|SharedPreferences|import com\\.zyke\\.message\\.presentation|import com\\.zyke\\.message\\.data").containsMatchIn(widget))
        // Its provider is a home-screen widget that resizes down to one cell and holds no timer.
        val info = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File(main, "res/xml/whatsapp_dialer_widget_info.xml")).documentElement
        assertEquals("home_screen", info.getAttributeNS(android, "widgetCategory"))
        assertEquals("horizontal|vertical", info.getAttributeNS(android, "resizeMode"))
        assertEquals("2", info.getAttributeNS(android, "targetCellWidth"))
        assertEquals("1", info.getAttributeNS(android, "targetCellHeight"))
        assertEquals("0", info.getAttributeNS(android, "updatePeriodMillis"))
        assertEquals("40dp", info.getAttributeNS(android, "minResizeWidth"))
        assertTrue(info.getAttributeNS(android, "description").startsWith("@string/"))
        for (layout in listOf("widget_whatsapp_dialer", "widget_whatsapp_dialer_compact")) {
            assertTrue("$layout needs the id the widget clicks", "@+id/dialer_root" in File(main, "res/layout/$layout.xml").readText())
        }
    }

    @Test
    fun theSheetIsTheOnlyScreen_dismissedByEverythingThatLeavesIt() {
        val activity = text("presentation/DialerSheetActivity.kt")
        assertTrue("Effect.Dismiss -> finish()" in activity)
        assertTrue("if (!isChangingConfigurations) finish()" in activity)
        assertTrue("enableEdgeToEdge()" in activity)
        // Every way out of the sheet (swipe, scrim, Back) is the one Dismiss intent.
        val sheet = text("presentation/dialer/DialerSheet.kt")
        assertTrue("AppBottomSheet(onDismiss = { onIntent(Intent.Dismiss) })" in sheet)
        // The state holder carries no Android type.
        for (f in listOf("presentation/dialer/DialerViewModel.kt", "presentation/dialer/DialerContract.kt")) assertFalse(f, Regex("import android\\.|import androidx\\.compose").containsMatchIn(text(f)))
    }
}
