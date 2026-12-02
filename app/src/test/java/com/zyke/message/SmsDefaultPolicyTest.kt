package com.zyke.message

import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The rules of "Default messaging app" (opt-in; see docs/PRIVACY.md and SECURITY.md). Writing to the phone's SMS store, sending a text and
 * the exported components are the sensitive parts, so each is pinned here: a change that breaks one fails the build.
 */
class SmsDefaultPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private fun kotlinFiles() = Sources.allMain().files
    /** The text of the file that declares [symbol] (`"object MessageNotifier"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(file: Sources.SourceFile) = file.text.lines().filter { !it.trim().startsWith("//") && !it.trim().startsWith("*") && !it.trim().startsWith("/*") }
    private fun codeText(file: Sources.SourceFile) = code(file).joinToString("\n")
    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    @Test fun providerWritesLiveInOneClass_andEachIsBehindTheDefaultAppCheck() {
        val write = Regex("""(contentResolver|resolver)\s*\.\s*(insert|update|delete|bulkInsert|applyBatch)\(""")
        val writers = kotlinFiles().filter { write.containsMatchIn(codeText(it)) && "Telephony" in codeText(it) }.map { it.name }
        assertEquals(listOf(Sources.declaring("class SmsProviderWriterImpl").name), writers)
        val source = codeText(Sources.declaring("class SmsProviderWriterImpl"))
        assertTrue("the check is the platform's own", "Telephony.Sms.getDefaultSmsPackage(appContext) == appContext.packageName" in source)
        val functions = source.split("override fun ").drop(1)
        assertTrue(functions.size >= 8)
        for (function in functions.filter { write.containsMatchIn(it) }) {
            val name = function.substringBefore("(")
            assertTrue("$name must check isDefault() before it writes", function.substringBefore("resolver").contains("if (!isDefault()"))
        }
        assertFalse("the MMS provider is only ever read", "Telephony.Mms" in source || "content://mms" in source)
    }

    @Test fun onlyTheNamedClassesSendTexts_andOnlyThroughTheUseCaseOrTheOlderFeatures() {
        val managers = kotlinFiles().filter { f -> Regex("""SmsManager|sendTextMessage|sendMultipartTextMessage""").containsMatchIn(codeText(f)) }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("object CodeSharer").name, Sources.declaring("class SmsSender").name), managers)
        // The outbox is reached by the use case alone: nothing else in the app holds it.
        assertEquals(listOf(Sources.declaring("class MessagingModule").name), kotlinFiles().filter { "smsOutbox" in codeText(it) }.map { it.name })
        // A free-typed text is sent through the container's sendSms by these callers only: the notification's reply box, the composer and the quick reply.
        val callers = kotlinFiles().filter { f -> Regex("""\bsendSms\(""").containsMatchIn(codeText(f)) && f.name != Sources.declaring("class AppContainer").name }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("class MessageActionReceiver").name, Sources.declaring("class RespondViaMessageService").name), callers)
        // The composer's view model gets the use case from the container and is the one screen that sends a free-typed text.
        val users = kotlinFiles().filter { "SendSmsUseCase" in codeText(it) }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("class ComposerViewModel").name, Sources.declaring("class MessagingModule").name), users)
        assertEquals("a send happens only on Send, Retry or a granted permission after Send", 2, Regex("""\bsend\(""").findAll(codeText(Sources.declaring("class ComposerViewModel"))).count())
        // The use case is the one door: it checks the draft, the default-app role and demo mode before the outbox is asked.
        val useCase = Sources.declaring("class SendSmsUseCase").text
        val send = useCase.substringAfter("class SendSmsUseCase").substringBefore("class MarkThreadReadUseCase")
        assertTrue(send.indexOf("if (demo)") < send.indexOf("writer.isDefault()") && send.indexOf("writer.isDefault()") < send.indexOf("outbox.send("))
        assertTrue(send.indexOf("SmsComposer.check(") < send.indexOf("outbox.send("))
    }

    @Test fun noTextIsSentFromAReceiverOnItsOwn() {
        // Receivers that the system starts (not the notification's own buttons) never send: they store, record and announce.
        for (name in listOf("class SmsReceiver", "class SmsDeliverReceiver", "class MmsDeliverReceiver", "object IncomingTexts", "class SmsStatusReceiver")) {
            val source = codeText(Sources.declaring(name))
            assertFalse("$name must not send", Regex("""sendSms\(|SmsManager|sendTextMessage|CodeSharer\.sendPlain|smsOutbox""").containsMatchIn(source.replace("CodeSharer.onLiveMessage", "")))
        }
        // The reply button sends only what the person typed into the notification's reply box, to the number the notification is about.
        val action = codeText(Sources.declaring("class MessageActionReceiver"))
        assertTrue("RemoteInput.getResultsFromIntent(intent)" in action && "SmsComposer.normaliseRecipient(address) == null" in action)
        assertTrue("if (text.isEmpty()) return" in action)
    }

    @Test fun pendingIntentsAreExplicitAndImmutable_withOneMutableForTheReplyBox() {
        val mutable = kotlinFiles().filter { "FLAG_MUTABLE" in codeText(it) }.map { it.name }
        assertEquals("the reply box needs the one mutable PendingIntent", listOf(Sources.declaring("object MessageNotifier").name), mutable)
        val notifier = codeText(Sources.declaring("object MessageNotifier"))
        assertEquals(1, Regex("FLAG_MUTABLE").findAll(notifier).count())
        val reply = notifier.substringAfter("private fun replyAction")
        assertTrue("the mutable one names its receiver", "Intent(context, MessageActionReceiver::class.java)" in reply.substringBefore("FLAG_MUTABLE"))
        for (name in listOf("class SmsSender", "object MessageNotifier")) {
            val source = codeText(Sources.declaring(name))
            for (call in Regex("""PendingIntent\.get(Broadcast|Activity|Service)\(""").findAll(source)) {
                val statement = source.substring(call.range.first, minOf(source.length, call.range.first + 450))
                assertTrue("$name: a PendingIntent without a mutability flag", "FLAG_IMMUTABLE" in statement || "FLAG_MUTABLE" in statement)
            }
            // Every intent they wrap names its class: no implicit intent, so another app cannot answer it.
            assertFalse("$name must not build implicit intents", Regex("""Intent\(\s*"""").containsMatchIn(source) || Regex("""Intent\(Intent\.ACTION""").containsMatchIn(source))
        }
        assertFalse("the reports carry no number and no text", Regex("""putExtra\([^)]*(number|body|text)""").containsMatchIn(codeText(Sources.declaring("class SmsSender"))))
    }

    @Test fun everyExportedDefaultAppComponentHasItsSystemPermission() {
        val required = mapOf(
            "android.provider.Telephony.SMS_DELIVER" to "android.permission.BROADCAST_SMS",
            "android.provider.Telephony.SMS_RECEIVED" to "android.permission.BROADCAST_SMS",
            "android.provider.Telephony.WAP_PUSH_DELIVER" to "android.permission.BROADCAST_WAP_PUSH",
            "android.intent.action.RESPOND_VIA_MESSAGE" to "android.permission.SEND_RESPOND_VIA_MESSAGE"
        )
        var seen = 0
        for (tag in listOf("receiver", "service")) {
            val list = manifest.getElementsByTagName(tag)
            for (i in 0 until list.length) {
                val element = list.item(i) as Element
                val actions = element.getElementsByTagName("action")
                for (j in 0 until actions.length) {
                    val permission = required[(actions.item(j) as Element).getAttributeNS(android, "name")] ?: continue
                    seen++
                    assertEquals(element.getAttributeNS(android, "name"), permission, element.getAttributeNS(android, "permission"))
                    assertEquals("true", element.getAttributeNS(android, "exported"))
                }
            }
        }
        assertEquals(4, seen)
    }

    @Test fun theComposeEntryHasTheStandardFilter_andOpensTheAppOnly() {
        val list = manifest.getElementsByTagName("activity")
        val compose = (0 until list.length).map { list.item(it) as Element }.single { it.getAttributeNS(android, "name") == ".presentation.ComposeActivity" }
        assertEquals("true", compose.getAttributeNS(android, "exported"))
        val filter = compose.getElementsByTagName("intent-filter").item(0) as Element
        fun names(tag: String, attr: String) = filter.getElementsByTagName(tag).let { l -> (0 until l.length).map { (l.item(it) as Element).getAttributeNS(android, attr) } }
        assertEquals(setOf("android.intent.action.SEND", "android.intent.action.SENDTO"), names("action", "name").toSet())
        assertEquals(setOf("android.intent.category.DEFAULT", "android.intent.category.BROWSABLE"), names("category", "name").toSet())
        assertEquals(setOf("sms", "smsto", "mms", "mmsto"), names("data", "scheme").toSet())
        val source = codeText(Sources.declaring("class ComposeActivity"))
        assertTrue("SmsIntents.parse(" in source)
        assertFalse("it never sends", Regex("""sendSms|SmsManager|AppContainer|container""").containsMatchIn(source))
        // The quick reply sends to the number in the request's address only, with the request's text, through the send use case.
        val service = codeText(Sources.declaring("class RespondViaMessageService"))
        assertTrue("substringBefore(',')" in service && "container.sendSms(number, text)" in service)
        assertTrue("TelephonyManager.ACTION_RESPOND_VIA_MESSAGE" in service)
    }

    @Test fun theRoleIsOnlyRequestedByTheButton() {
        val requesters = kotlinFiles().filter { f -> Regex("""createRequestRoleIntent|ACTION_CHANGE_DEFAULT""").containsMatchIn(codeText(f)) }.map { it.name }
        // The phone app role (Zyke Phone, phase 2) has its own request object with the same rule (InCallPolicyTest).
        assertEquals(setOf(Sources.declaring("object DefaultSmsRequest").name, Sources.declaring("object DefaultPhoneRequest").name), requesters.toSet())
    }

    @Test fun theDefaultAppIsNeverRequestedWithoutATap_andNeverNagged() {
        // The request is an effect of one intent, sent by the button only.
        val model = codeText(Sources.declaring("class DefaultSmsViewModel"))
        assertEquals(1, Regex("""Effect\.LaunchRequest""").findAll(model).count())
        assertTrue("Intent.MakeDefault ->" in model)
        val page = codeText(Sources.declaring("fun DefaultSmsPage"))
        assertEquals("the request is made only from the effect", 1, Regex("""launcher\.launch\(""").findAll(page).count())
        assertTrue("Effect.LaunchRequest ->" in page)
        assertTrue("Intent.MakeDefault" in page && "Intent.NotNow" in page && "Modifier.cell()" in page)
        // No screen other than the page and the composer's own "set up" button talks about it, and nothing asks at start-up.
        val activity = codeText(Sources.declaring("class MainActivity"))
        assertFalse("MainActivity must not request the role", "DefaultSmsRequest" in activity || "createRequestRoleIntent" in activity)
        val onboarding = kotlinFiles().filter { "DefaultSmsViewModel" in codeText(it) || "LocalDefaultSms" in codeText(it) }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("fun DefaultSmsPage").name, Sources.declaring("class DefaultSmsViewModel").name, Sources.declaring("class MainActivity").name, Sources.declaring("class ShellViewModels").name), onboarding)
        // The page says the honest things before the buttons.
        val copy = Sources.declaring("object DefaultAppCopy").text
        for (needle in listOf("RCS", "MMS", "mostly use SMS", "switch back", "Google Messages")) assertTrue(needle, needle.lowercase() in copy.lowercase())
        assertTrue(page.indexOf("WHAT_YOU_LOSE") in 0 until page.indexOf("DefaultAppCopy.MAKE"))
    }

    @Test fun noMessageBodyOrNumberIsLogged() {
        val files = listOf(
            "class SmsProviderWriterImpl", "class SmsSender", "class DefaultSmsRole", "object IncomingTexts", "object MessageNotifier",
            "class MessageActionReceiver", "class SmsStatusReceiver", "class MmsDeliverReceiver", "class SmsDeliverReceiver"
        )
        for (name in files) {
            val source = codeText(Sources.declaring(name))
            assertFalse("$name must not use the platform log", "android.util.Log" in source || Regex("""\bLog\.[a-z]\(""").containsMatchIn(source) || "println(" in source)
            for (line in source.lines().filter { ("DevLog." in it || "AppLog." in it) }) {
                val rest = line.replace(Regex("""DiagLog\.key\([^)]*\)"""), "").replace(Regex("""\w+\.length"""), "").replace(Regex("""javaClass\.simpleName"""), "")
                assertFalse("$name logs a value that could be a number or a text: ${line.trim()}", Regex("""\$\{?\s*\w*(body|address|number|text|sender|sms|reply)\b""", RegexOption.IGNORE_CASE).containsMatchIn(rest))
            }
        }
    }

    @Test fun theHeldBackFeaturesAreStillHeldBack() {
        // Phase 1 has no MMS stack: the push receiver records a placeholder and nothing else.
        val mms = codeText(Sources.declaring("class MmsDeliverReceiver"))
        assertTrue("PlaceholderTexts.PICTURE_RECEIVED" in mms)
        assertFalse(Regex("""downloadMultimediaMessage|sendMultimediaMessage|Telephony\.Mms|content://mms|HttpURLConnection""").containsMatchIn(mms))
        // Sharing codes keeps its hard block on bank and payment codes: that path is untouched by the default-app work.
        assertTrue(Sources.declaring("class CodeSharingRules").text.contains("fun decide"))
        // Demo mode writes and sends nothing.
        val container = diWiring()
        assertTrue("if (demo) com.zyke.message.domain.messaging.NoSmsProviderWriter" in container && "if (demo) com.zyke.message.domain.messaging.NoSmsOutbox" in container)
    }
}
