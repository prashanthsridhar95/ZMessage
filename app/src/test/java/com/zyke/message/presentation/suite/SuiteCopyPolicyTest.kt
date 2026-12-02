package com.zyke.message.presentation.suite

import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteCopy
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words of Phone, Contacts and Calendar (docs/SUITE_DESIGN.md, section 7e): short, plain, one voice with Zyke Message. */
class SuiteCopyPolicyTest {
    private val apps = listOf("phone", "contacts", "calendar", "suite")
    private val filler = Regex("""(?i)\b(seamless(ly)?|effortless(ly)?|leverage|empower|unlock|supercharge|elevate|simply|please|robust|delve)\b""")

    private fun sources() = apps.flatMap { Sources.presentation(it).files }.filter { "/incall/" !in it.path && "/recording/" !in it.path }

    private fun sentences(text: String) = text.split(Regex("""(?<=[.!?])\s+""")).filter { it.isNotBlank() }

    @Test
    fun emptyStatesAreShortTitlesAndShortBodies() {
        val call = Regex("""SuiteEmptyState\(\s*"([^"]+)",\s*"([^"]+)"""")
        val found = sources().flatMap { file -> call.findAll(file.text).map { file.name to it.groupValues } }
        assertTrue("no empty states found", found.size > 8)
        found.forEach { (file, groups) ->
            val title = groups[1]
            val body = groups[2]
            assertTrue("$file: title '$title' is over 40 characters or ends with a full stop", title.length <= TITLE_MAX && !title.endsWith("."))
            assertTrue("$file: body '$body' is over $BODY_MAX characters", body.length <= BODY_MAX)
            assertTrue("$file: body '$body' is more than two sentences", sentences(body).size <= 2)
        }
    }

    @Test
    fun permissionExplainersAreTwoSentencesAtMost() {
        listOf(SuiteApps.PHONE, SuiteApps.CONTACTS, SuiteApps.CALENDAR).forEach { app ->
            val copy = checkNotNull(SuitePermissionCopy.forApp(app))
            assertTrue("${app.label} body is long: ${copy.body}", copy.body.length <= BODY_MAX && sentences(copy.body).size <= 2)
            assertTrue("privacy line is long", SuitePermissionCopy.PRIVACY_LINE.length <= BODY_MAX && sentences(SuitePermissionCopy.PRIVACY_LINE).size <= 2)
        }
        assertTrue(SuiteCopy.INTRO_BODY.length <= BODY_MAX + 20)
    }

    @Test
    fun noFillerWords() {
        val offenders = sources().flatMap { file ->
            file.text.lines().mapIndexedNotNull { i, line ->
                val code = line.substringBefore("//")
                if (code.contains('"') && filler.containsMatchIn(code.substringAfter('"'))) "${file.name}:${i + 1}: ${line.trim()}" else null
            }
        } + listOf(SuiteCopy.INTRO_BODY, SuiteCopy.ACCOUNTS_BODY, SuitePermissionCopy.PRIVACY_LINE).filter { filler.containsMatchIn(it) }
        assertTrue("Plain words, please (and no 'please'): $offenders", offenders.isEmpty())
    }

    private companion object {
        const val TITLE_MAX = 40
        const val BODY_MAX = 100
    }
}
