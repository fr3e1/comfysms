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

import dev.octoshrimpy.quik.util.Preferences
import java.util.concurrent.TimeUnit

object MessageDecorations {

    enum class AvatarSlot { VISIBLE, INVISIBLE, GONE }

    /**
     * ALWAYS -> true; TAP -> revealed; GROUPED/unknown -> upstream rule: the gap to the previous message is at
     * least [BubbleUtils.TIMESTAMP_THRESHOLD] minutes, or the SIM changed and the subscription is known.
     */
    fun showTimestamp(
        mode: Int,
        dateMillis: Long,
        previousDateMillis: Long?,
        subIdChanged: Boolean,
        subscriptionKnown: Boolean,
        revealed: Boolean
    ): Boolean = when (mode) {
        Preferences.TIMESTAMP_ALWAYS -> true
        Preferences.TIMESTAMP_TAP -> revealed
        else ->
            TimeUnit.MILLISECONDS.toMinutes(dateMillis - (previousDateMillis ?: 0)) >= BubbleUtils.TIMESTAMP_THRESHOLD ||
                    (subIdChanged && subscriptionKnown)
    }

    /**
     * New "expanded" value after a tap on a bubble. TAP mode toggles from the timestamp's own visibility (so the
     * first tap reveals it even when the status line is already showing); other modes toggle the status line.
     */
    fun nextExpanded(mode: Int, timestampVisible: Boolean, statusVisible: Boolean): Boolean =
        if (mode == Preferences.TIMESTAMP_TAP) !timestampVisible else !statusVisible

    /** isOutgoing -> GONE; !avatarsInChat -> GONE; canGroupWithNext -> INVISIBLE; else VISIBLE. */
    fun avatarSlot(avatarsInChat: Boolean, isOutgoing: Boolean, canGroupWithNext: Boolean): AvatarSlot = when {
        isOutgoing -> AvatarSlot.GONE
        !avatarsInChat -> AvatarSlot.GONE
        canGroupWithNext -> AvatarSlot.INVISIBLE
        else -> AvatarSlot.VISIBLE
    }

}
