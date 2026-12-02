package com.zyke.message

import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Zyke Calendar (docs/SUITE.md): what must hold however its screens change. The provider is touched in one place and answers nothing without the
 * permission, Demo mode never reaches it, the one exported door validates what it is sent, a write permission is asked for only at a write, the money
 * layer hides amounts and never writes one into an event, and nothing here has network code.
 */
class CalendarPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    private fun elements(tag: String): List<Element> = manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    @Test
    fun onlyTheCalendarAdapterTouchesTheProvider_andDemoNeverReachesIt() {
        val tables = Regex("""CalendarContract\.(Instances|Calendars|Reminders|Attendees)\b""")
        val users = Sources.allMain().files.filter { tables.containsMatchIn(it.code) }.map { it.path }
        assertTrue("only data/calendar reads the provider's tables: $users", users.isNotEmpty() && users.all { "/data/calendar/" in it })
        assertFalse("no screen holds a content resolver", Regex("(?i)contentResolver").containsMatchIn(Sources.presentation("calendar").code))
        val module = Sources.declaring("class CalendarModule").text
        assertTrue("Demo mode gets the made-up calendar", "if (demo) DemoCalendarRepository() else CalendarContractRepository(context)" in module)
        val adapter = Sources.declaring("class CalendarContractRepository").code
        assertEquals("one place registers the observer", 1, Regex("""(?<!un)registerContentObserver\(""").findAll(adapter).count())
        assertFalse("not as a sync adapter: Google's adapter must see the change as the person's", "CALLER_IS_SYNCADAPTER" in adapter)
        assertTrue("a missing permission answers empty, never throws", Regex("""runCatching""").findAll(adapter).count() >= 8)
    }

    @Test
    fun theOneExportedDoorValidatesAndHandsOverToThePrivateActivity() {
        val door = elements("activity").single { it.getAttributeNS(android, "name") == ".presentation.calendar.CalendarIntentActivity" }
        assertEquals("true", door.getAttributeNS(android, "exported"))
        assertEquals("true", door.getAttributeNS(android, "excludeFromRecents"))
        val actions = (0 until door.getElementsByTagName("action").length).map { (door.getElementsByTagName("action").item(it) as Element).getAttributeNS(android, "name") }.toSet()
        assertEquals(setOf("android.intent.action.VIEW", "android.intent.action.EDIT", "android.intent.action.INSERT"), actions)
        val code = Sources.declaring("class CalendarIntentActivity").code
        assertTrue("CalendarIntents.linkFor(" in code && "SuiteIntents.intentFor(" in code && "finish()" in code)
        assertFalse("setContent" in code)
        val private = elements("activity").single { it.getAttributeNS(android, "name") == ".presentation.calendar.CalendarActivity" }
        assertEquals("false", private.getAttributeNS(android, "exported"))
    }

    @Test
    fun theWritePermissionIsAskedOnlyWhenSomethingIsWritten() {
        val model = Sources.declaring("class CalendarViewModel").code
        assertEquals("the read permission is asked from the explanation page only", 1, Regex("""SuitePermission\.READ_CALENDAR""").findAll(model).count())
        assertEquals(1, Regex("""SuitePermission\.WRITE_CALENDAR""").findAll(model).count())
        val write = model.substringAfter("private fun requireWrite")
        val writes = model + Sources.declaring("class CalendarEventActions").code
        assertTrue("every write goes through requireWrite", Regex("""requireWrite \{""").findAll(writes).count() >= 6)
        assertTrue("the event actions are handed the same gate", "{ action -> requireWrite(action) }" in model)
        assertTrue("the explanation sheet comes first, then the system dialog", "Sheet.WriteExplain" in write)
        val effects = Sources.declaring("fun performEffect").code
        assertTrue("the system is asked only for what the model asked", "is Effect.RequestPermissions -> requestPermissions(" in effects)
    }

    @Test
    fun theMoneyLayerHidesAmountsAndNeverPutsOneInAnEvent() {
        val overlay = Sources.declaring("object PlanOverlay").code
        assertTrue("takeUnless { hideAmounts }" in overlay)
        assertTrue("no amount in the event note", "Added from Zyke Message" in overlay && "entry.amount" !in overlay.substringAfter("fun addToCalendar"))
        val module = Sources.declaring("class CalendarModule").code
        assertTrue("read-only: the layer only reads what Zyke Message holds", "planAhead" in module && "save(" !in module)
    }

    @Test
    fun theCalendarScreensKeepTheDesignRules() {
        val pages = Sources.presentation("calendar").text
        assertTrue("an event page and the form are pages, small things are sheets", "AppPage(" in pages && "AdaptiveSheet(" in pages)
        assertTrue("a delete is confirmed, a series asks which", "ConfirmDialog(" in pages && "DeleteScopeSheet" in pages)
        assertTrue("equal width buttons (the suite pair is a ResponsiveRow)", "ResponsiveRow(" in pages || "SuiteActionPair(" in pages)
        assertTrue("the swipe has a screen reader alternative", "CustomAccessibilityAction(\"Next month\")" in pages)
        assertTrue("demo is labelled", "Demo: these events are made up" in pages)
        val withContainer = Sources.presentation("calendar").files.filter { Regex("""AppContainer|ZykeMessagesApplication""").containsMatchIn(it.code) }.map { it.name }
        assertEquals("only the activity (an entry point) names the container", listOf("CalendarActivity.kt"), withContainer)
    }
}
