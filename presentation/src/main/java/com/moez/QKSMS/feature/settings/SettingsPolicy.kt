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
package dev.octoshrimpy.quik.feature.settings

import dev.octoshrimpy.quik.common.theme.ThemeResolver
import dev.octoshrimpy.quik.util.Preferences

/** Pure decisions behind the settings screen, kept free of Android classes so they can be unit tested. */
object SettingsPolicy {

    /** The theme source row only makes sense where dynamic colour exists (API 31+). */
    fun themeSourceRowVisible(sdkInt: Int): Boolean = ThemeResolver.dynamicAvailable(sdkInt)

    /** The hidden logging toggle (long press on About) is available in debug builds only. */
    fun loggingToggleEnabled(isDebug: Boolean): Boolean = isDebug

    /** A source that cannot be honoured (dynamic below API 31) is stored as custom. */
    fun sanitizeThemeSource(source: Int, sdkInt: Int): Int =
        if (source == Preferences.THEME_SOURCE_DYNAMIC && !ThemeResolver.dynamicAvailable(sdkInt)) {
            Preferences.THEME_SOURCE_CUSTOM
        } else {
            source
        }

    /** Label for an option id; a missing or unknown id shows the first (default) label. */
    fun optionLabel(labels: List<String>, id: Int): String = labels.getOrNull(id) ?: labels.firstOrNull().orEmpty()

    /** Summary of the backup location row: the chosen folder's name, else the "Set folder" prompt. */
    fun backupLocationSummary(folderName: String?, fallback: String): String =
        folderName?.takeIf { it.isNotBlank() } ?: fallback
}
