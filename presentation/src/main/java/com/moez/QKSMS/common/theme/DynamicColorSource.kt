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
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DynamicColorSource @Inject constructor(private val context: Context) {

    private data class Key(val isNight: Boolean, val configHash: Int)

    private var cacheKey: Key? = null
    private var cacheValue: Int? = null

    /**
     * System dynamic primary colour for the app's night mode: system_accent1_600 (light) or system_accent1_200 (dark).
     * null below API 31 or if the platform palette is unavailable. Cached per night mode and configuration.
     */
    @Synchronized
    fun primary(): Int? {
        if (!ThemeResolver.dynamicAvailable(Build.VERSION.SDK_INT)) return null
        val config = context.resources.configuration
        val systemNight = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val isNight = DynamicPalette.isNight(AppCompatDelegate.getDefaultNightMode(), systemNight)
        val key = Key(isNight, config.hashCode())
        if (key == cacheKey) return cacheValue
        val value = try {
            DynamicPalette.primary(isNight,
                    context.getColor(android.R.color.system_accent1_200),
                    context.getColor(android.R.color.system_accent1_600))
        } catch (e: Resources.NotFoundException) {
            null
        }
        cacheKey = key
        cacheValue = value
        return value
    }
}
