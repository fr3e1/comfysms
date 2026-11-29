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

import dev.octoshrimpy.quik.common.theme.FontFamilies
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyAsyncResourceTest {

    /** Mirrors TextViewStyler/SettingsController: the bundled Lato is only asked for when the family is Lato. */
    private fun apply(fontFamily: Int, lato: LazyAsyncResource<String>, out: MutableList<String>) {
        if (FontFamilies.systemFamilyName(fontFamily) == null) lato.get { out.add(it) }
    }

    @Test fun nonLatoFontsNeverRequestTheDownloadableFont() {
        var requests = 0
        val lato = LazyAsyncResource<String> { requests++ }
        val out = mutableListOf<String>()
        listOf(Preferences.FONT_SYSTEM, Preferences.FONT_SERIF, Preferences.FONT_MONO, Preferences.FONT_CONDENSED)
                .forEach { apply(it, lato, out) }
        assertEquals(0, requests)
        assertFalse(lato.hasRequested)
    }

    @Test fun latoRequestsOnceAndServesAllCallbacks() {
        var requests = 0
        var deliver: ((String) -> Unit)? = null
        val lato = LazyAsyncResource<String> { requests++; deliver = it }
        val out = mutableListOf<String>()
        apply(Preferences.FONT_LATO, lato, out)
        apply(Preferences.FONT_LATO, lato, out)
        assertEquals(1, requests)
        assertTrue(out.isEmpty())
        deliver!!("lato")
        assertEquals(listOf("lato", "lato"), out)
        apply(Preferences.FONT_LATO, lato, out)
        assertEquals(3, out.size)
        assertEquals(1, requests)
    }
}
