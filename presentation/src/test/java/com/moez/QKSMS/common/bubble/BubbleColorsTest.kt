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
package dev.octoshrimpy.quik.common.bubble

import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleColorsTest {

    private val theme = 0xFF0097A7.toInt()
    private val custom = 0xFFAA3366.toInt()
    private val override = 0xFF112233.toInt()
    private val default = 0xFFE0E0E0.toInt()

    @Test fun incoming_auto_uses_theme() {
        assertEquals(theme, BubbleColors.incoming(Preferences.COLOR_AUTO, null, theme))
    }

    @Test fun incoming_custom_pref_beats_theme() {
        assertEquals(custom, BubbleColors.incoming(custom, null, theme))
    }

    @Test fun incoming_conversation_override_wins_over_everything() {
        assertEquals(override, BubbleColors.incoming(Preferences.COLOR_AUTO, override, theme))
        assertEquals(override, BubbleColors.incoming(custom, override, theme))
    }

    @Test fun outgoing_auto_uses_default_bubble_colour() {
        assertEquals(default, BubbleColors.outgoing(Preferences.COLOR_AUTO, default))
    }

    @Test fun outgoing_custom_pref_wins() {
        assertEquals(custom, BubbleColors.outgoing(custom, default))
    }

    @Test fun text_colour_is_black_or_white_with_min_contrast() {
        val fills = listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), theme, custom, default, 0xFFFFEB3B.toInt(), 0xFF1A237E.toInt())
        for (fill in fills) {
            val text = BubbleColors.textColor(fill)
            assertTrue(text == 0xFFFFFFFF.toInt() || text == 0xFF000000.toInt())
            assertTrue(ContrastUtils.contrastRatio(text, fill) >= 4.5)
        }
    }

}
