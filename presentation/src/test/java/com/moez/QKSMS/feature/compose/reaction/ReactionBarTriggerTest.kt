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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionBarTriggerTest {

    @Test fun showsOnlyForTheFirstSelection() {
        assertTrue(ReactionBarTrigger.shouldShow(0, 1, true, true, true))
    }

    @Test fun neverShowsWhenAlreadyInSelectionMode() {
        assertFalse(ReactionBarTrigger.shouldShow(1, 2, true, true, true))
        assertFalse(ReactionBarTrigger.shouldShow(2, 3, true, true, true))
    }

    @Test fun neverShowsWhenTheSelectionIsDeselected() {
        assertFalse(ReactionBarTrigger.shouldShow(1, 0, false, true, true))
        assertFalse(ReactionBarTrigger.shouldShow(0, 1, false, true, true))
    }

    @Test fun needsTheSettingAndAnEligibleMessage() {
        assertFalse(ReactionBarTrigger.shouldShow(0, 1, true, false, true))
        assertFalse(ReactionBarTrigger.shouldShow(0, 1, true, true, false))
    }

}
