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
package dev.octoshrimpy.quik.feature.compose

import dev.octoshrimpy.quik.common.bubble.BubbleColors
import dev.octoshrimpy.quik.feature.chatbackground.BubblePair
import dev.octoshrimpy.quik.util.Preferences

/**
 * Bubble fill selection. Matched colours (from the chat background, only when Match colours is on for the chat)
 * override the user's colours and the conversation colour; without them M1 behaviour is unchanged. Text on any
 * fill uses BubbleColors.textColor, which is always at least 4.5:1.
 */
object BubbleFills {

    fun outgoing(matched: BubblePair?, prefOutColor: Int, defaultBubbleColor: Int): Int =
        matched?.outgoing ?: BubbleColors.outgoing(prefOutColor, defaultBubbleColor)

    fun incoming(matched: BubblePair?, prefInColor: Int, conversationOverride: Int?, themeColor: Int): Int =
        matched?.incoming ?: BubbleColors.incoming(prefInColor, conversationOverride, themeColor)

    /** Outgoing text is left to the layout only for the automatic bubble colour with nothing matched. */
    fun forcesTextColor(matched: BubblePair?, prefOutColor: Int): Boolean =
        matched != null || prefOutColor != Preferences.COLOR_AUTO

}
