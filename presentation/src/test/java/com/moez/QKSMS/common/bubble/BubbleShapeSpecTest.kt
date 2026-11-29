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

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test

class BubbleShapeSpecTest {

    private val styles = listOf(
        Preferences.BUBBLE_STYLE_ROUNDED, Preferences.BUBBLE_STYLE_MODERN,
        Preferences.BUBBLE_STYLE_SQUARE, Preferences.BUBBLE_STYLE_PILL
    )

    @Test fun position_table() {
        assertEquals(BubblePosition.ONLY, BubbleShapeSpec.position(false, false))
        assertEquals(BubblePosition.FIRST, BubbleShapeSpec.position(false, true))
        assertEquals(BubblePosition.MIDDLE, BubbleShapeSpec.position(true, true))
        assertEquals(BubblePosition.LAST, BubbleShapeSpec.position(true, false))
    }

    @Test fun large_and_small_per_style() {
        assertEquals(18f, BubbleShapeSpec.large(Preferences.BUBBLE_STYLE_ROUNDED))
        assertEquals(20f, BubbleShapeSpec.large(Preferences.BUBBLE_STYLE_MODERN))
        assertEquals(6f, BubbleShapeSpec.large(Preferences.BUBBLE_STYLE_SQUARE))
        assertEquals(24f, BubbleShapeSpec.large(Preferences.BUBBLE_STYLE_PILL))
        assertEquals(4f, BubbleShapeSpec.small(Preferences.BUBBLE_STYLE_ROUNDED))
        assertEquals(4f, BubbleShapeSpec.small(Preferences.BUBBLE_STYLE_MODERN))
        assertEquals(2f, BubbleShapeSpec.small(Preferences.BUBBLE_STYLE_SQUARE))
        assertEquals(24f, BubbleShapeSpec.small(Preferences.BUBBLE_STYLE_PILL))
    }

    @Test fun unknown_style_falls_back_to_rounded() {
        for (unknown in listOf(-1, 4, 99)) {
            assertEquals(18f, BubbleShapeSpec.large(unknown))
            assertEquals(4f, BubbleShapeSpec.small(unknown))
        }
    }

    @Test fun only_has_no_small_corners() {
        for (style in styles) for (isMe in listOf(true, false)) {
            val l = BubbleShapeSpec.large(style)
            assertEquals(CornerRadii(l, l, l, l), BubbleShapeSpec.radii(style, BubblePosition.ONLY, isMe))
        }
    }

    @Test fun outgoing_groups_on_end_side() {
        val s = Preferences.BUBBLE_STYLE_ROUNDED
        assertEquals(CornerRadii(18f, 18f, 4f, 18f), BubbleShapeSpec.radii(s, BubblePosition.FIRST, true))
        assertEquals(CornerRadii(18f, 4f, 4f, 18f), BubbleShapeSpec.radii(s, BubblePosition.MIDDLE, true))
        assertEquals(CornerRadii(18f, 4f, 18f, 18f), BubbleShapeSpec.radii(s, BubblePosition.LAST, true))
    }

    @Test fun incoming_groups_on_start_side() {
        val s = Preferences.BUBBLE_STYLE_SQUARE
        assertEquals(CornerRadii(6f, 6f, 6f, 2f), BubbleShapeSpec.radii(s, BubblePosition.FIRST, false))
        assertEquals(CornerRadii(2f, 6f, 6f, 2f), BubbleShapeSpec.radii(s, BubblePosition.MIDDLE, false))
        assertEquals(CornerRadii(2f, 6f, 6f, 6f), BubbleShapeSpec.radii(s, BubblePosition.LAST, false))
    }

    @Test fun pill_stays_fully_round_when_grouped() {
        for (position in BubblePosition.values()) for (isMe in listOf(true, false)) {
            assertEquals(CornerRadii(24f, 24f, 24f, 24f),
                BubbleShapeSpec.radii(Preferences.BUBBLE_STYLE_PILL, position, isMe))
        }
    }

    @Test fun unknown_style_radii_match_rounded() {
        for (position in BubblePosition.values()) for (isMe in listOf(true, false)) {
            assertEquals(BubbleShapeSpec.radii(Preferences.BUBBLE_STYLE_ROUNDED, position, isMe),
                BubbleShapeSpec.radii(42, position, isMe))
        }
    }

}
