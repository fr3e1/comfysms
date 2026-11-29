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

import android.content.Context
import android.provider.Settings
import dev.octoshrimpy.quik.util.Preferences
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MotionPolicy private constructor(
    private val animatorScale: () -> Float,
    private val animationsPref: () -> Boolean
) {

    @Inject constructor(context: Context, prefs: Preferences) : this(
        { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) },
        { prefs.animations.get() }
    )

    companion object {
        /** Framework-free seam for unit tests. */
        internal fun forTest(animatorScale: () -> Float, animationsPref: () -> Boolean) =
            MotionPolicy(animatorScale, animationsPref)
    }

    /** Reads Settings.Global.ANIMATOR_DURATION_SCALE (default 1f) on every call, and prefs.animations. */
    fun enabled(): Boolean = Motion.enabled(animatorScale(), animationsPref())

    fun duration(base: Long): Long = Motion.duration(base, enabled())

    fun staggerDelay(index: Int): Long = Motion.staggerDelay(index, enabled())

}
