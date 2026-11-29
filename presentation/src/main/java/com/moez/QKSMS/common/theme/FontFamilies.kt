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

object FontFamilies {

    /** null = use bundled-provider Lato (FontProvider); else the system family name. */
    fun systemFamilyName(fontFamily: Int): String? = when (fontFamily) {
        Preferences.FONT_SYSTEM -> "sans-serif"
        Preferences.FONT_SERIF -> "serif"
        Preferences.FONT_MONO -> "monospace"
        Preferences.FONT_CONDENSED -> "sans-serif-condensed"
        else -> null
    }
}
