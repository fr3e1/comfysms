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
package dev.octoshrimpy.quik.common

import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class QkChangeHandlerTest {

    @Test
    fun durationIsLongWhenEnabledAndZeroWhenDisabled() {
        assertEquals(Motion.DURATION_LONG, QkChangeHandler.durationFor(true))
        assertEquals(0L, QkChangeHandler.durationFor(false))
    }

    @Test
    fun durationFollowsMotionPolicyForReducedMotion() {
        val systemOff = MotionPolicy.forTest({ 0f }, { true })
        val userOff = MotionPolicy.forTest({ 1f }, { false })
        val on = MotionPolicy.forTest({ 1f }, { true })
        assertEquals(0L, QkChangeHandler.durationFor(systemOff.enabled()))
        assertEquals(0L, QkChangeHandler.durationFor(userOff.enabled()))
        assertEquals(300L, QkChangeHandler.durationFor(on.enabled()))
    }

    @Test
    fun bundleKeyMatchesContract() {
        assertEquals("comfy.animationsEnabled", QkChangeHandler.KEY_ANIMATIONS_ENABLED)
    }
}
