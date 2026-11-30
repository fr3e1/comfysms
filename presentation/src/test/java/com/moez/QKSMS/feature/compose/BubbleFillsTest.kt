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
package dev.octoshrimpy.quik.feature.compose

import dev.octoshrimpy.quik.common.bubble.BubbleColors
import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.feature.chatbackground.BubblePair
import dev.octoshrimpy.quik.feature.chatbackground.ColorMath
import dev.octoshrimpy.quik.feature.chatbackground.MatchedColors
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleFillsTest {

    private val matched = BubblePair(incoming = 0xFF334455.toInt(), outgoing = 0xFFEEDDCC.toInt())
    private val userOut = 0xFF112233.toInt()
    private val userIn = 0xFF445566.toInt()
    private val theme = 0xFF00AA00.toInt()
    private val default = 0xFFABCDEF.toInt()

    @Test
    fun noMatchKeepsTheUserColours() {
        assertEquals(default, BubbleFills.outgoing(null, Preferences.COLOR_AUTO, default))
        assertEquals(userOut, BubbleFills.outgoing(null, userOut, default))
        assertEquals(theme, BubbleFills.incoming(null, Preferences.COLOR_AUTO, null, theme))
        assertEquals(userIn, BubbleFills.incoming(null, userIn, null, theme))
        assertEquals(0xFF778899.toInt(), BubbleFills.incoming(null, userIn, 0xFF778899.toInt(), theme))
    }

    @Test
    fun matchedColoursOverrideUserAndConversationColours() {
        assertEquals(matched.outgoing, BubbleFills.outgoing(matched, userOut, default))
        assertEquals(matched.outgoing, BubbleFills.outgoing(matched, Preferences.COLOR_AUTO, default))
        assertEquals(matched.incoming, BubbleFills.incoming(matched, userIn, 0xFF778899.toInt(), theme))
        assertEquals(matched.incoming, BubbleFills.incoming(matched, Preferences.COLOR_AUTO, null, theme))
    }

    @Test
    fun outgoingTextColourIsForcedOnlyWhenNeeded() {
        assertFalse(BubbleFills.forcesTextColor(null, Preferences.COLOR_AUTO))
        assertTrue(BubbleFills.forcesTextColor(null, userOut))
        assertTrue(BubbleFills.forcesTextColor(matched, Preferences.COLOR_AUTO))
        assertTrue(BubbleFills.forcesTextColor(matched, userOut))
    }

    @Test
    fun textOnMatchedFillsHasAtLeast4_5Contrast() {
        for (isNight in listOf(false, true)) {
            for (hue in 0 until 360 step 15) {
                for (sat in listOf(0.0f, 0.3f, 0.6f, 1.0f)) {
                    val seed = ColorMath.fromHsv(hue.toFloat(), sat, 0.7f)
                    val pair = MatchedColors.forSeed(seed, isNight) ?: continue
                    for (fill in listOf(pair.incoming, pair.outgoing)) {
                        val ratio = ContrastUtils.contrastRatio(BubbleColors.textColor(fill), fill)
                        assertTrue("hue=$hue sat=$sat night=$isNight ratio=$ratio", ratio >= 4.5)
                    }
                }
            }
        }
    }

    @Test
    fun noSeedMeansNoMatchedPair() {
        assertEquals(null, MatchedColors.forSeed(Preferences.CHAT_BG_SEED_NONE, false))
    }
}
