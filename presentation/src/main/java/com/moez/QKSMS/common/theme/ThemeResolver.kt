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
package dev.octoshrimpy.quik.common.theme

import dev.octoshrimpy.quik.util.Preferences

/** Pure theme decisions, kept free of Android classes so they can be unit tested on the JVM. */
object ThemeResolver {

    const val DYNAMIC_MIN_SDK = 31

    fun dynamicAvailable(sdkInt: Int): Boolean = sdkInt >= DYNAMIC_MIN_SDK

    /** conversationOverride wins; else dynamicPrimary when source DYNAMIC && available && non-null; else customAccent. */
    fun accent(
        themeSource: Int,
        sdkInt: Int,
        dynamicPrimary: Int?,
        customAccent: Int,
        conversationOverride: Int?
    ): Int = when {
        conversationOverride != null -> conversationOverride
        themeSource == Preferences.THEME_SOURCE_DYNAMIC && dynamicAvailable(sdkInt) && dynamicPrimary != null -> dynamicPrimary
        else -> customAccent
    }

    /** true when AMOLED black applies: isNight && blackPref. */
    fun useBlack(isNight: Boolean, blackPref: Boolean): Boolean = isNight && blackPref

    fun surfaceColor(isNight: Boolean, blackPref: Boolean, defaultSurface: Int): Int =
        if (useBlack(isNight, blackPref)) 0xFF000000.toInt() else defaultSurface
}
