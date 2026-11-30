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
package dev.octoshrimpy.quik.common.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {

    @Test
    fun constantsMatchContract() {
        assertEquals(150L, Motion.DURATION_SHORT)
        assertEquals(220L, Motion.DURATION_MEDIUM)
        assertEquals(300L, Motion.DURATION_LONG)
        assertEquals(300L, Motion.MAX_DURATION)
        assertEquals(20L, Motion.STAGGER_STEP)
        assertEquals(8, Motion.STAGGER_MAX_ITEMS)
        assertEquals(16f, Motion.SEND_TRANSLATE_DP, 0f)
        assertEquals(0.92f, Motion.SEND_START_SCALE, 0f)
        assertEquals(12f, Motion.RECEIVE_TRANSLATE_DP, 0f)
        assertEquals(8f, Motion.LIST_TRANSLATE_DP, 0f)
        assertEquals(30f, Motion.SCREEN_SLIDE_DP, 0f)
        assertEquals(0.8f, Motion.MORPH_START_SCALE, 0f)
    }

    @Test
    fun noDurationConstantExceedsMax() {
        listOf(Motion.DURATION_SHORT, Motion.DURATION_MEDIUM, Motion.DURATION_LONG)
            .forEach { assertTrue(it <= Motion.MAX_DURATION) }
    }

    @Test
    fun enabledHonoursSystemAnimatorScale() {
        assertTrue(Motion.enabled(1f, true))
        assertTrue(Motion.enabled(0.5f, true))
        assertTrue(Motion.enabled(10f, true))
        assertFalse(Motion.enabled(0f, true))
        assertFalse(Motion.enabled(-1f, true))
    }

    @Test
    fun enabledHonoursUserPreference() {
        assertFalse(Motion.enabled(1f, false))
        assertFalse(Motion.enabled(0f, false))
    }

    @Test
    fun durationIsZeroWhenDisabled() {
        assertEquals(0L, Motion.duration(Motion.DURATION_MEDIUM, false))
        assertEquals(0L, Motion.duration(0L, false))
    }

    @Test
    fun durationIsCappedAtMax() {
        assertEquals(220L, Motion.duration(220L, true))
        assertEquals(300L, Motion.duration(300L, true))
        assertEquals(300L, Motion.duration(5000L, true))
        assertEquals(0L, Motion.duration(0L, true))
    }

    @Test
    fun staggerDelayIsIndexTimesStepWithinRange() {
        assertEquals(0L, Motion.staggerDelay(0, true))
        assertEquals(20L, Motion.staggerDelay(1, true))
        assertEquals(140L, Motion.staggerDelay(7, true))
    }

    @Test
    fun staggerDelayIsZeroOutOfRangeOrDisabled() {
        assertEquals(0L, Motion.staggerDelay(8, true))
        assertEquals(0L, Motion.staggerDelay(100, true))
        assertEquals(0L, Motion.staggerDelay(-1, true))
        assertEquals(0L, Motion.staggerDelay(3, false))
    }

}
