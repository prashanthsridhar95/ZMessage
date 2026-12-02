package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The suite's icons keep one optical size (docs/SUITE_DESIGN.md, section 7b): each launcher glyph sits inside the 66 dp safe zone of the
 * 108 dp canvas and is about as large as the others, and every glyph the suite draws in its UI is a 24 dp icon on a 24 unit grid.
 */
class SuiteIconPolicyTest {
    private val res get() = File(Sources.appRoot(), "src/main/res")

    private fun drawable(name: String): String = File(res, "drawable/$name.xml").readText()

    /** The bounding box (left, top, right, bottom) of every coordinate in the vector's absolute M/L/C paths, control points included. */
    private fun bounds(xml: String): List<Float> {
        val points = Regex("""android:pathData="([^"]+)"""").findAll(xml).flatMap { path ->
            path.groupValues[1].replace(Regex("[A-Za-z]"), " ").trim().split(Regex("[\\s]+")).flatMap { it.split(',') }.map { it.toFloat() }
                .chunked(2)
        }.toList()
        return listOf(points.minOf { it[0] }, points.minOf { it[1] }, points.maxOf { it[0] }, points.maxOf { it[1] })
    }

    private val launchers = listOf("contacts", "phone", "calendar").map { "ic_launcher_${it}_foreground" }

    @Test
    fun launcherGlyphsSitInsideTheSafeZone() {
        launchers.forEach { name ->
            val (left, top, right, bottom) = bounds(drawable(name))
            assertTrue("$name leaves the 66 dp safe zone: $left,$top,$right,$bottom", left >= SAFE_MIN && top >= SAFE_MIN && right <= SAFE_MAX && bottom <= SAFE_MAX)
        }
    }

    @Test
    fun launcherGlyphsShareOneOpticalSize() {
        val sizes = launchers.map { name ->
            val (left, top, right, bottom) = bounds(drawable(name))
            maxOf(right - left, bottom - top)
        }
        sizes.forEachIndexed { i, size ->
            assertTrue("${launchers[i]} is $size of 108: it should be $MIN_GLYPH to $MAX_GLYPH, like the Zyke Message mark", size in MIN_GLYPH..MAX_GLYPH)
        }
    }

    @Test
    fun everyLauncherUsesItsGlyphAsTheThemedLayer() {
        listOf("contacts", "phone", "calendar").forEach { app ->
            val xml = File(res, "mipmap-anydpi-v26/ic_launcher_$app.xml").readText()
            assertTrue("$app themed layer", "<monochrome android:drawable=\"@drawable/ic_launcher_${app}_foreground\"" in xml)
        }
    }

    @Test
    fun suiteIconsAre24dpOn24Units() {
        val names = Regex("""R\.drawable\.(\w+)""").findAll(Sources.declaring("object SuiteIcons").text).map { it.groupValues[1] }.toList()
        assertTrue("no icons found", names.size > 20)
        names.forEach { name ->
            val xml = drawable(name)
            assertTrue("$name is not 24 dp", Regex("""android:width="24dp"""").containsMatchIn(xml) && Regex("""android:height="24dp"""").containsMatchIn(xml))
            assertTrue("$name is not on a 24 unit grid", Regex("""viewportWidth="24(\.0)?"""").containsMatchIn(xml) && Regex("""viewportHeight="24(\.0)?"""").containsMatchIn(xml))
        }
    }

    private companion object {
        const val SAFE_MIN = 21f
        const val SAFE_MAX = 87f
        const val MIN_GLYPH = 36f
        const val MAX_GLYPH = 44f
    }
}
