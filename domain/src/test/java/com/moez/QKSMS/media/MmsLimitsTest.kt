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
package dev.octoshrimpy.quik.media

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class MmsLimitsTest {

    @Test
    fun limitBytesAutomaticUsesCarrier() {
        assertEquals(100000, MmsLimits.limitBytes(-1, 100000))
        assertEquals(307200, MmsLimits.limitBytes(-1, 307200))
    }

    @Test
    fun limitBytesAutomaticFallsBack() {
        assertEquals(307200, MmsLimits.limitBytes(-1, 0))
        assertEquals(307200, MmsLimits.limitBytes(-1, -1))
    }

    @Test
    fun limitBytesAutomaticCappedAtHardCap() {
        assertEquals(5242880, MmsLimits.limitBytes(-1, 5242880))
        assertEquals(5242880, MmsLimits.limitBytes(-1, 5242881))
        assertEquals(5242880, MmsLimits.limitBytes(-1, 6000000))
    }

    @Test
    fun limitBytesPreferenceZeroIsHardCap() {
        assertEquals(5242880, MmsLimits.limitBytes(0, 0))
        assertEquals(5242880, MmsLimits.limitBytes(0, 100000))
        assertEquals(5242880, MmsLimits.limitBytes(0, 6000000))
    }

    @Test
    fun limitBytesPreferencePositive() {
        assertEquals(1024, MmsLimits.limitBytes(1, 0))
        assertEquals(307200, MmsLimits.limitBytes(300, 0))
        assertEquals(5242880, MmsLimits.limitBytes(5120, 0))
        assertEquals(5242880, MmsLimits.limitBytes(5121, 0))
        assertEquals(2048000, MmsLimits.limitBytes(2000, 0))
    }

    @Test
    fun usableBytes() {
        assertEquals(289792, MmsLimits.usableBytes(307200, 0, 0, 0))
        assertEquals(289752, MmsLimits.usableBytes(307200, 1, 0, 0))
        assertEquals(289536, MmsLimits.usableBytes(307200, 0, 1, 0))
        assertEquals(289692, MmsLimits.usableBytes(307200, 0, 0, 100))
        assertEquals(289406, MmsLimits.usableBytes(307200, 2, 1, 50))
    }

    @Test
    fun usableBytesClampedAtZero() {
        assertEquals(0, MmsLimits.usableBytes(0, 0, 0, 0))
        assertEquals(0, MmsLimits.usableBytes(20, 0, 0, 0))
    }

    @Test
    fun usableBytesZeroBoundary() {
        assertEquals(0, MmsLimits.usableBytes(2155, 0, 0, 0))
        assertEquals(0, MmsLimits.usableBytes(2156, 0, 0, 0))
        assertEquals(1, MmsLimits.usableBytes(2157, 0, 0, 0))
    }

    @Test
    fun overrideBytesAtOrBelowLimitIsNull() {
        assertNull(MmsLimits.overrideBytes(307200, 307200))
        assertNull(MmsLimits.overrideBytes(307199, 307200))
        assertNull(MmsLimits.overrideBytes(5242880, 6000000))
        assertEquals(5242880, MmsLimits.overrideBytes(5242880, 0))
    }

    @Test
    fun overrideBytesAboveLimit() {
        assertEquals(308225, MmsLimits.overrideBytes(307201, 307200))
        assertEquals(308225, MmsLimits.overrideBytes(307201, 0))
        assertEquals(5242880, MmsLimits.overrideBytes(5242881, 6000000))
    }
}
