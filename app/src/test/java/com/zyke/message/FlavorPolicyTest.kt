package com.zyke.message

import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The suite is four apps built from one module (docs/SUITE.md): the main manifest declares every component and permission, and each
 * flavor's manifest removes what that app does not hold. This keeps the four in step: every component has exactly one owner (or is one of
 * the few helpers every app keeps), each suite app's screen lives in the package [SuitePackages] says, every app keeps the link door, and a
 * flavor manifest only removes things (or turns its own launcher icon on).
 */
class FlavorPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val tools = "http://schemas.android.com/tools"
    private val flavors = mapOf(
        "messages" to SuitePackages.MESSAGES, "phone" to SuitePackages.PHONE, "contacts" to SuitePackages.CONTACTS,
        "calendar" to SuitePackages.CALENDAR
    )
    private val kinds = listOf("activity", "activity-alias", "service", "receiver", "provider")
    private val shared = setOf(
        ".presentation.ShareLogsActivity", ".presentation.DemoActivity", ".presentation.RestartActivity",
        ".presentation.suite.SuiteLinkActivity", "androidx.core.content.FileProvider"
    )

    private fun parse(path: String): Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(Sources.appFile(path)).documentElement

    private fun Element.all(tag: String): List<Element> = getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Element.components(): List<String> = kinds.flatMap { kind -> all(kind).map { it.getAttributeNS(android, "name") } }

    private fun removed(flavor: String): Set<String> {
        val manifest = parse("src/$flavor/AndroidManifest.xml")
        return kinds.flatMap { kind -> manifest.all(kind) }.filter { it.getAttributeNS(tools, "node") == "remove" }
            .map { it.getAttributeNS(android, "name") }.toSet()
    }

    private fun owner(component: String): String? = flavors.keys.filter { component !in removed(it) }.singleOrNull()

    @Test
    fun everyComponentHasExactlyOneOwner_orIsAHelperEveryAppKeeps() {
        val main = parse("src/main/AndroidManifest.xml").components()
        for (component in main) {
            val kept = flavors.keys.filter { component !in removed(it) }
            if (component in shared) assertEquals("$component is kept by every app", flavors.keys.toList(), kept)
            else assertEquals("$component must be held by exactly one app, not $kept", 1, kept.size)
        }
        flavors.keys.forEach { flavor -> assertTrue("$flavor removes only what main declares", main.containsAll(removed(flavor))) }
    }

    @Test
    fun eachSuiteAppsScreenIsInThePackageSuitePackagesNames() {
        val screens = mapOf(
            SuiteApps.MESSAGES to ".presentation.MainActivity",
            SuiteApps.PHONE to ".presentation.phone.PhoneActivity",
            SuiteApps.CONTACTS to ".presentation.contacts.ContactsActivity",
            SuiteApps.CALENDAR to ".presentation.calendar.CalendarActivity"
        )
        for ((app, screen) in screens) assertEquals(app.id, SuitePackages.of(app), flavors[owner(screen)])
        // The default-app pieces sit with their app: the SMS role's in Messages, the dialer role's in Phone.
        assertEquals("messages", owner(".notifications.SmsDeliverReceiver"))
        assertEquals("messages", owner(".notifications.RespondViaMessageService"))
        assertEquals("phone", owner(".notifications.ZykeInCallService"))
        assertEquals("phone", owner(".notifications.VoicemailReceiver"))
        assertEquals("phone", owner(".presentation.phone.PhoneDialActivity"))
    }

    @Test
    fun aFlavorManifestOnlyRemoves_orTurnsOnItsOwnIcon_andTheIdsMatchSuitePackages() {
        val gradle = Sources.appText("build.gradle.kts")
        for ((flavor, id) in flavors) {
            assertTrue("$flavor has applicationId $id", Regex("""create\("$flavor"\)\s*\{[^}]*applicationId = "$id"""").containsMatchIn(gradle))
            val manifest = parse("src/$flavor/AndroidManifest.xml")
            val app = manifest.all("application").single()
            val entries = kinds.flatMap { manifest.all(it) }
            val added = entries.filter { it.getAttributeNS(tools, "node") != "remove" }
            // The only non-removal: this app's own launcher icon, enabled from the first install.
            val ownIcons = SuitePackages.appsIn(id).mapNotNull { it.aliasName?.removePrefix("com.zyke.message") }.toSet()
            assertEquals(flavor, ownIcons, added.map { it.getAttributeNS(android, "name") }.toSet())
            added.forEach {
                assertEquals("true", it.getAttributeNS(android, "enabled"))
                assertEquals("android:enabled", it.getAttributeNS(tools, "replace"))
            }
            assertTrue("$flavor never adds a permission", manifest.all("uses-permission").all { it.getAttributeNS(tools, "node") == "remove" })
            assertTrue("$flavor never adds queries or permissions", manifest.all("queries").isEmpty() && manifest.all("permission").isEmpty())
            assertTrue("$flavor keeps the link door", ".presentation.suite.SuiteLinkActivity" !in removed(flavor))
            if (flavor != "messages") {
                // Its own name and its own icon, on the launcher, the installer, App info and the notification header.
                assertEquals("android:label,android:icon,android:roundIcon", app.getAttributeNS(tools, "replace"))
                assertEquals("@mipmap/ic_launcher_$flavor", app.getAttributeNS(android, "icon"))
                assertTrue("$flavor has its own notification glyph", Sources.appFile("src/$flavor/res/drawable/zyke_icon.xml").exists())
            }
        }
    }

    @Test
    fun theSuitesOwnPermissionIsNeverRemoved() {
        for (flavor in flavors.keys) {
            val gone = parse("src/$flavor/AndroidManifest.xml").all("uses-permission").map { it.getAttributeNS(android, "name") }
            assertTrue(flavor, SuitePackages.LINK_PERMISSION !in gone)
            // Each app keeps the permissions of the features it holds.
            val needs = when (flavor) {
                "messages" -> listOf("READ_SMS", "SEND_SMS", "RECEIVE_SMS", "POST_NOTIFICATIONS")
                "phone" -> listOf("CALL_PHONE", "READ_CALL_LOG", "READ_CONTACTS", "FOREGROUND_SERVICE_PHONE_CALL")
                "contacts" -> listOf("READ_CONTACTS", "WRITE_CONTACTS", "READ_CALL_LOG")
                else -> listOf("READ_CALENDAR", "WRITE_CALENDAR")
            }
            needs.forEach { assertTrue("$flavor keeps $it", "android.permission.$it" !in gone) }
            // Only Contacts changes contacts: Phone saves a number by opening Contacts' editor.
            if (flavor != "contacts") assertTrue("$flavor never changes contacts", "android.permission.WRITE_CONTACTS" in gone)
        }
    }
}
