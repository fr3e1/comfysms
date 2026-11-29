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
package dev.octoshrimpy.quik.common.notification

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LedPolicyTest {

    @Test fun offMapsToNull() {
        assertNull(LedPolicy.spec(Preferences.LED_OFF))
    }

    @Test fun defaultIsWhiteWithUpstreamTiming() {
        val spec = LedPolicy.spec(Preferences.LED_DEFAULT)
        assertNotNull(spec)
        assertEquals(0xFFFFFFFF.toInt(), spec!!.argb)
        assertEquals(500, spec.onMs)
        assertEquals(2000, spec.offMs)
    }

    @Test fun customColourKept() {
        assertEquals(LedSpec(0xFFF44336.toInt()), LedPolicy.spec(0xFFF44336.toInt()))
    }

    @Test fun paletteStartsWithOffAndDefaultAndHasNoDuplicates() {
        assertEquals(Preferences.LED_OFF, LedPolicy.PALETTE[0])
        assertEquals(Preferences.LED_DEFAULT, LedPolicy.PALETTE[1])
        assertEquals(LedPolicy.PALETTE.size, LedPolicy.PALETTE.toSet().size)
    }

    @Test fun paletteIndexAndColorAtRoundTrip() {
        LedPolicy.PALETTE.forEachIndexed { i, c ->
            assertEquals(i, LedPolicy.paletteIndex(c))
            assertEquals(c, LedPolicy.colorAt(i))
        }
    }

    @Test fun outOfPaletteAndOutOfRange() {
        assertEquals(-1, LedPolicy.paletteIndex(0x12345678))
        assertNull(LedPolicy.colorAt(-1))
        assertNull(LedPolicy.colorAt(LedPolicy.PALETTE.size))
    }
}
