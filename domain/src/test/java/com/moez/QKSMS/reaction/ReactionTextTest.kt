/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.reaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionTextTest {

    private val added = Regex(ReactionText.GOOGLE_ADDED_REGEX)
    private val removed = Regex(ReactionText.GOOGLE_REMOVED_REGEX)
    private val thumbs = "👍"

    @Test fun addIsExact() {
        val expected = "\u200a\u200b$thumbs\u200b to “\u200ahello\u200a”\u200a"
        assertEquals(expected, ReactionText.build(thumbs, "hello"))
        assertEquals(expected, ReactionText.build(thumbs, "hello", isRemoval = false))
    }

    @Test fun removalIsExact() {
        val expected = "\u200aRemoved \u200c$thumbs\u200c from “\u200ahello\u200a”\u200a"
        assertEquals(expected, ReactionText.build(thumbs, "hello", isRemoval = true))
    }

    @Test fun roundTripsThroughBothRegexes() {
        val a = added.find(ReactionText.build(thumbs, "hello")!!)!!
        assertEquals(thumbs, a.groupValues[1])
        assertEquals("hello", a.groupValues[2])
        val r = removed.find(ReactionText.build(thumbs, "hello", true)!!)!!
        assertEquals(thumbs, r.groupValues[1])
        assertEquals("hello", r.groupValues[2])
    }

    @Test fun regexesDoNotCrossMatch() {
        assertNull(removed.find(ReactionText.build(thumbs, "hello")!!))
        assertNull(added.find(ReactionText.build(thumbs, "hello", true)!!))
    }

    @Test fun iosGenericRegexesMatchNeither() {
        val iosAdded = Regex("^(?s)Reacted (.+?) to “(.+?)”$")
        val iosRemoved = Regex("^(?s)Removed (.+?) from “(.+?)”$")
        listOf(false, true).forEach { rem ->
            val body = ReactionText.build(thumbs, "hello", rem)!!
            assertNull(iosAdded.find(body))
            assertNull(iosRemoved.find(body))
        }
    }

    @Test fun quoteWithCurlyQuotesAndNewlineRoundTrips() {
        val text = "he said “no”\nthen left"
        val body = ReactionText.build(thumbs, text)!!
        assertEquals(text, added.find(body)!!.groupValues[2])
    }

    @Test fun sanitizeRemovesEveryClass() {
        val removedChars = listOf(
            '\u200a', '\u200b', '\u200c', '\ufeff', '\ufffc', '\u007F',
            '\u202a', '\u202b', '\u202c', '\u202d', '\u202e',
            '\u2066', '\u2067', '\u2068', '\u2069', '\u0000', '\u0001', '\u001F', '\u0008', '\u000B', '\u000C'
        )
        removedChars.forEach { assertEquals("a${it}b", "ab", ReactionText.sanitizeQuote("a${it}b")) }
    }

    @Test fun sanitizeKeepsOthers() {
        val kept = "a\u200db\u200eс\u200f\t\n\r\ufe0f x"
        assertEquals(kept, ReactionText.sanitizeQuote(kept))
    }

    @Test fun truncate100Unchanged() {
        val s = "a".repeat(100)
        assertEquals(s, ReactionText.truncateQuote(s))
    }

    @Test fun truncate101() {
        val out = ReactionText.truncateQuote("a".repeat(101))
        assertEquals("a".repeat(99) + "…", out)
    }

    private fun assertCutBefore(prefix: String, tail: String, expectedKept: String) {
        val s = prefix + tail
        val out = ReactionText.truncateQuote(s)
        assertTrue(out.endsWith("…"))
        assertTrue(out.length <= ReactionText.QUOTE_MAX_CHARS)
        assertEquals(expectedKept + "…", out)
    }

    @Test fun surrogatePairNotSplit() {
        // the pair occupies indexes 98..99
        assertCutBefore("a".repeat(98), "😀" + "b".repeat(20), "a".repeat(98))
    }

    @Test fun zwjFamilyNotSplit() {
        val family = "👨\u200d👩\u200d👧"
        val prefix = "a".repeat(97)
        val out = ReactionText.truncateQuote(prefix + family + "b".repeat(20))
        assertEquals(prefix + "…", out)
    }

    @Test fun skinToneNotSplit() {
        // thumb (2) at 98..99 would be followed by the modifier at 100; cut at 99 would split the pair
        val out = ReactionText.truncateQuote("a".repeat(97) + "👍🏽" + "b".repeat(20))
        assertEquals("a".repeat(97) + "…", out)
    }

    @Test fun flagPairNotSplit() {
        // a flag (4 units) at 96..99 stays whole or is dropped whole
        val flag = "🇺🇸"
        val out = ReactionText.truncateQuote("a".repeat(96) + flag + "b".repeat(20))
        assertEquals("a".repeat(96) + "…", out)
    }

    @Test fun accentedLetterNotSplit() {
        val out = ReactionText.truncateQuote("a".repeat(98) + "é" + "b".repeat(20))
        assertEquals("a".repeat(98) + "…", out)
    }

    @Test fun keycapNotSplit() {
        val out = ReactionText.truncateQuote("a".repeat(98) + "1\ufe0f\u20e3" + "b".repeat(20))
        assertEquals("a".repeat(98) + "…", out)
    }

    @Test fun allFlagsUsesFallbackWithEvenFlagCount() {
        val flags = "🇺🇸".repeat(30) // 120 units
        val out = ReactionText.truncateQuote(flags)
        assertTrue(out.endsWith("…"))
        assertTrue(out.length <= 100)
        val body = out.dropLast(1)
        assertEquals(0, body.codePointCount(0, body.length) % 2)
        assertTrue(body.isNotEmpty())
    }

    @Test fun blankQuotesAreNull() {
        assertNull(ReactionText.quoteFor("  "))
        assertNull(ReactionText.quoteFor("\u200b"))
        assertEquals("hi", ReactionText.quoteFor("h\u200bi"))
    }

    @Test fun buildRejectsBadInput() {
        assertNull(ReactionText.build("A", "hello"))
        assertNull(ReactionText.build("$thumbs\u200b", "hello"))
        assertNull(ReactionText.build(thumbs, "   "))
    }

    @Test fun bodyLengthBounds() {
        val long = "x".repeat(500)
        ReactionEmojis.ALL.forEach { e ->
            listOf(false, true).forEach { rem ->
                assertTrue("$e $rem", ReactionText.build(e, long, rem)!!.length <= ReactionText.MAX_BODY_CHARS)
            }
            val q = "y".repeat(56)
            assertTrue(ReactionText.build(e, q)!!.length <= 70)
        }
    }

    @Test fun regexConstantsAreTheOriginalLiterals() {
        assertEquals(
            "(?s)^\u200a[^\u200b\u200a]*\u200b([^\u200b]*)\u200b[^\u200b\u200a]*\u200a(.*)\u200a[^\u200b\u200a]*\u200a\\Z",
            ReactionText.GOOGLE_ADDED_REGEX
        )
        assertEquals(
            "(?s)^\u200a[^\u200c\u200a]*\u200c([^\u200c]*)\u200c[^\u200c\u200a]*\u200a(.*)\u200a[^\u200c\u200a]*\u200a\\Z",
            ReactionText.GOOGLE_REMOVED_REGEX
        )
    }

    @Test fun sameEmoji() {
        assertTrue(ReactionText.sameEmoji("❤", "❤\ufe0f"))
        assertTrue(ReactionText.sameEmoji("👍🏽", thumbs))
        assertFalse(ReactionText.sameEmoji(thumbs, "👎"))
    }

    @Test fun matchesQuote() {
        assertTrue(ReactionText.matchesQuote("hello", "hello"))
        assertTrue(ReactionText.matchesQuote("he\u200bllo", "hello"))
        val target = "w".repeat(150)
        assertTrue(ReactionText.matchesQuote(target, ReactionText.quoteFor(target)!!))
        assertTrue(ReactionText.matchesQuote("Hmm…", "Hmm…"))
        assertFalse(ReactionText.matchesQuote("goodbye", "hello"))
        assertFalse(ReactionText.matchesQuote("Hmm", "Hmm…"))
    }

    @Test fun markerFormat() {
        assertTrue(ReactionText.isMarkerFormat(ReactionText.build(thumbs, "hello")!!))
        assertTrue(ReactionText.looksLikeReaction(ReactionText.build(thumbs, "hello", true)!!))
        assertFalse(ReactionText.isMarkerFormat("hello"))
        assertFalse(ReactionText.looksLikeReaction("Reacted $thumbs to “hello”"))
        assertNotNull(ReactionText.quoteFor("hello"))
    }
}
