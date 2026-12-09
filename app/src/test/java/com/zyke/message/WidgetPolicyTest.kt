package com.zyke.message

import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.testsupport.Sources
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
    private val main get() = File(Sources.appRoot(), "src/main")
    /** The text of the file that declares [symbol] (`"class WhatsAppDialerWidget"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text

    /** Every file that is part of the dialer, on the phone side. */
    private fun dialerFiles(): List<Sources.SourceFile> =
        (Sources.presentation("dialer") + Sources.data("dialer") + Sources.domain("dialer") +
            Sources.declaringAll("class DialerSheetActivity", "class WhatsAppDialerWidget", "fun DialerSettingsSection")).files

    private fun codeOnly(file: Sources.SourceFile): String = file.text.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }.joinToString("\n")

    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(File(main, "AndroidManifest.xml")).documentElement

    @Test
    fun theDialerFilesAreWhereThePolicyLooks() {
        val names = dialerFiles().map { it.name }
        for (expected in listOf(Sources.declaring("fun DialerSheet").name, Sources.declaring("class DialerViewModel").name, Sources.declaring("object DialerContract").name, Sources.declaring("fun CountryPickerSheet").name, Sources.declaring("object WhatsAppLauncher").name, Sources.declaring("class DialerSheetActivity").name, Sources.declaring("class WhatsAppDialerWidget").name, Sources.declaring("object DialNumber").name, Sources.declaring("object CallingCodes").name, Sources.declaring("class DialerPreferencesImpl").name)) {
            assertTrue("$expected is not found", expected in names)
        }
        dialerFiles().forEach { assertTrue("${it.path} is empty", it.text.isNotBlank()) }
    }

    @Test
    fun noNetworkClassIsUsed_theLinkIsOnlyHandedToThePhone() {
        val network = Regex("HttpURLConnection|openConnection|java\\.net\\.|okhttp|HttpClient|Socket\\(|\\bURL\\(|URLConnection|WebView|INTERNET")
        dialerFiles().forEach { assertFalse("${it.name} touches the network", network.containsMatchIn(codeOnly(it))) }
        // The chat link is built in one place (the domain object) and opened with a plain VIEW intent.
        val launcher = text("object WhatsAppLauncher")
        assertTrue("Intent(Intent.ACTION_VIEW, Uri.parse(uri))" in launcher && ".setPackage(packageName)" in launcher)
        val domain = Sources.declaring("object DialNumber").text
        assertTrue("fun chatUri(digits: String): String = \"https://wa.me/\$digits\"" in domain)
        val links = dialerFiles().filter { Regex("https?://").containsMatchIn(codeOnly(it)) }.map { it.name }
        assertEquals(listOf(Sources.declaring("object DialNumber").name), links)
    }

    @Test
    fun aNumberIsNeverLoggedStoredOrPutInAMessage() {
        val logging = Regex("\\bLog\\.|\\b(?:DevLog|AppLog)\\b|\\bTimber\\b|\\bLogger\\b|println\\(|printStackTrace|Crashlytics")
        dialerFiles().forEach { assertFalse("${it.name} logs", logging.containsMatchIn(codeOnly(it))) }
        // The only things written to the preference file are the country and the app; nothing in the dialer writes a file or a database.
        val prefs = text("class DialerPreferencesImpl")
        assertEquals(listOf("KEY_COUNTRY", "KEY_APP"), Regex("putString\\((\\w+),").findAll(prefs).map { it.groupValues[1] }.toList())
        val storage = Regex("openFileOutput|FileOutputStream|FileWriter|writeText|SQLite|Room|SharedPreferences\\.Editor|\\.edit\\(\\)")
        dialerFiles().filter { it.name != Sources.declaring("class DialerPreferencesImpl").name }.forEach { assertFalse("${it.name} stores something", storage.containsMatchIn(codeOnly(it))) }
        // The view model passes the number on only inside the link effect; the effects the screen shows carry constant words.
        val vm = codeOnly(Sources.declaring("class DialerViewModel"))
        assertEquals(2, Regex("Effect\\.ShowMessage\\(").findAll(vm).count() + Regex("emitEffect\\(Effect\\.LaunchWhatsApp").findAll(vm).count())
        assertTrue("Effect.ShowMessage(NOT_INSTALLED)" in vm)
        // No saved instance state, so a typed number is not written to the system's saved state.
        for (f in listOf("fun DialerSheet", "class DialerSheetActivity")) assertFalse(f, "rememberSaveable" in text(f) || "onSaveInstanceState" in text(f))
    }

    @Test
    fun theClipboardIsReadOnlyOnTheExplicitPasteTap() {
        val sheet = text("fun DialerSheet")
        assertEquals(1, Regex("clipboard\\.getText\\(\\)").findAll(sheet).count())
        assertTrue("the read sits in the Paste button's click", Regex("AppButton\\(\"Paste\", \\{ onIntent\\(Intent\\.Paste\\(clipboard\\.getText\\(\\)").containsMatchIn(sheet))
        for (file in dialerFiles().filter { it.name != Sources.declaring("fun DialerSheet").name }) {
            assertFalse("${file.name} reads the clipboard", Regex("ClipboardManager|getText\\(\\)|primaryClip|ClipData").containsMatchIn(codeOnly(file)))
        }
    }

    @Test
    fun theManifestAsksOnlyAboutTheTwoWhatsAppPackages_andTheThreeZykeApps() {
        val queries = manifest.getElementsByTagName("queries")
        assertEquals(1, queries.length)
        val children = (queries.item(0) as Element).childNodes.let { nodes -> (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>() }
        // Besides packages, two intents: the phone's text-to-speech service ("Read aloud") and its speech recogniser (Transcribe), which the
        // app must see to bind to them (Android 11 and later).
        val intents = children.filter { it.tagName == "intent" }
        assertEquals(
            listOf("android.intent.action.TTS_SERVICE", "android.speech.RecognitionService"),
            intents.flatMap { i -> (i.getElementsByTagName("action").let { a -> (0 until a.length).map { (a.item(it) as Element).getAttributeNS(android, "name") } }) }
        )
        assertEquals("only <package> entries and those two intents, no provider queries", setOf("package", "intent"), children.map { it.tagName }.toSet())
        // Besides WhatsApp, only the four Zyke apps (SuitePackages), so one can open another's link door.
        val zyke = com.zyke.message.domain.suite.SuitePackages.all
        assertEquals(
            WhatsAppApp.entries.map { it.packageName }.toSet() + zyke,
            children.filter { it.tagName == "package" }.map { it.getAttributeNS(android, "name") }.toSet()
        )
        assertEquals(listOf("com.whatsapp", "com.whatsapp.w4b"), WhatsAppApp.entries.map { it.packageName })
        // No broad package visibility, and no other app's package name anywhere in the code.
        assertFalse("QUERY_ALL_PACKAGES" in File(main, "AndroidManifest.xml").readText())
        val offenders = Sources.allMain().files.filter { "com.whatsapp" in it.text }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
        assertEquals(1, Sources.allDomain().files.count { "\"com.whatsapp\"" in it.text })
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
        assertTrue("SHEET_ACTIVITY = \"com.zyke.message$activity\"" in text("class WhatsAppDialerWidget"))
        assertTrue("RECEIVER_CLASS = \"com.zyke.message$receiver\"" in text("class DialerWidgetPinnerImpl"))
        // The widget is a door: it does not import the sheet, and it reads no data and no clipboard.
        val widget = codeOnly(Sources.declaring("class WhatsAppDialerWidget"))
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
        val activity = text("class DialerSheetActivity")
        assertTrue("Effect.Dismiss -> finish()" in activity)
        assertTrue("if (!isChangingConfigurations) finish()" in activity)
        assertTrue("enableEdgeToEdge()" in activity)
        // Every way out of the sheet (swipe, scrim, Back) is the one Dismiss intent.
        val sheet = text("fun DialerSheet")
        assertTrue("AppBottomSheet(onDismiss = { onIntent(Intent.Dismiss) })" in sheet)
        // The state holder carries no Android type.
        for (f in listOf("class DialerViewModel", "object DialerContract")) assertFalse(f, Regex("import android\\.|import androidx\\.compose").containsMatchIn(text(f)))
    }
}
