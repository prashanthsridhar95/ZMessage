package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What keeps Phone, Contacts and Calendar quick (docs/SUITE_DESIGN.md, section 7c): tabs that are kept, photos that are cached, work off the main thread. */
class SuitePerformancePolicyTest {
    private val apps = listOf("phone", "contacts", "calendar")

    @Test
    fun photosAreSampledToTheirPebble() {
        assertEquals(1, SuitePhotoSampling.sampleSize(96, 96, 96))
        assertEquals(1, SuitePhotoSampling.sampleSize(100, 100, 96))
        assertEquals(2, SuitePhotoSampling.sampleSize(200, 200, 96))
        assertEquals(8, SuitePhotoSampling.sampleSize(3000, 4000, 300))
        assertEquals(1, SuitePhotoSampling.sampleSize(64, 64, 128))
        assertEquals(1, SuitePhotoSampling.sampleSize(0, 0, 128))
        assertEquals(1, SuitePhotoSampling.sampleSize(500, 500, 0))
    }

    @Test
    fun theThreeAppsShareOnePhotoCacheAndNoneDecodesItself() {
        val offenders = apps.flatMap { Sources.presentation(it).files }.filter { "BitmapFactory" in it.text && it.name != "ContactsRoutes.kt" }.map { it.name }
        assertTrue("Decode photos only through rememberSuitePhoto (cached, downscaled, off the main thread): $offenders", offenders.isEmpty())
        val photos = Sources.declaring("fun rememberSuitePhoto").text
        assertTrue("an LruCache sized in bytes", "LruCache" in photos && "sizeOf" in photos)
        assertTrue("decoding runs off the main thread", "Dispatchers.Default" in photos)
        assertTrue("decoded at the size of the avatar", "inSampleSize" in photos)
    }

    @Test
    fun tabsStayComposedAndOnlyOpacityAndAShiftAnimate() {
        val host = Sources.declaring("fun SuiteTabSwap").text
        assertTrue("shown tabs are kept", "keepAlive" in host && "kept" in host)
        assertFalse("no size animation on the large content", "SizeTransform" in host || "animateContentSize" in host)
        assertTrue("opacity without an offscreen layer", "CompositingStrategy.ModulateAlpha" in host)
        assertTrue("a tab out of sight takes no touches and is hidden from a screen reader", "inert()" in host && "clearAndSetSemantics" in host)
        listOf("PhoneScreen", "CalendarScreen", "ContactsHomeScreen").forEach { name ->
            val file = Sources.presentation("").files.first { it.name == "$name.kt" }
            assertTrue("$name switches places through SuiteTabSwap", "SuiteTabSwap(" in file.text)
            assertFalse("$name must not rebuild its places with AnimatedContent", "AnimatedContent(" in file.text)
        }
    }

    @Test
    fun nothingSortsOrGroupsInsideAComposableWithoutRemember() {
        val guards = listOf("remember", "produceState", "derivedStateOf")
        val heavy = Regex("""\.(sorted|sortedBy|sortedWith|sortedByDescending|groupBy)\b""")
        val offenders = apps.flatMap { Sources.presentation(it).files }.filterNot { it.name.contains("ViewModel") || it.name.contains("Contract") || "/incall/" in it.path || "/recording/" in it.path }
            .flatMap { file ->
                file.text.lines().mapIndexedNotNull { index, line ->
                    val code = line.substringBefore("//")
                    if (heavy.containsMatchIn(code) && guards.none { it in code })
                        "${file.name}:${index + 1}: ${line.trim()}" else null
                }
            }.filterNot { "CalendarEventActions" in it }
        assertTrue("Sort and group in the view model, or inside remember(key) { }:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
