/*
 * Copyright (C) 2026 ComfySMS contributors.
 *
 * This file is part of ComfySMS, based on QUIK and QKSMS.
 *
 * ComfySMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * ComfySMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards AC17: every upstream preference key, type and default stays exactly as in QUIK 7f8b3371.
 * Reads Preferences.kt as text (the working directory of a Gradle unit test is the module directory).
 */
class PreferencesBaselineTest {

    private val source = File("src/main/java/com/moez/QKSMS/util/Preferences.kt")
    private val golden = File("src/test/resources/prefs-baseline-7f8b3371.txt")

    /** Baseline lines changed on purpose, old to new. ADR-063: the MMS size limit defaults to "Automatic". */
    private val intendedChanges = mapOf("Integer|mmsSize|, 300" to "Integer|mmsSize|, -1")

    /** The baseline as the current source should read it. */
    private fun expectedBaseline(): List<String> =
        golden.readLines().filter { it.isNotEmpty() }.map { intendedChanges[it] ?: it }

    private val perThreadPrefixes = listOf(
        "theme_", "notifications_", "notification_previews_", "wake_", "vibration", "ringtone_"
    )

    @Test
    fun goldenFileIsSortedAndNotEmpty() {
        val lines = golden.readLines().filter { it.isNotEmpty() }
        assertTrue(lines.size > 40)
        assertEquals(lines.sorted(), lines)
    }

    @Test
    fun extractionFindsBalancedMultiLineDefaults() {
        val lines = extract(source.readText())
        assertTrue(lines.any { it.startsWith("Integer|nightMode|") && it.contains("NIGHT_MODE_SYSTEM") && it.contains("NIGHT_MODE_OFF") })
        assertTrue(lines.any { it.startsWith("String|ringtone|") && it.contains("DEFAULT_NOTIFICATION_URI.toString()") })
    }

    @Test
    fun everyBaselineLineIsUnchangedInCurrentSource() {
        val current = extract(source.readText()).toSet()
        val missing = expectedBaseline().filter { it !in current }
        assertTrue("Changed or removed upstream preferences: $missing", missing.isEmpty())
    }

    @Test
    fun intendedChangesNameRealBaselineLines() {
        assertTrue(golden.readLines().containsAll(intendedChanges.keys))
    }

    @Test
    fun newKeysDoNotCollideWithBaselineKeysOrPerThreadPrefixes() {
        val baselineKeys = expectedBaseline().map { it.split("|")[1] }.toSet()
        val baselineLines = expectedBaseline().toSet()
        val added = extract(source.readText()).filter { it !in baselineLines }
        for (line in added) {
            val key = line.split("|")[1]
            assertFalse("New key $key equals a baseline key", key in baselineKeys)
            assertFalse("New key $key uses a per-thread prefix", perThreadPrefixes.any { key.startsWith(it) })
        }
    }

