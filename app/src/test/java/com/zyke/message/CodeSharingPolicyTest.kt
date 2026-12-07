package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Share codes with trusted people" sends an SMS on its own, so the doors to it are pinned here: where it can be called from,
 * who may touch the SMS sender, and that no code, number or message text reaches a log, a file or a notification.
 */
class CodeSharingPolicyTest {
    private fun kotlinFiles() = Sources.allMain().files
    /** The text of the file that declares [symbol] (`"object CodeSharer"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private val shareCodesFile get() = Sources.declaring("class ShareCodes")
    /** The page was split by section: the entry and page, the state holder, the sections, the history lists and the dialogs. */
    private val pageFiles get() = Sources.declaringAll(
        "fun CodeSharingEntry", "class CodeSharingUi", "fun CodeSharingIntro", "fun CodeSharingSeen", "fun CodeSharingDialogsA"
    )
    private val pageNames get() = pageFiles.names
    private val pageText get() = pageFiles.text
    private fun code(symbol: String) = code(Sources.declaring(symbol))
    private fun code(file: Sources.SourceFile) = file.text.lines().filter { !it.trim().startsWith("//") && !it.trim().startsWith("*") && !it.trim().startsWith("/*") }

    @Test fun onlyTheLiveReceiverCallsTheSender_soReadingTheInboxNeverForwardsAnything() {
        val callers = kotlinFiles().filter { f -> code(f).any { it.contains("onLiveMessage(") } && f.name != Sources.declaring("object CodeSharer").name }.map { it.name }
        assertEquals(listOf(Sources.declaring("object IncomingTexts").name), callers)
        val decide = kotlinFiles().filter { f -> code(f).any { it.contains("CodeSharing.decide(") || it.contains("CodeSharing.review(") } }.map { it.name }
        // The decision is made in one place, the tested domain use case; the notifications class only hands the texts to the phone.
        assertEquals(emptyList<String>(), decide)
        assertEquals(1, Regex("""CodeSharing\.review\(""").findAll(code(shareCodesFile).joinToString("\n")).count())
        // The test code is started from the page but takes the very same path (ShareCodes.handle), nothing of its own.
        val testCallers = kotlinFiles().filter { f -> code(f).any { it.contains("sendTestCode(") } && f.name != Sources.declaring("object CodeSharer").name }.map { it.name }
        assertEquals(listOf(Sources.declaring("fun CodeSharingDialogsB").name, Sources.declaring("class CodeSharingViewModel").name), testCallers.sorted())
        val shareCodes = shareCodesFile.text
        assertTrue(shareCodes.substringAfter("fun sendTestCode").contains("handle(fake, rules, test = contact)"))
        assertEquals(2, Regex("""\bhandle\((message|fake),""").findAll(code(shareCodesFile).joinToString("\n")).count())
        // And it is called after classification, from the broadcast of a new message.
        val receiver = text("object IncomingTexts")
        assertTrue(receiver.indexOf("messageClassifier.classify") in 0 until receiver.indexOf("CodeSharer.onLiveMessage"))
        assertTrue(receiver.contains("SMS_RECEIVED_ACTION"))
    }

    @Test fun onlyCodeSharerSendsTexts_andNothingAsksForContacts() {
        val senders = kotlinFiles().filter { f -> code(f).any { Regex("""SmsManager|sendTextMessage|sendMultipartTextMessage""").containsMatchIn(it) } }.map { it.name }
        // SmsSender is the default messaging app's composer path (SmsDefaultPolicyTest pins it); CodeSharer is the code-sharing and balance path.
        assertEquals(listOf(Sources.declaring("object CodeSharer").name, Sources.declaring("class SmsSender").name), senders.sorted())
        val permission = kotlinFiles().filter { f -> code(f).any { it.contains("permission.SEND_SMS") } }.map { it.name }.sorted()
        // "Check balance by SMS" asks on its own Send button (see BalanceCheckPolicyTest); it sends through CodeSharer.sendPlain.
        // "Refresh balances before my digest" asks when its switch is turned on (BalanceRefreshSetting).
        assertEquals(listOf(Sources.declaring("class BalanceTarget").name, Sources.declaring("fun BalanceRefreshSetting").name, Sources.declaring("object CodeSharer").name, Sources.declaring("class CodeSharingUi").name, Sources.declaring("fun CodeSharingIntro").name, Sources.declaring("fun ComposerEffects").name, Sources.declaring("class SmsSender").name).sorted(), permission)
        // Code sharing keeps the system picker. Only the Contacts app of the suite (docs/SUITE.md) asks for the contacts permissions, and
        // Zyke Phone (an app of its own) with its call log, for the names behind numbers.
        val contactsApp = Regex("/(presentation|data)/contacts/")
        val phoneAsks = Sources.declaring("class PhoneActions").name
        val askers = kotlinFiles().filter { !contactsApp.containsMatchIn(it.path) }.filter { f -> code(f).any { it.contains("READ_CONTACTS") } }
        assertEquals(listOf(phoneAsks), askers.map { it.name })
    }

