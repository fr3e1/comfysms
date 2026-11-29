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

import kotlin.math.min

object Motion {

    const val DURATION_SHORT = 150L     // icon morphs, preview crossfades, tap-reveal
    const val DURATION_MEDIUM = 220L    // bubble send/receive, list appear
    const val DURATION_LONG = 300L      // screen transitions
    const val MAX_DURATION = 300L
    const val STAGGER_STEP = 20L
    const val STAGGER_MAX_ITEMS = 8
    const val SEND_TRANSLATE_DP = 16f
    const val SEND_START_SCALE = 0.92f
    const val RECEIVE_TRANSLATE_DP = 12f
    const val LIST_TRANSLATE_DP = 8f
    const val SCREEN_SLIDE_DP = 30f
    const val MORPH_START_SCALE = 0.8f

    /** Animations run only if the user allows them and the system animator scale is not 0. */
    fun enabled(animatorDurationScale: Float, userPref: Boolean): Boolean =
        userPref && animatorDurationScale > 0f

    fun duration(base: Long, enabled: Boolean): Long =
        if (!enabled) 0L else min(base, MAX_DURATION)

    fun staggerDelay(index: Int, enabled: Boolean): Long =
        if (!enabled || index !in 0 until STAGGER_MAX_ITEMS) 0L else index * STAGGER_STEP

}
