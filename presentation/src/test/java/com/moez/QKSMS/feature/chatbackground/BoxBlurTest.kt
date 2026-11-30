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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxBlurTest {

    @Test fun radiusZeroOrNegativeIsACopy() {
        val src = intArrayOf(0xFF102030.toInt(), 0xFF405060.toInt(), 0xFF708090.toInt(), 0xFFA0B0C0.toInt())
        for (r in listOf(0, -3)) {
            val out = BoxBlur.blur(src, 2, 2, r)
            assertArrayEquals(src, out)
            assertNotSame(src, out)
        }
    }

    @Test fun uniformImageIsUnchanged() {
        val src = IntArray(7 * 5) { 0xFF336699.toInt() }
        assertArrayEquals(src, BoxBlur.blur(src, 7, 5, 4))
    }

    @Test fun impulseSpreadsAndKeepsRoughlyItsEnergy() {
        val w = 15
        val h = 15
        val src = IntArray(w * h) { 0xFF000000.toInt() }
        src[7 * w + 7] = 0xFFFFFFFF.toInt()
        val out = BoxBlur.blur(src, w, h, 2)
        assertTrue((out[7 * w + 7] and 0xFF) < 255)
        assertTrue((out[7 * w + 8] and 0xFF) > 0)
        assertTrue((out[8 * w + 6] and 0xFF) > 0)
        assertEquals(0, out[0] and 0xFF)
    }

    @Test fun alphaIsKeptPerPixel() {
        val src = intArrayOf(0x80FF0000.toInt(), 0x40000000, 0xFF00FF00.toInt(), 0x0000FF00)
        val out = BoxBlur.blur(src, 2, 2, 1)
        for (i in src.indices) assertEquals(src[i] ushr 24, out[i] ushr 24)
    }

    @Test fun radiusLargerThanImageStillWorks() {
        val src = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        val out = BoxBlur.blur(src, 2, 1, 50)
        // edges are extended, so both pixels end up near the mean (127.5)
        for (p in out) assertTrue(Math.abs((p and 0xFF) - 128) <= 8)
    }

    @Test fun emptyImageIsAccepted() {
        assertEquals(0, BoxBlur.blur(IntArray(0), 0, 0, 3).size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun sizeMismatchThrows() {
        BoxBlur.blur(IntArray(5), 2, 2, 1)
    }
}
