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
package dev.octoshrimpy.quik.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastUtilsTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test
    fun luminanceOfBlackAndWhite() {
        assertEquals(0.0, ContrastUtils.relativeLuminance(black), 1e-9)
        assertEquals(1.0, ContrastUtils.relativeLuminance(white), 1e-9)
    }

    @Test
    fun luminanceIgnoresAlpha() {
        assertEquals(
            ContrastUtils.relativeLuminance(0xFF336699.toInt()),
            ContrastUtils.relativeLuminance(0x10336699), 1e-12)
    }

    @Test
    fun luminanceOfPrimaries() {
        assertEquals(0.2126, ContrastUtils.relativeLuminance(0xFFFF0000.toInt()), 1e-9)
        assertEquals(0.7152, ContrastUtils.relativeLuminance(0xFF00FF00.toInt()), 1e-9)
        assertEquals(0.0722, ContrastUtils.relativeLuminance(0xFF0000FF.toInt()), 1e-9)
    }

    @Test
    fun luminanceUsesLinearSegmentBelowThreshold() {
        // 10/255 = 0.0392 <= 0.03928: linear segment, 0.0392157 / 12.92 * 0.2126 for red
        assertEquals(10 / 255.0 / 12.92 * 0.2126, ContrastUtils.relativeLuminance(0xFF0A0000.toInt()), 1e-9)
    }

    @Test
    fun contrastRatioBlackOnWhiteIs21() {
        assertEquals(21.0, ContrastUtils.contrastRatio(black, white), 1e-9)
    }

    @Test
    fun contrastRatioIsSymmetricAndAtLeastOne() {
        val a = 0xFF0097A7.toInt()
        val b = 0xFFECEFF1.toInt()
        assertEquals(ContrastUtils.contrastRatio(a, b), ContrastUtils.contrastRatio(b, a), 1e-12)
        assertEquals(1.0, ContrastUtils.contrastRatio(a, a), 1e-12)
    }

    @Test
    fun textColorForExtremes() {
        assertEquals(white, ContrastUtils.textColorFor(black))
        assertEquals(black, ContrastUtils.textColorFor(white))
    }

    @Test
    fun textColorForMeetsAaForEveryGreyAndAssortedColours() {
        val colours = (0..255).map { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it } +
            listOf(0xFF0097A7.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(),
                0xFFFFEB3B.toInt(), 0xFF757575.toInt(), 0xFF767676.toInt(), 0xFF808080.toInt())
        for (bg in colours) {
            val ratio = ContrastUtils.contrastRatio(ContrastUtils.textColorFor(bg), bg)
            assertTrue("bg=${Integer.toHexString(bg)} ratio=$ratio", ratio >= 4.5)
        }
    }

}
