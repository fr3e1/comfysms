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
import org.junit.Test

class ColorMathTest {

    private fun hsv(argb: Int, h: Float, s: Float, v: Float) =
        assertArrayEquals(floatArrayOf(h, s, v), ColorMath.toHsv(argb), 0.01f)

    @Test fun primariesAndNeutrals() {
        hsv(0xFFFF0000.toInt(), 0f, 1f, 1f)
        hsv(0xFF00FF00.toInt(), 120f, 1f, 1f)
        hsv(0xFF0000FF.toInt(), 240f, 1f, 1f)
        hsv(0xFFFFFF00.toInt(), 60f, 1f, 1f)
        hsv(0xFF000000.toInt(), 0f, 0f, 0f)
        hsv(0xFFFFFFFF.toInt(), 0f, 0f, 1f)
        hsv(0xFF808080.toInt(), 0f, 0f, 128f / 255f)
    }

    @Test fun magentaWrapsToPositiveHue() {
        hsv(0xFFFF0080.toInt(), 329.88f, 1f, 1f)
    }

    @Test fun fromHsvPrimariesAreOpaque() {
        assertEquals(0xFFFF0000.toInt(), ColorMath.fromHsv(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), ColorMath.fromHsv(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), ColorMath.fromHsv(240f, 1f, 1f))
        assertEquals(0xFF000000.toInt(), ColorMath.fromHsv(77f, 1f, 0f))
        assertEquals(0xFFFFFFFF.toInt(), ColorMath.fromHsv(77f, 0f, 1f))
    }

    @Test fun fromHsvWrapsAndClamps() {
        assertEquals(ColorMath.fromHsv(10f, 0.5f, 0.5f), ColorMath.fromHsv(370f, 0.5f, 0.5f))
        assertEquals(ColorMath.fromHsv(350f, 0.5f, 0.5f), ColorMath.fromHsv(-10f, 0.5f, 0.5f))
        assertEquals(ColorMath.fromHsv(0f, 1f, 1f), ColorMath.fromHsv(0f, 5f, 5f))
    }

    @Test fun roundTripIsCloseForOpaqueColours() {
        for (c in listOf(0xFF204060, 0xFFC08040, 0xFF30A050, 0xFFE0E0A0, 0xFF123456)) {
            val argb = c.toInt()
            val (h, s, v) = ColorMath.toHsv(argb).toList()
            val back = ColorMath.fromHsv(h, s, v)
            for (shift in listOf(16, 8, 0)) {
                assertEquals(((argb shr shift) and 0xFF).toDouble(), ((back shr shift) and 0xFF).toDouble(), 1.0)
            }
        }
    }
}
