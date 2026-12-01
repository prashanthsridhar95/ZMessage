package com.zyke.message

import com.zyke.message.domain.legal.LegalText
import com.zyke.message.domain.logo.LogoList
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The logo list: a brand's logo is loaded from a web address that ships with the app, and the person's own web pictures are
 * recorded as shop name and address only. These tests keep the file clean, the network rules strict, the person's choice first,
 * and the privacy page honest about it.
 */
class LogoListPolicyTest {
    /** The text of the file that declares [symbol], wherever it lives. */
    private fun main(symbol: String) = Sources.declaring(symbol).text

    @Test
    fun theShippedListIsInTheDocumentedFormat_withEveryEntryClean() {
        val parsed = LogoList.parse(Sources.appText("src/main/assets/known_logos.json"))
        assertNotNull("known_logos.json must be {\"version\":1,\"logos\":[...]}", parsed)
        assertEquals("every entry must be a clean key and an https address", 0, parsed!!.rejected)
        val file = Sources.appText("src/main/assets/known_logos.json")
        assertEquals("the file is kept in the form the export writes (sorted, one entry a line)", LogoList.toJson(parsed.entries), file)
        // Nothing is pre-seeded that nobody has looked at: every address is https on a public host, so the hosts are all there is to ask.
        parsed.entries.forEach { assertEquals(LogoList.cleanUrl(it.url), it.url) }
    }

    @Test
    fun theHostsOfTheBundledListAreCoveredByTheStatementOnThePageAndInTheDocs() {
        val privacy = Sources.text("docs/PRIVACY.md")
        val page = LegalText.fullText()
        assertTrue("known_logos.json" in privacy && "bundled logo list" in privacy)
        assertTrue("the page must say logos are asked from the app's own list's web addresses", "logo list" in page && "web address" in page)
        for (statement in listOf(page, privacy)) {
            assertTrue("no cookies" in statement.lowercase() || "No cookies" in statement)
            assertTrue("Fetch brand logos" in statement)
        }
    }

    @Test
    fun theOnlyNetworkClassAsksForAListedLogoStrictly() {
        val fetcher = main("class LogoFetcher")
        val listed = fetcher.substringAfter("fun fetchListed(").substringBefore("private fun download(")
        assertTrue("https only", "\"https\"" in listed && "followListed" in listed)
        assertTrue("no automatic redirects", "instanceFollowRedirects = false" in listed)
        assertTrue("a redirect stays on the same host", "next.host.equals(host" in listed)
        assertTrue("a size cap", "LISTED_MAX_BYTES" in listed && "LISTED_MAX_SIDE" in listed)
        assertTrue("no connection cache", "useCaches = false" in listed)
        for (forbidden in listOf("Cookie", "Referer", "Authorization", "setDoOutput", "POST", "openStream")) {
            assertFalse("$forbidden must not be used to ask for a listed logo", forbidden in listed)
        }
        assertFalse("the fetcher never installs a cookie store", "CookieHandler" in fetcher || "CookieManager" in fetcher)
        // The class is still the only one that touches the network (ManifestPolicyTest pins the list of files).
        val others = Sources.allMain().files.filter { it.name != Sources.declaring("class LogoFetcher").name }
            .filter { Regex("HttpURLConnection|openConnection|java\\.net\\.URL").containsMatchIn(it.text) }.map { it.name }.toSet()
        assertFalse("a new class asks the network", others.any { it == Sources.declaring("class ImageStore").name || it == Sources.declaring("class BundledLogos").name || it == Sources.declaring("class LogoListRepositoryImpl").name })
    }

    @Test
    fun aListedLogoFollowsTheSameSwitchAsOtherLogos_andIsCachedAndLazy() {
        val store = main("class ImageStore")
        val fetch = store.substringAfter("private fun fetchWebLogo(").substringBefore("private fun scaledDown(")
        assertTrue("offline (demo) and the Fetch brand logos switch stop it", "offline || !logosEnabled()" in fetch)
        assertTrue("an address that is not clean is never asked for", "LogoList.cleanUrl(url) != url" in fetch)
        assertTrue("a miss is not retried at once", "recentlyFailed(url)" in fetch)
        assertTrue("it is kept on disk and read from there first", fetch.indexOf("decodeFile(file)") in 0 until fetch.indexOf("logoFetcher.fetchListed"))
        assertTrue("one request at a time per address", "inFlight.add(url)" in fetch)
        // Turning logos off forgets these files too (they live in the same folder).
        assertTrue("logoDir.listFiles()?.forEach { it.delete() }" in store.substringAfter("fun clearLogos()").substringBefore("private fun recentlyFailed"))
        // Lazy: nothing is downloaded until a screen asks for a logo it is showing; the list is read off the main thread.
        assertFalse("peekLogo never reads a file or the network", "fetchWebLogo" in store.substringAfter("fun peekLogo(").substringBefore("private fun webLogoUrl("))
        val bundled = main("class BundledLogos")
        assertTrue("Dispatchers.IO" in bundled && "loadInBackground" in bundled && "by lazy" !in bundled)
        assertTrue("the demo never reads or fetches the list", "if (!demo) bundledLogos.loadInBackground" in diWiring())
    }

