package com.zyke.message.presentation

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wave B5 (docs/DESIGN.md: Settings, Search, Onboarding, Empty/error/loading voice): Settings is grouped and searchable and
 * nothing in it was lost, every destructive confirm names what is lost and buzzes, search moves between its states through
 * the motion funnel, the onboarding pages share one hero, and the empty/error/loading pages speak in one voice.
 */
class SettingsSearchOnboardingPolicyTest {

    /** The text of the file that declares [symbol] (`"fun SettingsHub"`): a screen is named by what it declares, not by where it sits. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(symbol: String): List<String> = text(symbol).lines().map { it.substringBefore("//") }

    private fun allSources(): List<Pair<String, String>> = Sources.presentation("").files.map { it.path to it.text }

    @Test
    fun theSettingsPagesOfTheDomainAreTheAppsPages() {
        val domain = Sources.declaring("object SettingsIndex").text
        val pages = domain.substringAfter("enum class SettingsPageId").substringBefore("\n}").let { Regex("""(\w+)\("""").findAll(it).map { m -> m.groupValues[1] }.toSet() }
        val app = text("fun SettingsRoute").substringAfter("enum class SettingsGroup(").substringBefore("\n}").let { Regex("""(\w+)\("""").findAll(it).map { m -> m.groupValues[1] }.toSet() }
        assertTrue("no pages found", pages.size >= 10)
        assertEquals("SettingsPageId (domain) and SettingsGroup (app) must list the same pages", pages, app)
    }

    @Test
    fun settingsIsGroupedAndSearchableAndKeepsEverySettingReachable() {
        val screen = text("fun SettingsRoute")
        val hub = text("fun SettingsHub")
        assertTrue("the first screen is the hub", "SettingsHub(" in screen && "SettingsList(" !in screen)
        assertTrue("the hub lists the domain's groups", "SettingsLayout.visible(developer)" in hub)
        assertTrue("the hub has a search field that does not steal focus", "SearchField(" in hub && "autoFocus = false" in hub)
        assertTrue("results are drawn from the index with the words in bold", "SettingsIndex.search(" in hub && "highlighted(" in hub)
        assertTrue("no match says so, with a way out", "No matches for" in hub && "Clear search" in hub)
        assertTrue("rows dip on press and the first groups enter once", "tappable(" in hub && "enterOnce(gate" in hub)
        assertTrue("the developer group only appears in developer mode", "SettingsLayout.visible(developer)" in hub && "SettingsGroup.DEVELOPER" in screen)
        assertTrue("a search result opens the page that holds the setting", "SettingsDeepLink.pending" in screen && "SettingsDeepLink.pending" in text("fun openSearchHit"))
        // The rows are title + one line: no multi-line captions in a hub row.
        assertTrue("a hub row is one line", Regex("""maxLines = 1""").findAll(hub).count() >= 2)
    }

    @Test
    fun longExplanationsLiveBehindLearnMoreNotInCaptions() {
        val toggle = Sources.body("fun ToggleRow")
        assertTrue("a switch row has a one-line summary (two lines at most)", "Caption(description, maxLines = 2)" in toggle && "learnMore" in toggle)
        // The sheet that deletes everything names what is lost, and keeps its room (maxLines = 8).
        val tooLong = listOf(
            "fun SettingsRoute", "fun SettingsHub", "fun MessagesGroup", "fun CardsSection", "fun AppLockToggle", "fun DeveloperContent"
        ).flatMap { rel ->
            code(rel).mapIndexedNotNull { i, line ->
                if (Regex("""maxLines = ([3-9]|\d\d)""").containsMatchIn(line) && "maxLines = 8" !in line) "$rel:${i + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("A caption longer than two lines belongs behind LearnMore:\n" + tooLong.joinToString("\n"), tooLong.isEmpty())
        val learn = text("fun LearnMore")
        assertTrue("Learn more opens with the card-open motion and is a 48 dp button", "AppearVisibility(" in learn && "heightIn(min = 48.dp)" in learn)
    }

    @Test
    fun everyDestructiveConfirmNamesWhatIsLostAndBuzzes() {
        val dialog = text("fun ConfirmDialog")
        assertTrue("the confirming tap gives the firmer buzz", "haptics.reject()" in dialog)
        assertTrue("equal-width Cancel and Confirm", "ResponsiveRow(" in dialog && dialog.split(".cell()").size >= 3)
        assertTrue("destructive is styled by the theme's error colour", "ButtonStyle.DANGER" in dialog && "scheme.error" in text("class ButtonStyle"))
        val screen = text("fun SettingsRoute")
        assertTrue("Reset marks and budgets asks first", "ConfirmDialog(" in screen && "Reset marks and budgets?" in screen)
        assertTrue("Delete all my data buzzes before wiping", Regex("""haptics\.reject\(\)\s*onDelete\(\)""").containsMatchIn(screen) && "Intent.DeleteEverything" in screen)
        assertTrue("removing a card asks first", "ConfirmDialog(" in text("fun CardDialog") && "AlertDialog(" !in text("fun CardDialog"))
        assertTrue("replacing the setup from a backup asks first", "ConfirmDialog(" in text("fun RestoreFlow") && "Replace what you have now?" in text("fun RestoreFlow"))
        assertTrue("clearing the code lists asks first", "Clear the list of texts seen?" in text("fun CodeSharingDialogsA"))
        assertTrue("a sheet's Remove / Delete gives the buzz", "haptics.reject()" in text("fun FormSheet"))
        listOf("fun RulesSection", "fun CustomCategoriesSection").forEach { assertTrue("$it: deleting buzzes", "haptics.reject()" in text(it)) }
        assertTrue("forgetting a payee rule asks first", "ConfirmDialog(" in text("fun RulesSection") && "Payee rules" in text("fun RulesSection"))
        assertTrue("no bare AlertDialog is left in Settings' own screen", "AlertDialog(" !in screen)
    }

    @Test
    fun searchMovesBetweenItsStatesAndShowsSettings() {
        val search = text("fun SearchPage")
        val model = text("object SearchContract") + text("class SearchViewModel")
        assertTrue("idle, loading, results, empty and error crossfade", "CrossfadeContent(stage" in search && "enum class Stage" in model)
        assertTrue("the skeleton is the shared still one, and only after a slow search", "LoadingState(" in search && "SLOW_MS" in model && "slowJob" in model)
        assertTrue("an error is a shared ErrorState with a retry", "ErrorState(" in search && "onRetry" in search)
        assertTrue("results that come and go use item motion", "itemMotion()" in search)
        assertTrue("recent searches are equal chips with a clear action", "RecentChips(" in search && "FlowRow(" in search && "\"Clear all\"" in search)
        assertTrue("the empty state names the query", "No matches for" in search)
        assertTrue("rows dip on press", Regex("""tappable\(""").findAll(search).count() >= 5 && Regex("""\.clickable\(""").findAll(search).count() <= 1)
        assertTrue("the keyboard's action is Search", "ImeAction.Search" in text("fun SearchField"))
        assertTrue("typed words are drawn bold from the domain's ranges", "TextHighlight.ranges" in text("fun highlighted"))
        assertTrue("Settings is a result group", "SearchKind.SETTING" in search && "developerMode" in search)
    }

    @Test
    fun onboardingPagesShareOneHeroWithOneAskEach() {
        val hero = text("fun OnboardingHero")
        assertTrue("icon tile, headline, promise, full-width primary, secondary text button", "StateIcon(" in hero && "TypeRole.headline" in hero && "AppButton(primaryLabel, onPrimary, Modifier.fillMaxWidth())" in hero && "ButtonStyle.TEXT" in hero)
        assertTrue("a gentle one-shot entrance", "enterOnce(gate" in hero && "rememberEnterGate()" in hero)
        assertTrue("step dots have a spoken form and animate through the funnel", "steps.spoken" in hero && "motion.tween(Motion.QUICK_MS)" in hero)
        val gate = text("fun PermissionGate")
        assertTrue("the permission page is the hero", "OnboardingHero(" in gate && "PermissionStep" in gate)
        assertTrue("the welcome-back page is the same hero and keeps the terms line",
            "StateIcon(" in text("fun WelcomeBack") && "By continuing you agree to the Terms and Privacy." in text("fun WelcomeBack"))
        assertTrue("the tour card is on tokens", "AppShapes.card" in text("fun TourHost") && "Spacing.xl" in text("fun TourHost"))
    }

    @Test
    fun aTourAnchorLeavingCannotClearOneArriving() {
        val registry = text("class TourRegistry")
        assertTrue("only the registered node clears itself", "if (registry.requesters[id] === requester)" in registry)
        assertTrue("only the registered node reports its place", "registry.requesters[id] === requester && registry.bounds[id] != rect" in registry)
    }

    @Test
    fun emptyErrorAndLoadingSpeakInOneVoice() {
        listOf("fun EmptyState", "fun ErrorState", "fun PermissionGate", "fun OnboardingHero", "fun LoadingState", "fun ConfirmDialog").forEach { rel ->
            val raw = code(rel).filter { !it.trimStart().startsWith("import ") }.filter { Regex("""(?<![\d.])(?!0\.dp)\d+\.dp""").containsMatchIn(it) }
            // Fixed sizes of a tile or a touch target are allowed: 48 (touch) and the skeleton tile; spacing and corners are tokens.
            val spacing = raw.filter { Regex("""(padding|spacedBy|RoundedCornerShape)\(""").containsMatchIn(it) }
            assertTrue("$rel has raw dp spacing or corners; use Spacing / Radius:\n" + spacing.joinToString("\n"), spacing.isEmpty())
        }
        assertTrue("an error shares the empty state's tile", "StateIcon(icon)" in text("fun ErrorState"))
        assertTrue("the loading page is the still skeleton", "fadeInOnce()" in text("fun LoadingState") && "SkeletonBlock(" in text("fun LoadingState"))
        // Every empty state written with plain strings: a short title and one line of why.
        val bundledElsewhere = setOf("fun SubscriptionsPage", "fun PaidBillsLink", "fun BillsPage").map { Sources.declaring(it).path }.toSet()
        val call = Regex("""EmptyState\(\s*(?:title\s*=\s*)?"((?:[^"\\]|\\.)*)"\s*,\s*(?:body\s*=\s*)?"((?:[^"\\]|\\.)*)"""")
        val offenders = allSources().filter { (rel, _) -> "/presentation/bills/" !in rel && rel !in bundledElsewhere }.flatMap { (rel, src) ->
            call.findAll(src).mapNotNull { m ->
                val title = m.groupValues[1]
                val body = m.groupValues[2]
                when {
                    title.length > 40 -> "$rel: title too long: $title"
                    title.endsWith(".") -> "$rel: no full stop on a title: $title"
                    body.length > 100 -> "$rel: body longer than one line (${body.length}): $body"
                    else -> null
                }
            }.toList()
        }
        assertTrue("Empty states speak in one voice (docs/DESIGN.md):\n" + offenders.joinToString("\n"), offenders.isEmpty())
        val tabs = text("fun UnderlineTabs")
        assertTrue("underline tabs slide their line on the tab token", "SlidingTabIndicator(positions, current)" in tabs)
    }
}