    @Test
    fun newPreferencesHaveTheContractKeysAndDefaults() {
        val baseline = expectedBaseline().toSet()
        val added = extract(source.readText()).filter { it !in baseline }.toSet()
        val expectedM11 = setOf(
            "Integer|chatBackgroundDim|, 0",
            "Integer|chatBackgroundBlur|, 0",
            "Float|chatBackgroundFocusX|, 0.5f",
            "Float|chatBackgroundFocusY|, 0.5f",
            "Float|chatBackgroundZoom|, CHAT_BG_ZOOM_MIN",
            "Float|chatBackgroundLuma|, CHAT_BG_LUMA_UNKNOWN",
            "Integer|chatBackgroundSeed|, CHAT_BG_SEED_NONE",
            "Integer|chatBackgroundAutoDim|, TRISTATE_OFF",
            "Integer|chatBackgroundMatchColors|, TRISTATE_OFF",
            "Integer|chatBackground_\$threadId|, CHAT_BG_INHERIT",
            "Integer|chatBackgroundColor_\$threadId|, chatBackgroundColor.get()",
            "Long|chatBackgroundImageVersion_\$threadId|, 0L",
            "Integer|chatBackgroundDim_\$threadId|, 0",
            "Integer|chatBackgroundBlur_\$threadId|, 0",
            "Float|chatBackgroundFocusX_\$threadId|, 0.5f",
            "Float|chatBackgroundFocusY_\$threadId|, 0.5f",
            "Float|chatBackgroundZoom_\$threadId|, CHAT_BG_ZOOM_MIN",
            "Float|chatBackgroundLuma_\$threadId|, CHAT_BG_LUMA_UNKNOWN",
            "Integer|chatBackgroundSeed_\$threadId|, CHAT_BG_SEED_NONE",
            "Integer|chatBackgroundAutoDim_\$threadId|, TRISTATE_INHERIT",
            "Integer|chatBackgroundMatchColors_\$threadId|, TRISTATE_INHERIT",
            "String|chatBackgroundFingerprint_\$threadId|, \"\""
        )
        val expected = setOf(
            "Integer|themeSource|, if (Build.VERSION.SDK_INT >= 31) THEME_SOURCE_DYNAMIC else THEME_SOURCE_CUSTOM",
            "Integer|bubbleStyle|, BUBBLE_STYLE_ROUNDED",
            "Integer|bubbleInColor|, COLOR_AUTO",
            "Integer|bubbleOutColor|, COLOR_AUTO",
            "Integer|fontFamily|, FONT_LATO",
            "Integer|fontFamily|",
            "Integer|chatBackground|, CHAT_BG_NONE",
            "Integer|chatBackgroundColor|, 0xFFECEFF1.toInt()",
            "Long|chatBackgroundImageVersion|, 0L",
            "Integer|enterBehavior|, ENTER_NEWLINE",
            "Integer|timestampMode|, TIMESTAMP_GROUPED",
            "Boolean|avatarsInChat|, true",
            "Boolean|avatarsInList|, true",
            "Integer|avatarShape|, AVATAR_SHAPE_CIRCLE",
            "Boolean|animations|, true",
            "Integer|ledColor|, LED_DEFAULT",
            "Integer|ledColor_\$threadId|, default.get()"
        )
        assertTrue("M1 keys missing: ${expected - added}", added.containsAll(expected))
        val expectedM12 = setOf("Boolean|reactionsEnabled|, true")
        assertEquals(expectedM11 + expectedM12, added - expected)
    }

    @Test
    fun ledColorAndMigrationWiringMatchContract() {
        val text = source.readText().replace(Regex("""\s+"""), " ")
        assertTrue(text.contains("fun ledColor(threadId: Long = 0): Preference<Int> {"))
        assertTrue(text.contains("0L -> default else -> rxPrefs.getInteger(\"ledColor_\$threadId\", default.get())"))
        assertTrue(text.contains(
            "if (!rxPrefs.getInteger(\"fontFamily\").isSet) { " +
                "fontFamily.set(PreferenceMigrations.fontFamilyFromLegacy(systemFont.get())) }"))
        // properties precede init (property order matters for init)
        assertTrue(text.indexOf("val animations =") < text.indexOf("init {"))
        assertTrue(text.indexOf("val systemFont =") < text.indexOf("val fontFamily ="))
    }

    private fun extract(text: String): List<String> {
        val result = mutableListOf<String>()
        val start = Regex("""rxPrefs\.get(\w+)\(\s*"([^"]+)"""")
        for (m in start.findAll(text)) {
            var depth = 1
            var i = m.range.last + 1
            val restStart = i
            while (i < text.length && depth > 0) {
                when (text[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                i++
            }
            val rest = text.substring(restStart, i - 1).replace(Regex("""\s+"""), " ").trim()
            result.add("${m.groupValues[1]}|${m.groupValues[2]}|$rest")
        }
        return result.sorted()
    }


}