    @Test
    fun thePersonsOwnPictureWinsOverTheListedOne() {
        val common = main("fun MessageRow")
        val picture = common.substringAfter("private fun rememberSenderPicture(").substringBefore("private const val MONOGRAM_SCALE")
        // A chosen picture (imageKey) is looked at before any logo, in both the in-memory and the loading branch.
        assertEquals(2, Regex("""imageKey != null ->""").findAll(picture).count())
        assertTrue(picture.indexOf("imageKey != null -> store.peekChosen") < picture.indexOf("store.peekLogo"))
        assertTrue(picture.indexOf("imageKey != null -> store.loadChosen") < picture.indexOf("store.loadLogo"))
        // And a logo turned off for a name is off for the listed one too.
        val store = main("class ImageStore")
        assertTrue("LogoList.resolve(BrandLogo.names(name, original), table, ::isHidden)" in store)
        assertTrue("hasWebLogo" in store.substringAfter("fun hideLogo(").substringBefore("fun showLogo("))
    }

    @Test
    fun onlyAPayeesWebPictureIsRecorded_withNothingButItsKeyAndAddress() {
        val detail = main("fun MessageDetailSheet")
        assertTrue("only the payee's picture records, never a single payment's or a sender's", "logoName = if (payeeCase) it else null" in detail)
        assertFalse("the single-payment picker records nothing", Regex("""rememberPicturePicker\(thisMessageKey[^\n]*logoName""").containsMatchIn(detail))
        val picker = main("fun PictureSource")
        assertTrue("it is recorded only after the picture was saved", picker.indexOf("saveChosenBitmapDetached(key, bitmap)") < picker.indexOf("Intent.RecordLogo(logoName, address)"))
        assertTrue("a photo from the phone forgets the old address", "logoName?.let { ledger.onIntent(LedgerContract.Intent.ForgetLogo(it)) }" in picker)
        assertFalse("the picker records no bytes", "compress(" in picker)
        val repo = main("class LogoListRepositoryImpl")
        assertTrue("LogoList.keyOf(name)" in repo && "LogoList.cleanUrl(url)" in repo)
        // The export is LogoList.toJson of the person's own list, shared as a file the way the parsing report is.
        val vm = main("class SettingsViewModel")
        val export = vm.substringAfter("Intent.ExportLogoList ->").substringBefore("Intent.ExportSetup ->")
        assertTrue("LogoList.toJson(entries)" in export && "Effect.ShareData(" in export && "application/json" in export)
        assertFalse("the export reads nothing but the logo list", listOf("inbox", "nicknames", "categoryOverrides", "cardRepository", "setupExtras").any { it in export })
        assertTrue("the Settings card is on the Messages page next to Parsing health", "LogoListCard(onExport = { onIntent(Intent.ExportLogoList) })" in main("fun MessagesGroup"))
    }

    @Test
    fun theOwnListTravelsWithTheBackupLikeTheNicknames_andTheBundledOneIsNotAPreferenceFile() {
        val backup = main("object PrefsBackup")
        assertFalse("logo_urls is the person's own setup, backed up like the nicknames", Regex("""EXCLUDED = setOf\([^)]*"logo_urls"""").containsMatchIn(backup))
        assertFalse("nicknames are backed up", Regex("""EXCLUDED = setOf\([^)]*"nicknames"""").containsMatchIn(backup))
        assertTrue("\"logo_urls\"" in main("class LogoListRepositoryImpl"))
    }

    @Test
    fun noLabelledReturnInTheNewComposables() {
        for (path in listOf("fun LogoListCard", "fun PictureSource")) {
            assertFalse("D8 rejects a labelled return in a composable lambda ($path)", Regex("""return@\w+""").containsMatchIn(main(path)))
        }
    }
}
