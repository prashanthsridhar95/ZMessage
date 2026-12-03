package com.zyke.message

import com.zyke.message.domain.legal.LegalText
import com.zyke.message.domain.settings.SettingsIndex
import com.zyke.message.domain.settings.SettingsPageId
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissions
import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The Zyke suite (docs/SUITE.md): three more launcher apps in one install. What must hold however the features grow: their icons are
 * disabled aliases until the app is ready, their activities are private and in tasks of their own, they have no network code, only
 * the code that opens them starts them, and no permission reaches the manifest without being documented (and a finished app has its
 * permissions and its screens).
 */
class SuitePolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    private fun elements(tag: String): List<Element> =
        manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Element.attr(name: String) = getAttributeNS(android, name)

    private val newApps = SuiteApps.entries.filter { it.aliasName != null }
    private fun activityName(app: SuiteApps) = ".presentation.${app.id}.${app.label.removePrefix("Zyke ")}Activity"

    @Test
    fun theThreeNewAppsEachHaveADisabledLauncherAliasWithItsOwnIcon() {
        assertEquals(listOf("phone", "contacts", "calendar"), newApps.map { it.id })
        val aliases = elements("activity-alias").associateBy { "com.zyke.message" + it.attr("name") }
        for (app in newApps) {
            val alias = aliases.getValue(app.aliasName.orEmpty())
            // Disabled in the manifest whatever the app's state: the icon is switched on at run time (SuiteIcons), so an unfinished app never shows.
            assertEquals(app.id, "false", alias.attr("enabled"))
            assertEquals(app.id, "true", alias.attr("exported"))
            assertEquals(app.id, activityName(app), alias.attr("targetActivity"))
            assertEquals(app.id, "@mipmap/ic_launcher_${app.id}", alias.attr("icon"))
            assertEquals(app.id, "@mipmap/ic_launcher_${app.id}_round", alias.attr("roundIcon"))
            assertTrue(app.id, alias.attr("label").startsWith("@string/suite_"))
            val filter = alias.getElementsByTagName("intent-filter").item(0) as Element
            assertEquals("android.intent.action.MAIN", (filter.getElementsByTagName("action").item(0) as Element).attr("name"))
            assertEquals("android.intent.category.LAUNCHER", (filter.getElementsByTagName("category").item(0) as Element).attr("name"))
        }
        // Each suite app has one more alias per other icon colour, all off in the manifest, with that colour's icon and the same target.
        for (app in newApps) {
            com.zyke.message.domain.suite.SuiteIconColours.choices.filter { it != com.zyke.message.domain.model.AppIconChoice.DEFAULT }.forEach { choice ->
                val name = com.zyke.message.domain.suite.SuiteIconColours.aliasName(app, choice).orEmpty()
                val alias = aliases.getValue(name)
                assertEquals(name, "false", alias.attr("enabled"))
                assertEquals(name, activityName(app), alias.attr("targetActivity"))
                assertEquals(name, "@mipmap/ic_launcher_${app.id}_${choice.id}", alias.attr("icon"))
                assertTrue(name, Sources.appFile("src/main/res/mipmap-anydpi-v26/ic_launcher_${app.id}_${choice.id}.xml").exists())
            }
        }
        val colours = com.zyke.message.domain.suite.SuiteIconColours.choices.size
        assertEquals("the Messages colour aliases and every colour of the three suite apps", colours + 3 * colours, aliases.size)
    }

    @Test
    fun everySuiteIconHasABackgroundAForegroundAndAMonochromeLayer() {
        for (app in newApps) {
            for (suffix in listOf("", "_round")) {
                val icon = Sources.appFile("src/main/res/mipmap-anydpi-v26/ic_launcher_${app.id}$suffix.xml").readText()
                assertTrue("${app.id}$suffix", "<background" in icon && "<foreground" in icon && "<monochrome" in icon)
            }
            assertTrue(Sources.appFile("src/main/res/drawable/ic_launcher_${app.id}_foreground.xml").readText().contains("<vector"))
            assertTrue(Sources.appFile("src/main/res/drawable/ic_launcher_${app.id}_background.xml").readText().contains("<vector"))
        }
    }

    @Test
    fun theActivitiesArePrivateOutOfTheLauncherAndInATaskOfTheirOwn() {
        val activities = elements("activity").associateBy { it.attr("name") }
        val affinities = mutableSetOf<String>()
        for (app in newApps) {
            val activity = activities.getValue(activityName(app))
            assertEquals(app.id, "false", activity.attr("exported"))
            assertEquals(app.id, 0, activity.getElementsByTagName("intent-filter").length)
            assertEquals(app.id, "singleTask", activity.attr("launchMode"))
            assertEquals(app.id, "", activity.attr("excludeFromRecents"))
            // Left enabled: links keep working when the icon is hidden.
            assertEquals(app.id, "", activity.attr("enabled"))
            assertEquals(app.id, "com.zyke.message.${app.id}", activity.attr("taskAffinity"))
            affinities += activity.attr("taskAffinity")
        }
        assertEquals("each app is its own task", newApps.size, affinities.size)
        assertFalse("Messages keeps the default task", activities.getValue(".presentation.MainActivity").hasAttributeNS(android, "taskAffinity"))
    }

    @Test
    fun anAppThatIsFinishedHasItsScreensAndItsPermissions() {
        val permissions = elements("uses-permission").map { it.attr("name") }.toSet()
        for (app in newApps.filter { it.ready }) {
            val activity = Sources.declaring("class ${app.label.removePrefix("Zyke ")}Activity").text
            assertTrue("${app.id} is ready but its activity still shows the placeholder", "override fun Content" in activity)
            for (permission in SuitePermissions.needed(app)) {
                assertTrue("${app.id} is ready but ${permission.androidName} is not in the manifest", permission.androidName in permissions)
            }
        }
        // An unfinished app is routed nothing and its icon is never shown: the placeholder is what its activity runs.
        for (app in newApps.filter { !it.ready }) {
            val activity = Sources.declaring("class ${app.label.removePrefix("Zyke ")}Activity").text
            assertFalse("${app.id} is not ready but has screens", "override fun Content" in activity)
        }
    }

    @Test
    fun noSuitePermissionIsInTheManifestWithoutItsDocumentation_andNothingForbiddenIs() {
        val permissions = elements("uses-permission").map { it.attr("name") }.toSet()
        val privacy = Sources.text("docs/PRIVACY.md")
        val planned = privacy.substringAfter("## Planned: Zyke suite permissions").substringBefore("\n## ")
        assertTrue("the Planned section is missing from docs/PRIVACY.md", planned.isNotBlank() && planned != privacy)
        for (permission in SuitePermission.entries) {
            val short = permission.name
            if (permission.androidName in permissions) {
                assertTrue("$short is in the manifest: move it out of Planned in docs/PRIVACY.md", "`$short`" !in planned)
                assertTrue("$short is in the manifest: LegalText.permissions must list it", short in LegalText.permissions || LegalText.permissions.any { short in it })
                assertTrue("$short is in the manifest: docs/PRIVACY.md must explain it", "`$short`" in privacy)
            } else {
                assertTrue("$short is neither in the manifest nor listed as Planned in docs/PRIVACY.md", "`$short`" in planned)
            }
        }
        for (name in SuitePermission.deliberatelyNotRequested.keys) assertFalse("$name must stay out of the manifest", name in permissions)
    }

    @Test
    fun theSuiteHasNoNetworkCode() {
        val inSuite = Regex("/(presentation|data|domain)/(suite|phone|contacts|calendar)/")
        val files = (Sources.allMain().files + Sources.allDomain().files).filter { inSuite.containsMatchIn(it.path) }
        assertTrue(files.size >= 20)
        val forbidden = Regex("""java\.net\b|HttpURLConnection|okhttp|android\.net\.http|\bSocket\b|WebView|\bINTERNET\b|GoogleSignIn|oauth""", RegexOption.IGNORE_CASE)
        files.forEach { file -> assertFalse("${file.path} must not use the network", forbidden.containsMatchIn(file.code)) }
    }

    @Test
    fun onlyTheLaunchersAndIntentsStartTheSuiteActivities() {
        val names = Regex("""\b(Phone|Contacts|Calendar)Activity::class""")
        val users = Sources.allMain().files.filter { names.containsMatchIn(it.code) }.map { it.name }
        assertEquals(listOf(Sources.declaring("object SuiteIntents").name), users)
        // The one thing that starts them is the navigator, and it only ever runs from a tap: nothing in its constructor starts anything.
        val launcher = Sources.declaring("class SuiteLauncher").text
        assertFalse(Regex("""\binit\s*\{""").containsMatchIn(launcher))
        assertTrue("Intent.FLAG_ACTIVITY_NEW_TASK" in launcher && "SuiteRouting.route(" in launcher)
    }

    @Test
    fun theIconSwitchNeverKillsTheAppAndLeavesDemoModeAlone() {
        val adapter = Sources.declaring("class SuiteIconsAdapter").code
        assertEquals(1, Regex("""setComponentEnabledSetting\(""").findAll(adapter).count())
        assertEquals(1, Regex("""PackageManager\.DONT_KILL_APP""").findAll(adapter).count())
        assertTrue("AppDemo.active" in adapter)
    }

    @Test
    fun settingsListsTheSuitePageWithSearchEntries() {
        val route = Sources.declaring("fun SettingsRoute").text
        assertTrue("SettingsGroup.SUITE -> com.zyke.message.presentation.suite.SuiteSettingsContent(" in route)
        assertTrue(SettingsIndex.all.count { it.page == SettingsPageId.SUITE } >= 3)
        val content = Sources.declaring("fun SuiteSettingsContent").text
        assertTrue("AppSuiteIcons" in content && "AppSuiteNavigator" in content)
        val application = Sources.declaring("class ZykeMessagesApplication").text
        assertTrue("AppSuiteNavigator.install(" in application && "AppSuiteIcons.install(" in application)
    }

    @Test
    fun theSuitePageNamesTheSwitchesForAScreenReaderAndKeepsTheBigTargets() {
        val page = Sources.presentation("suite").text
        assertTrue("Role.Switch" in page)
        assertTrue("SuiteCopy.switchLabel" in page)
        assertTrue("heightIn(min = 56.dp)" in page)
    }
}
