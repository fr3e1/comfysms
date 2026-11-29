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

class ThemeResolverTest {

    private val dyn = Preferences.THEME_SOURCE_DYNAMIC
    private val custom = Preferences.THEME_SOURCE_CUSTOM

    @Test fun dynamicAvailableBoundary() {
        assertFalse(ThemeResolver.dynamicAvailable(30))
        assertTrue(ThemeResolver.dynamicAvailable(31))
        assertTrue(ThemeResolver.dynamicAvailable(36))
        assertEquals(31, ThemeResolver.DYNAMIC_MIN_SDK)
    }

    @Test fun overrideWinsOverEverything() {
        assertEquals(3, ThemeResolver.accent(dyn, 34, 1, 2, 3))
        assertEquals(3, ThemeResolver.accent(custom, 34, 1, 2, 3))
        assertEquals(3, ThemeResolver.accent(dyn, 28, null, 2, 3))
    }

    @Test fun dynamicUsedWhenSourceDynamicAvailableAndNonNull() {
        assertEquals(1, ThemeResolver.accent(dyn, 31, 1, 2, null))
    }

    @Test fun customUsedWhenSourceCustom() {
        assertEquals(2, ThemeResolver.accent(custom, 34, 1, 2, null))
    }

    @Test fun customUsedBelowApi31EvenIfDynamicSource() {
        assertEquals(2, ThemeResolver.accent(dyn, 30, 1, 2, null))
    }

    @Test fun customUsedWhenDynamicPrimaryNull() {
        assertEquals(2, ThemeResolver.accent(dyn, 34, null, 2, null))
    }

    @Test fun unknownSourceFallsBackToCustom() {
        assertEquals(2, ThemeResolver.accent(99, 34, 1, 2, null))
    }

    @Test fun useBlackOnlyWhenNightAndPref() {
        assertTrue(ThemeResolver.useBlack(true, true))
        assertFalse(ThemeResolver.useBlack(true, false))
        assertFalse(ThemeResolver.useBlack(false, true))
        assertFalse(ThemeResolver.useBlack(false, false))
    }

    @Test fun surfaceColorBlackOrDefault() {
        val default = 0xFF192025.toInt()
        assertEquals(0xFF000000.toInt(), ThemeResolver.surfaceColor(true, true, default))
        assertEquals(default, ThemeResolver.surfaceColor(true, false, default))
        assertEquals(default, ThemeResolver.surfaceColor(false, true, default))
    }
}
