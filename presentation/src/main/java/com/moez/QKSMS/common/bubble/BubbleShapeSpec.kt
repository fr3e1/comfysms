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

import dev.octoshrimpy.quik.util.Preferences

enum class BubblePosition { ONLY, FIRST, MIDDLE, LAST }

/** Corner radii in dp. */
data class CornerRadii(val topStart: Float, val topEnd: Float, val bottomEnd: Float, val bottomStart: Float)

object BubbleShapeSpec {

    fun position(canGroupWithPrevious: Boolean, canGroupWithNext: Boolean): BubblePosition = when {
        !canGroupWithPrevious && !canGroupWithNext -> BubblePosition.ONLY
        !canGroupWithPrevious -> BubblePosition.FIRST
        canGroupWithNext -> BubblePosition.MIDDLE
        else -> BubblePosition.LAST
    }

    fun large(style: Int): Float = when (style) {
        Preferences.BUBBLE_STYLE_MODERN -> 20f
        Preferences.BUBBLE_STYLE_SQUARE -> 6f
        Preferences.BUBBLE_STYLE_PILL -> 24f
        else -> 18f
    }

    fun small(style: Int): Float = when (style) {
        Preferences.BUBBLE_STYLE_SQUARE -> 2f
        Preferences.BUBBLE_STYLE_PILL -> 24f
        else -> 4f
    }

    fun radii(style: Int, position: BubblePosition, isMe: Boolean): CornerRadii {
        val large = large(style)
        val small = small(style)

        val groupedTop = position == BubblePosition.MIDDLE || position == BubblePosition.LAST
        val groupedBottom = position == BubblePosition.FIRST || position == BubblePosition.MIDDLE

        val top = if (groupedTop) small else large
        val bottom = if (groupedBottom) small else large

        return if (isMe) {
            CornerRadii(topStart = large, topEnd = top, bottomEnd = bottom, bottomStart = large)
        } else {
            CornerRadii(topStart = top, topEnd = large, bottomEnd = large, bottomStart = bottom)
        }
    }

}
