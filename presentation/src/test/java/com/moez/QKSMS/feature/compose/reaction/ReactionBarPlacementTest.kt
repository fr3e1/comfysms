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
package dev.octoshrimpy.quik.feature.compose.reaction

import dev.octoshrimpy.quik.feature.compose.reaction.ReactionBarPlacement.Placement
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionBarPlacementTest {

    @Test fun goesAboveWhenThereIsRoom() {
        assertEquals(Placement(true, 442), ReactionBarPlacement.place(500, 600, 50, 100, 1800, 8))
    }

    @Test fun exactlyAtMinTopStillGoesAbove() {
        assertEquals(Placement(true, 100), ReactionBarPlacement.place(158, 300, 50, 100, 1800, 8))
    }

    @Test fun goesBelowWhenAboveDoesNotFit() {
        assertEquals(Placement(false, 308), ReactionBarPlacement.place(120, 300, 50, 100, 1800, 8))
    }

    @Test fun belowMayTouchMaxBottom() {
        assertEquals(Placement(false, 1750), ReactionBarPlacement.place(120, 1742, 50, 100, 1800, 8))
    }

    @Test fun tallAnchorIsClampedAbove() {
        assertEquals(Placement(true, 100), ReactionBarPlacement.place(120, 1790, 50, 100, 1800, 8))
    }

    @Test fun tooSmallAreaPinsToMinTop() {
        assertEquals(Placement(true, 100), ReactionBarPlacement.place(10, 100, 50, 100, 120, 8))
    }

    @Test fun xCentersOnTheAnchor() {
        assertEquals(400, ReactionBarPlacement.x(500, 200, 1080, 8))
    }

    @Test fun xIsClampedToBothMargins() {
        assertEquals(8, ReactionBarPlacement.x(20, 200, 1080, 8))
        assertEquals(872, ReactionBarPlacement.x(1070, 200, 1080, 8))
    }

    @Test fun xWiderThanWindowPinsToMargin() {
        assertEquals(8, ReactionBarPlacement.x(500, 2000, 1080, 8))
    }

}
