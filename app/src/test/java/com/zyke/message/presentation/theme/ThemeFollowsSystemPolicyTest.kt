package com.zyke.message.presentation.theme

import com.zyke.message.testsupport.Sources
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One theme for the whole suite (docs/SUITE_DESIGN.md, "Theme"): every activity that draws a screen goes through the shared theme entry
 * [ZykeAppTheme], which resolves the saved mode against the phone's light or dark setting (default: System) and turns the bar icons to
 * match; nothing decides dark or light on its own; and the night resources give the window the dark colour before the first frame.
 */
class ThemeFollowsSystemPolicyTest {
    private val manifest = File(Sources.appRoot(), "src/main/AndroidManifest.xml").readText()
    private val res = File(Sources.appRoot(), "src/main/res")

    private val activities: List<String> by lazy {
        Regex("""<activity\s+android:name="\.?([\w.]+)"""").findAll(manifest).map { it.groupValues[1].substringAfterLast('.') }.toList()
    }

    @Test
    fun everyActivityThatDrawsAScreenUsesTheSharedThemeEntry() {
        assertTrue("Found no activities in the manifest", activities.size >= 10)
        for (name in activities) {
            val source = Sources.allMain().declaring("class $name")
            val drawsItself = "setContent" in source.code
            val suiteShell = Regex("""class $name\s*(\([^)]*\))?\s*:\s*SuiteAppActivity""").containsMatchIn(source.code)
            if (drawsItself) assertTrue("$name draws a screen but does not use ZykeAppTheme", "ZykeAppTheme(" in source.code)
            if (!drawsItself && !suiteShell) assertTrue("$name neither draws nor is a trampoline", "startActivity" in source.code || "finish()" in source.code)
        }
    }

    @Test
    fun theSuiteShellAndTheOtherWindowsAllUseTheEntry() {
        for (symbol in listOf("class SuiteAppActivity", "class MainActivity", "class DialerSheetActivity")) {
            assertTrue("$symbol must wrap its content in ZykeAppTheme", "ZykeAppTheme(" in Sources.allMain().declaring(symbol).code)
        }
    }

    @Test
    fun nothingDecidesDarkOrLightOutsideTheThemeLayer() {
        val outside = Sources.presentation("").files.filter { "/presentation/theme/" !in it.path }
        val offenders = outside.filter {
            Regex("""darkTheme\s*=\s*(true|false)\b""").containsMatchIn(it.code) ||
                "ZykeMessageTheme(" in it.code || "isSystemInDarkTheme" in it.code ||
                Regex("""ThemeMode\.(SYSTEM|LIGHT|DARK|BLACK)\s*->""").containsMatchIn(it.code)
        }
        assertEquals("Resolve the theme through ZykeAppTheme and ResolvedTheme only: ${offenders.map { it.path }}", emptyList<String>(), offenders.map { it.path })
    }

    @Test
    fun theEntryFollowsThePhoneAndSetsTheBarIcons() {
        val entry = Sources.allMain().declaring("fun ZykeAppTheme").code
        assertTrue("isSystemInDarkTheme()" in entry && "ResolvedTheme.of(settings.themeMode, systemDark)" in entry)
        assertTrue("isAppearanceLightStatusBars = !resolved.dark" in entry && "isAppearanceLightNavigationBars = !resolved.dark" in entry)
        assertTrue("ThemeMode.SYSTEM" in Sources.allDomain().declaring("class ResolvedTheme").code)
        assertTrue("SYSTEM" in Sources.allDomain().declaring("class ThemeMode").code.substringBefore("LIGHT"))
    }

    @Test
    fun noActivityPinsItsConfigurationAgainstTheSystemThemeChange() {
        assertTrue("A uiMode configChanges would stop live theme changes", Regex("""configChanges="[^"]*uiMode""").containsMatchIn(manifest).not())
    }

    @Test
    fun nightResourcesDefineTheWindowBeforeTheFirstFrame() {
        val day = File(res, "values/colors.xml").readText()
        val night = File(res, "values-night/colors.xml").readText()
        val colour = Regex("""<color name="window_background">#[0-9A-Fa-f]{8}</color>""")
        assertTrue("values/colors.xml needs window_background", colour.containsMatchIn(day))
        assertTrue("values-night/colors.xml needs window_background", colour.containsMatchIn(night))
        assertTrue("The night window must differ from the day window", colour.find(day)!!.value != colour.find(night)!!.value)
        for (themes in listOf("values/themes.xml", "values-v29/themes.xml")) {
            val text = File(res, themes).readText()
            assertTrue("$themes must follow the phone's night mode", "Theme.AppCompat.DayNight.NoActionBar" in text)
            assertTrue("$themes must paint @color/window_background", "@color/window_background" in text)
        }
    }
}
