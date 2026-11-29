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

import android.content.Context
import android.util.TypedValue
import com.google.android.material.color.DynamicColors
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DynamicColorSource @Inject constructor(private val context: Context) {

    /** System dynamic primary colour for the current night mode; null below API 31 or if unavailable. */
    fun primary(): Int? {
        if (!DynamicColors.isDynamicColorAvailable()) return null
        val themed = DynamicColors.wrapContextIfAvailable(context)
        val value = TypedValue()
        if (!themed.theme.resolveAttribute(dev.octoshrimpy.quik.R.attr.colorPrimary, value, true)) return null
        return when {
            value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT -> value.data
            value.resourceId != 0 -> themed.getColor(value.resourceId)
            else -> null
        }
    }
}
