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
package dev.octoshrimpy.quik.common.bubble

import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.util.Preferences

object BubbleColors {

    fun incoming(prefInColor: Int, conversationOverride: Int?, themeColor: Int): Int =
        conversationOverride ?: if (prefInColor == Preferences.COLOR_AUTO) themeColor else prefInColor

    fun outgoing(prefOutColor: Int, defaultBubbleColor: Int): Int =
        if (prefOutColor == Preferences.COLOR_AUTO) defaultBubbleColor else prefOutColor

    /** Body text colour on a bubble fill; shared by the chat style preview and the message list. */
    fun textColor(fill: Int): Int = ContrastUtils.textColorFor(fill)

}
