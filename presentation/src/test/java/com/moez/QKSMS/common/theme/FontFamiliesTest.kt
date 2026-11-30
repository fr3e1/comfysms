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
import org.junit.Assert.assertNull
import org.junit.Test

class FontFamiliesTest {

    @Test fun latoUsesBundledFont() = assertNull(FontFamilies.systemFamilyName(Preferences.FONT_LATO))

    @Test fun systemFamilies() {
        assertEquals("sans-serif", FontFamilies.systemFamilyName(Preferences.FONT_SYSTEM))
        assertEquals("serif", FontFamilies.systemFamilyName(Preferences.FONT_SERIF))
        assertEquals("monospace", FontFamilies.systemFamilyName(Preferences.FONT_MONO))
        assertEquals("sans-serif-condensed", FontFamilies.systemFamilyName(Preferences.FONT_CONDENSED))
    }

    @Test fun unknownUsesBundledFont() {
        assertNull(FontFamilies.systemFamilyName(-1))
        assertNull(FontFamilies.systemFamilyName(99))
    }
}
