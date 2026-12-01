package com.zyke.message

import com.zyke.message.domain.legal.LegalText
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Picture messages (MMS) are read from the phone's MMS provider with the permission the app already has, and chat (RCS) messages only
 * from notifications. These pin the doors: read-only, bounded, no network, never in the demo, and the words that say what is and is not read.
 */
class MmsRichPolicyTest {
    /** The text of the file that declares [symbol] (`"object MmsImages"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(symbol: String) = text(symbol).lines().filter { !it.trim().startsWith("//") && !it.trim().startsWith("*") && !it.trim().startsWith("/*") }.joinToString("\n")

    @Test fun theMmsProviderIsOnlyEverRead() {
        val files = Sources.allMain().files.filter { "content://mms" in it.text || "Telephony.Mms" in it.text }.map { it.name }.toSet()
        assertTrue("only the two readers know the MMS provider: $files", files == setOf(Sources.declaring("class MmsDataSource").name, Sources.declaring("object MmsImages").name))
        for (f in listOf("class MmsDataSource", "object MmsImages")) {
            assertFalse("$f must only read", Regex("""\.(insert|update|delete|bulkInsert|applyBatch)\(""").containsMatchIn(code(f)))
            assertFalse("$f must not use the network", Regex("""http|URLConnection|java\.net\.URL|okhttp""", RegexOption.IGNORE_CASE).containsMatchIn(code(f)))
            assertFalse("$f must not use API 33 stream helpers", code(f).contains("readNBytes"))
        }
    }

    @Test fun picturesAreReadOnDemand_shrunk_andNeverInTheDemo() {
        val images = text("object MmsImages")
        assertTrue(images.contains("DemoMode.active"))
        assertTrue("each picture is read up to a size cap", images.contains("MAX_PART_BYTES"))
        assertTrue(images.contains("MmsMessages.imagePartIds"))
        // The bytes cross the domain port MmsPictureSource; the screen shrinks them while it decodes ([MmsMessages.sampleSize]).
        val ui = text("fun SourceTag")
        assertTrue(ui.contains("inSampleSize") && ui.contains("MmsMessages.sampleSize") && ui.contains("Dispatchers.Default"))
        assertFalse("presentation names no data class for pictures", ui.contains("data.sms"))
        // Pictures are loaded by the open detail sheet only, off the main thread, never by the list or the scan.
        val callers = Sources.allMain().files.filter { "MmsImages.load(" in it.text }.map { it.name }
        assertTrue(callers.toList() == listOf(Sources.declaring("class MmsPictureReader").name))
        assertTrue(text("class MmsPictureReader").contains("Dispatchers.IO"))
        assertTrue(text("fun MessageDetailSheet").contains("MmsPictures(item.id)"))
        val demo = text("class DemoSmsRepository")
        assertFalse(demo.contains("Mms"))
    }

    @Test fun theListReadsOnlyTheMmsInbox_andTheScanTouchesNoPart() {
        val source = text("class MmsDataSource")
        assertTrue(source.contains("content://mms/inbox"))
        val stubs = source.substringAfter("fun stubs(").substringBefore("fun newestRows(")
        assertFalse("the scan must not read parts", stubs.contains("PART") || stubs.contains("addr"))
    }

    @Test fun chatNotificationsAreReadInFull() {
        val listener = text("class RcsNotificationListener")
        for (extra in listOf("EXTRA_BIG_TEXT", "EXTRA_TEXT_LINES", "EXTRA_MESSAGES", "EXTRA_CONVERSATION_TITLE", "EXTRA_TEXT", "EXTRA_TITLE")) assertTrue(extra, listener.contains(extra))
        assertTrue(listener.contains("RichNotificationText.capture("))
        assertTrue(listener.contains("DemoMode.active"))
    }

    @Test fun theDetailSaysWhatCannotBeRead() {
        val ui = text("fun SourceTag")
        assertTrue(ui.contains("Image and buttons from the original message are not available here. Open it in Messages."))
        assertTrue(ui.contains("Open in Messages"))
        assertTrue(text("fun MessageDetailSheet").contains("ChatNote()"))
    }

    @Test fun theLegalTextAndDocsSayWhatIsRead() {
        val legal = LegalText.fullText()
        assertTrue(legal.contains("picture messages (MMS)"))
        assertTrue(legal.contains("never a banner image or a button"))
        val privacy = Sources.text("docs/PRIVACY.md")
        assertTrue(privacy.contains("picture messages (MMS)") && privacy.contains("banner image or buttons"))
        assertTrue(Sources.text("SECURITY.md").contains("MMS"))
        assertTrue(Sources.text("docs/ARCHITECTURE.md").contains("## Picture messages (MMS) and rich chat (RCS) messages"))
    }

    @Test fun theBalanceTileHintsAtNotificationAccessOnlyWhileWaiting() {
        val ui = text("class BalanceTarget")
        assertTrue(ui.contains("RichReplyHint(BalanceRequests.RICH_REPLY_HINT)"))
        assertTrue(ui.contains("ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        assertTrue(ui.substringAfter("fun RichReplyHint(").take(200).contains("AppDemo.active"))
    }

    @Test fun oneRichCardIsOneMessage_mergedBeforeClassification() {
        run {
            val text = text("class ObserveMessagesUseCase")
            val batch = text.substringAfter("private suspend fun classifyBatch(")
            assertTrue("the merge runs before any message is classified", batch.indexOf("RichMerge.apply(") in 0 until batch.indexOf("classificationCache.load("))
        }
    }

    @Test fun theStructureDumpIsDeveloperOnly_inMemory_andNeverLogged() {
        val ui = text("fun SourceTag")
        val share = ui.substringAfter("fun MmsStructureShare(").substringBefore("fun ChatNote(")
        assertTrue(share.contains("AppDeveloper.developerMode") && share.contains("AppDemo.active") && share.contains("ReportSharing.share("))
        assertFalse("the dump is never logged", Regex("""(?:DevLog|AppLog)\.d\(|DiagLog|\bLog\.""").containsMatchIn(share))
        assertTrue(text("fun MessageDetailSheet").contains("MmsStructureShare(item.id)"))
        val dump = code("class MmsDataSource").substringAfter("fun structureDump(").substringBefore("private fun measure(")
        assertFalse("no picture bytes in the dump", dump.contains("decodeStream") || dump.contains("BitmapFactory"))
    }
}
