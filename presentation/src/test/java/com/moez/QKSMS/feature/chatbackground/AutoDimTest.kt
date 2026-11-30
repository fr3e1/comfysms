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
package dev.octoshrimpy.quik.feature.chatbackground

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoDimTest {

    @Test fun extraPercentUnknownOrDarkIsZero() {
        assertEquals(0, AutoDim.extraPercent(-1f))
        assertEquals(0, AutoDim.extraPercent(Float.NaN))
        assertEquals(0, AutoDim.extraPercent(0f))
        assertEquals(0, AutoDim.extraPercent(0.45f))
    }

    @Test fun extraPercentScalesAndCaps() {
        assertEquals(10, AutoDim.extraPercent(0.55f))
        assertEquals(25, AutoDim.extraPercent(0.70f))
        assertEquals(40, AutoDim.extraPercent(0.85f))
        assertEquals(40, AutoDim.extraPercent(1f))
    }

    @Test fun totalIgnoresLumaWhenDisabled() {
        assertEquals(20, AutoDim.totalPercent(20, 0.9f, false))
        assertEquals(60, AutoDim.totalPercent(20, 0.85f, true))
    }

    @Test fun totalIsCappedAndManualIsClamped() {
        assertEquals(80, AutoDim.totalPercent(70, 1f, true))
        assertEquals(80, AutoDim.totalPercent(500, 0f, false))
        assertEquals(0, AutoDim.totalPercent(-5, 0f, true))
        assertEquals(15, AutoDim.totalPercent(0, 0.60f, true))
    }

    @Test fun overlayAlphaRounds() {
        assertEquals(0, AutoDim.overlayAlpha(0))
        assertEquals(255, AutoDim.overlayAlpha(100))
        assertEquals(204, AutoDim.overlayAlpha(80))
        assertEquals(128, AutoDim.overlayAlpha(50))
        assertEquals(0, AutoDim.overlayAlpha(-3))
        assertEquals(255, AutoDim.overlayAlpha(400))
    }
}
