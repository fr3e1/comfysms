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

class MotionPolicyTest {

    @Test
    fun readsScaleAndPreferenceOnEveryCall() {
        var scale = 1f
        var pref = true
        val policy = MotionPolicy.forTest({ scale }, { pref })
        assertTrue(policy.enabled())
        assertEquals(220L, policy.duration(Motion.DURATION_MEDIUM))
        assertEquals(40L, policy.staggerDelay(2))

        scale = 0f   // system "remove animations"
        assertFalse(policy.enabled())
        assertEquals(0L, policy.duration(Motion.DURATION_MEDIUM))
        assertEquals(0L, policy.staggerDelay(2))

        scale = 1f
        pref = false  // in-app switch
        assertFalse(policy.enabled())
        assertEquals(0L, policy.duration(Motion.DURATION_LONG))
        assertEquals(0L, policy.staggerDelay(2))
    }

    @Test
    fun durationIsCappedWhenEnabled() {
        val policy = MotionPolicy.forTest({ 1f }, { true })
        assertEquals(Motion.MAX_DURATION, policy.duration(10_000L))
    }

}
