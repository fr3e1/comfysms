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

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageStatsTest {

    @Test fun allBlack() {
        val r = ImageStats.compute(IntArray(100) { 0xFF000000.toInt() })
        assertEquals(0f, r.meanLuma, 1e-6f)
        assertEquals(0xFF000000.toInt(), r.seed)
    }

    @Test fun allWhite() {
        val r = ImageStats.compute(IntArray(100) { 0xFFFFFFFF.toInt() })
        assertEquals(1f, r.meanLuma, 1e-6f)
        assertEquals(0xFFFFFFFF.toInt(), r.seed)
    }

    @Test fun dominantHueWins() {
        // 70 blue-ish pixels, 30 red pixels: the blue bucket is the most populated
        val pixels = IntArray(100) { if (it < 70) 0xFF2040C0.toInt() else 0xFFC02020.toInt() }
        assertEquals(0xFF2040C0.toInt(), ImageStats.compute(pixels).seed)
    }

    @Test fun seedAveragesWithinTheBucket() {
        val pixels = IntArray(10) { if (it % 2 == 0) 0xFF2040C0.toInt() else 0xFF2040B0.toInt() }
        // both hues fall in the 220..230 degree bucket; the average blue is 0xB8
        assertEquals(0xFF2040B8.toInt(), ImageStats.compute(pixels).seed)
    }

    @Test fun nearGreyFallsBackToTheAverageOfAllPixels() {
        val pixels = intArrayOf(0xFF808080.toInt(), 0xFF828282.toInt(), 0xFF848484.toInt(), 0xFF868686.toInt())
        assertEquals(0xFF838383.toInt(), ImageStats.compute(pixels).seed)
    }

    @Test fun veryDarkAndVeryBrightSaturatedPixelsAreExcludedFromBuckets() {
        val pixels = intArrayOf(0xFF200000.toInt(), 0xFFFF0000.toInt())   // v = 0.125 and v = 1.0
        val r = ImageStats.compute(pixels)
        assertEquals(0xFF900000.toInt(), r.seed)
    }

    @Test fun emptyIsUnknown() {
        val r = ImageStats.compute(IntArray(0))
        assertEquals(Preferences.CHAT_BG_LUMA_UNKNOWN, r.meanLuma, 0f)
        assertEquals(Preferences.CHAT_BG_SEED_NONE, r.seed)
    }

    @Test fun seedIsNeverNoneForRealImages() {
        assertTrue(ImageStats.compute(IntArray(4)).seed != Preferences.CHAT_BG_SEED_NONE)
    }

    @Test fun needsCompute() {
        assertTrue(ImageStats.needsCompute(-1f, true))
        assertTrue(ImageStats.needsCompute(-0.5f, true))
        assertFalse(ImageStats.needsCompute(-1f, false))
        assertFalse(ImageStats.needsCompute(0f, true))
        assertFalse(ImageStats.needsCompute(0.6f, true))
        assertFalse(ImageStats.needsCompute(0.6f, false))
    }
}
