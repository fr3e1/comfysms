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

/** Pure helpers for choosing the Material You accent from the platform palette. */
object DynamicPalette {

    // AppCompatDelegate.MODE_NIGHT_NO / MODE_NIGHT_YES
    private const val MODE_NIGHT_NO = 1
    private const val MODE_NIGHT_YES = 2

    /** The app's night mode wins (forced yes/no); anything else follows the system. */
    fun isNight(appNightMode: Int, systemNight: Boolean): Boolean = when (appNightMode) {
        MODE_NIGHT_YES -> true
        MODE_NIGHT_NO -> false
        else -> systemNight
    }

    /** Light uses system_accent1_600, dark uses system_accent1_200. */
    fun primary(isNight: Boolean, accent200: Int, accent600: Int): Int = if (isNight) accent200 else accent600
}
