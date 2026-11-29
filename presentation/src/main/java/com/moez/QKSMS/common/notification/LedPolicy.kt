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
package dev.octoshrimpy.quik.common.notification

import dev.octoshrimpy.quik.util.Preferences

data class LedSpec(val argb: Int, val onMs: Int = 500, val offMs: Int = 2000)

object LedPolicy {
    /** Selectable LED colours, in the order of the `comfy_led_color_names` string array (index 0 = Off). */
    val PALETTE: List<Int> = listOf(
        Preferences.LED_OFF,
        Preferences.LED_DEFAULT,
        0xFFF44336.toInt(),
        0xFFFF9800.toInt(),
        0xFFFFEB3B.toInt(),
        0xFF4CAF50.toInt(),
        0xFF00BCD4.toInt(),
        0xFF2196F3.toInt(),
        0xFF9C27B0.toInt()
    )

    fun spec(ledColor: Int): LedSpec? = if (ledColor == Preferences.LED_OFF) null else LedSpec(ledColor)

    /** Index into [PALETTE] for a stored colour; a colour outside the palette selects nothing (-1). */
    fun paletteIndex(ledColor: Int): Int = PALETTE.indexOf(ledColor)

    /** Colour for a palette index, or null if out of range. */
    fun colorAt(index: Int): Int? = PALETTE.getOrNull(index)
}