    @Test fun theSendPermissionIsOnlyAskedForWhenTheSwitchIsTurnedOn() {
        val page = pageText
        // ComposerEffects asks only after the person taps Send or Retry on a text (ComposerViewModel emits AskSendPermission from that tap).
        // The runtime request sits behind the master switch, the "allow" buttons of the health card and the test button.
        assertTrue(page.contains("askToTurnOn.launch(needed)"))
        for (other in kotlinFiles().filter { it.name !in pageNames && it.name != Sources.declaring("class BalanceTarget").name && it.name != Sources.declaring("fun BalanceRefreshSetting").name && it.name != Sources.declaring("fun ComposerEffects").name }) {
            assertFalse("${other.name} must not request SEND_SMS", code(other).any { it.contains("SEND_SMS") && it.contains("launch") })
        }
        assertEquals(1, Regex("""android\.permission\.SEND_SMS""").findAll(Sources.appText("src/main/AndroidManifest.xml")).count())
    }

    @Test fun noCodeNumberOrMessageTextIsLoggedStoredOrPutInANotification() {
        val files = listOf("object CodeSharer", "class CodeShareStatusReceiver", "class CodeSharingRepositoryImpl", "fun CodeSharingEntry", "class CodeSharingUi", "fun CodeSharingIntro",
            "fun CodeSharingSeen", "fun CodeSharingDialogsA", "fun ReceivedSendersSheet")
        val risky = Regex("""\.number|\.text\b|codeKey|\.body\b|\.code\b|\$\{?(code|number|text|body)\b""")
        for (name in files) {
            for (line in code(name)) {
                if (Regex("""(?:DevLog|AppLog)\.|Log\.[dievw]\(|println|BlackBox""").containsMatchIn(line)) {
                    assertFalse("$name logs something that may hold a code, number or text: ${line.trim()}", risky.containsMatchIn(line))
                }
            }
        }
        // Exceptions are logged by class only, never their message (it can quote a number).
        for (name in files) assertFalse("$name", code(name).filter { !it.startsWith("import ") && !it.startsWith("package ") }.any { Regex("""\b(e|it|error|t)\.message\b|localizedMessage|stackTraceToString""").containsMatchIn(it) })
        // The saved log has these fields and no others.
        val repo = text("class CodeSharingRepositoryImpl")
        val logFields = Regex("""\.put\("(\w+)"""").findAll(repo.substringAfter("private fun logJson").substringBefore("private companion")).map { it.groupValues[1] }.toList()
        assertEquals(listOf("id", "service", "contact", "name", "at", "status", "test", "label"), logFields)
        // The use case that decides and notes it follows the same rules.
        for (line in code(shareCodesFile)) {
            if (Regex("""(?:DevLog|AppLog)\.|println""").containsMatchIn(line)) assertFalse("ShareCodes logs something that may hold a code, number or text: ${line.trim()}", risky.containsMatchIn(line))
        }
        assertFalse(code(shareCodesFile).filter { !it.startsWith("import ") }.any { Regex("""\b(e|it|error|t)\.message\b|localizedMessage|stackTraceToString""").containsMatchIn(it) })
        // The notification text comes from the log wording, which has the service and the name only.
        val sharer = text("object CodeSharer")
        assertTrue(sharer.contains(".setContentTitle(ShareLog.headline(entry))"))
    }

    @Test fun theLogIsLeftOutOfBackups_andTheSetupIsNot() {
        val backup = text("object PrefsBackup")
        assertTrue(Regex("""EXCLUDED = setOf\([^)]*"code_sharing_log"""").containsMatchIn(backup))
        assertFalse(Regex("""EXCLUDED = setOf\([^)]*"code_sharing"[,)]""").containsMatchIn(backup))
    }

    @Test fun theSeenListHoldsOnlyHeadersTimesAndOutcomes_andIsLeftOutOfBackups() {
        val repo = text("class CodeSharingRepositoryImpl")
        val seenFields = Regex("""\.put\("(\w+)"""").findAll(repo.substringAfter("private fun seenJson").substringBefore("private fun readContacts")).map { it.groupValues[1] }.toList()
        assertEquals(listOf("id", "at", "header", "service", "outcome", "detail", "test", "label"), seenFields)
        val backup = text("object PrefsBackup")
        assertTrue(Regex("""EXCLUDED = setOf\([^)]*"code_sharing_seen"""").containsMatchIn(backup))
        // What is added to the list is built by SeenCodes.entry (header masked, detail cleaned) and nothing else.
        val adders = kotlinFiles().filter { f -> code(f).any { it.contains("addSeen(") } && f.name != Sources.declaring("class CodeSharingRepositoryImpl").name }
        assertEquals(emptyList<String>(), adders.map { it.name })
        assertTrue(code(shareCodesFile).any { it.contains("addSeen(") })
        for (line in code(shareCodesFile).filter { it.contains("addSeen(") }) assertTrue(line, line.contains("SeenCodes.entry("))
        // The receiver notes a time only.
        val receiver = text("object IncomingTexts")
        assertTrue(receiver.contains("noteReceiverFired(now)"))
        // No code, body or number goes into the seen entry.
        val handle = shareCodesFile.text.substringAfter("private fun handle").substringBefore("/** The harmless")
        for (line in handle.lines().filter { it.contains("SeenCodes.entry(") }) assertFalse(line, Regex("""\.code\b|\.body\b|\.number\b|\.text\b""").containsMatchIn(line))
    }

    @Test fun demoModeNeverReachesTheSendOrTheLog() {
        val sharer = text("object CodeSharer")
        assertTrue(sharer.substringAfter("fun onLiveMessage").substringBefore("fun sendTest(").contains("if (DemoMode.active) return"))
        assertTrue(sharer.substringAfter("fun sendTestCode").contains("DemoMode.active"))
        val shareCodes = shareCodesFile.text
        assertTrue(shareCodes.substringAfter("fun onLiveMessage").substringBefore("private fun handle").contains("if (AppDemo.active) return"))
        assertTrue(shareCodes.substringAfter("fun sendTestCode").substringBefore("val rules").contains("AppDemo.active"))
        assertTrue(shareCodes.substringAfter("fun sendTest(").substringBefore("fun sendTestCode").contains("AppDemo.active"))
        assertTrue(text("object IncomingTexts").contains("DemoMode.active"))
        assertTrue(diWiring().contains("if (demo) com.zyke.message.domain.sharing.NoCodeSharing"))
    }

    @Test fun thePageExplainsItselfAndTheTeachingNeedsAConfirmation() {
        val page = pageText
        assertTrue(page.contains("Recent codes seen"))
        assertTrue(page.contains("Why wasn't it sent?"))
        assertTrue(page.contains("Last text seen by the receiver: "))
        assertTrue(page.contains("Choose any sender from the codes you've received. Bank and payment codes are never shared."))
        assertTrue(page.contains("which Zyke can't see."))
        assertTrue(page.contains("Send a test code"))
        // Sharing an unchosen sender: a dialog that names what will be forwarded, and the check that refuses banks, before anything is saved.
        val dialog = page.substringAfter("sharing?.let").substringBefore("renaming?.let")
        assertTrue(dialog.contains("will be texted to the people you tick"))
        assertTrue(dialog.contains("ShareSources.problem("))
        assertTrue(dialog.indexOf("ShareSources.problem(") < dialog.indexOf("CodeIntent.SetSourceFor("))
        assertTrue(page.contains("Share this sender's codes"))
        assertFalse("the old teaching flow is gone", page.contains("learnHeader") || page.contains("ShareLearning") || page.contains("Treat \${"))
        assertFalse(page.contains("developerMode"))
        // The manifest still has the one receiver, disabled until switched on, and no new permission.
        val manifest = Sources.appText("src/main/AndroidManifest.xml")
        assertTrue(manifest.substringAfter("notifications.SmsReceiver").substringBefore("</receiver>").contains("android:enabled=\"false\""))
    }

    @Test fun chosenSendersAreNamesOnly_theListIsReadOnlyWhileThePickerIsOpen_andRemovalIsConfirmed() {
        val repo = text("class CodeSharingRepositoryImpl")
        val sourceFields = Regex("""\.put\("(\w+)"""").findAll(repo.substringAfter("private fun sourceJson").substringBefore("private fun readLog")).map { it.groupValues[1] }.toList()
        assertEquals(listOf("id", "label", "key", "header"), sourceFields.take(4))
        val picker = text("fun ReceivedSendersSheet")
        // The inbox is only observed while the picker is open (the `enabled` flag), and only the pure builder sees the messages.
        assertTrue(picker.contains("if (!enabled) return@produceState"))
        assertTrue(picker.contains("ReceivedCodeSenders.build("))
        assertFalse(Regex("""\.(body|code)\b""").containsMatchIn(picker))
        assertTrue(picker.contains("ShareSources.BLOCKED_REASON"))
        assertTrue(picker.contains("No codes received yet"))
        assertTrue(picker.contains("AdaptiveSheet("))
        // Removing a source asks first, and the earlier learned-header store is only read to be migrated.
        val page = pageText
        assertTrue(page.substringAfter("removing?.let").substringBefore("if (picking)").contains("ConfirmDialog("))
        assertTrue(repo.contains("ShareMigration.fromLearned("))
        assertFalse(Regex("""learnHeader|forgetHeader|ShareLearning""").containsMatchIn(kotlinFiles().joinToString("\n") { it.text }))
    }

    @Test fun sharingCodesKeepsItsOwnSenderKeys_aSenderAliasGroupIsOnlyHowTheInboxIsShown() {
        // Code sharing, like mutes, stays keyed by the header it always was; the sender-wise grouping never decides who a code came from.
        val readers = kotlinFiles().filter { f -> code(f).any { it.contains("SenderGroups") } }.map { it.name }
        assertFalse("notifications and sharing must not read sender groups: $readers", readers.any { it in setOf(Sources.declaring("object CodeSharer").name, Sources.declaring("class SmsReceiver").name, Sources.declaring("class CodeSharingRepositoryImpl").name) })
    }
}
