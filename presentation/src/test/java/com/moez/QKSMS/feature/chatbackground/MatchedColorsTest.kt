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
package dev.octoshrimpy.quik.feature.chatbackground

import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MatchedColorsTest {

    @Test fun seedNoneGivesNull() {
        assertNull(MatchedColors.forSeed(Preferences.CHAT_BG_SEED_NONE, false))
        assertNull(MatchedColors.forSeed(Preferences.CHAT_BG_SEED_NONE, true))
    }

    @Test fun formulaForAKnownSeed() {
        val seed = 0xFF204080.toInt()                // h = 220, s = 0.75, v = 0.502
        val day = MatchedColors.forSeed(seed, false)!!
        assertEquals(ColorMath.fromHsv(220f, 0.60f, 0.80f), day.incoming)
        assertEquals(ColorMath.fromHsv(220f, 0.25f, 0.93f), day.outgoing)
        val night = MatchedColors.forSeed(seed, true)!!
        assertEquals(ColorMath.fromHsv(220f, 0.60f, 0.45f), night.incoming)
        assertEquals(ColorMath.fromHsv(220f, 0.25f, 0.28f), night.outgoing)
    }

    @Test fun lowSaturationSeedsKeepTheirSaturation() {
        val seed = ColorMath.fromHsv(100f, 0.10f, 0.5f)
        val day = MatchedColors.forSeed(seed, false)!!
        assertEquals(0.10f, ColorMath.toHsv(day.incoming)[1], 0.02f)
    }

    @Test fun textIsReadableOnEveryMatchedFill() {
        for (night in listOf(false, true)) {
            for (hue in 0 until 360) {
                for (sat in listOf(0.1f, 0.4f, 0.7f, 1f)) {
                    val seed = ColorMath.fromHsv(hue.toFloat(), sat, 0.6f)
                    val pair = MatchedColors.forSeed(seed, night)
                    assertNotNull(pair)
                    for (fill in listOf(pair!!.incoming, pair.outgoing)) {
                        val ratio = ContrastUtils.contrastRatio(ContrastUtils.textColorFor(fill), fill)
                        assertTrue("hue $hue sat $sat night $night ratio $ratio", ratio >= 4.5)
                    }
                }
            }
        }
    }

    @Test fun incomingBubbleStandsOutFromTheSeedForDesignSeeds() {
        val cases = listOf(
            0xFF202060.toInt() to false, 0xFF603020.toInt() to false, 0xFF205030.toInt() to false,
            0xFFE0E0A0.toInt() to true, 0xFFA0D0F0.toInt() to true, 0xFFF0B0B0.toInt() to true
        )
        for ((seed, night) in cases) {
            val incoming = MatchedColors.forSeed(seed, night)!!.incoming
            val diff = abs(ContrastUtils.relativeLuminance(incoming) - ContrastUtils.relativeLuminance(seed))
            assertTrue("seed ${Integer.toHexString(seed)} night $night diff $diff", diff >= 0.10)
        }
    }
}
