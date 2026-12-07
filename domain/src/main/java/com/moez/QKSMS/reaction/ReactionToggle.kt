/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.reaction

data class OwnReaction(
    val emoji: String,             // live own emoji, or (pendingRemoval) the emoji being removed
    val reactionMessageId: Long,   // the hidden reaction message R that set this state
    val pendingUntilMs: Long,      // R.date if R.isSending() && R.date > now, else 0
    val pendingRemoval: Boolean,   // R is a pending removal (no live own row; a shadow owned by R exists)
    val restoresTo: String?,       // emoji of the shadow owned by R (what cancel/fail restores), or null
)

object ReactionToggle {
    sealed class Step {
        data class Send(val emoji: String, val isRemoval: Boolean) : Step()
        data class CancelPending(val reactionMessageId: Long) : Step()
    }

    fun isPending(own: OwnReaction?, nowMs: Long): Boolean = own != null && own.pendingUntilMs > nowMs

    fun decide(own: OwnReaction?, tapped: String, nowMs: Long): List<Step> {
        val pending = isPending(own, nowMs)
        if (own == null || (own.pendingRemoval && !pending)) return listOf(Step.Send(tapped, false))
        val same = ReactionText.sameEmoji(tapped, own.emoji)
        if (!own.pendingRemoval) {
            if (!pending) {
                return if (same) listOf(Step.Send(own.emoji, true)) else listOf(Step.Send(tapped, false))
            }
            val back = own.restoresTo
            return if (same || (back != null && ReactionText.sameEmoji(tapped, back))) {
                listOf(Step.CancelPending(own.reactionMessageId))
            } else {
                listOf(Step.CancelPending(own.reactionMessageId), Step.Send(tapped, false))
            }
        }
        // pendingRemoval && pending
        return if (same) listOf(Step.CancelPending(own.reactionMessageId))
        else listOf(Step.CancelPending(own.reactionMessageId), Step.Send(tapped, false))
    }
}
