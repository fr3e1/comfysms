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
package dev.octoshrimpy.quik.common.theme

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicPaletteTest {

    @Test fun forcedNightModeBeatsSystem() {
        assertTrue(DynamicPalette.isNight(2, false))
        assertFalse(DynamicPalette.isNight(1, true))
    }

    @Test fun otherModesFollowSystem() {
        assertTrue(DynamicPalette.isNight(-1, true))
        assertFalse(DynamicPalette.isNight(-1, false))
        assertTrue(DynamicPalette.isNight(3, true))
    }

    @Test fun lightUses600DarkUses200() {
        assertEquals(600, DynamicPalette.primary(false, 200, 600))
        assertEquals(200, DynamicPalette.primary(true, 200, 600))
    }

    @Test fun dynamicSourceResolutionWithAndWithoutApi31() {
        val dyn = Preferences.THEME_SOURCE_DYNAMIC
        assertEquals(0xFF112233.toInt(), ThemeResolver.accent(dyn, 36, 0xFF112233.toInt(), 5, null))
        assertEquals(5, ThemeResolver.accent(dyn, 30, 0xFF112233.toInt(), 5, null))
    }

    @Test fun amoledSurfaceOverridesDynamicSurface() {
        val dynamicSurface = 0xFF1A1C1E.toInt()
        assertEquals(0xFF000000.toInt(), ThemeResolver.surfaceColor(true, true, dynamicSurface))
        assertEquals(dynamicSurface, ThemeResolver.surfaceColor(true, false, dynamicSurface))
        assertEquals(dynamicSurface, ThemeResolver.surfaceColor(false, true, dynamicSurface))
    }
}
