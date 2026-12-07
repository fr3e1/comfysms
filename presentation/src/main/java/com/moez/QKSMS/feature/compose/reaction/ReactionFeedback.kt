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
package dev.octoshrimpy.quik.feature.compose.reaction

import dev.octoshrimpy.quik.reaction.ReactionOutcome

/** What the user is told about a reaction outcome. */
object ReactionFeedback {

    enum class Kind { NONE, UNDO_ADD, UNDO_REMOVAL, TOAST_GROUP_OFF, TOAST_FAILED, TOAST_TOO_LATE }

    fun of(outcome: ReactionOutcome): Kind = when (outcome) {
        is ReactionOutcome.Sent -> when {
            outcome.delayMs <= 0 -> Kind.NONE
            outcome.isRemoval -> Kind.UNDO_REMOVAL
            else -> Kind.UNDO_ADD
        }
        ReactionOutcome.Cancelled -> Kind.NONE
        ReactionOutcome.TooLate -> Kind.TOAST_TOO_LATE
        is ReactionOutcome.Refused -> when (outcome.reason) {
            ReactionOutcome.Reason.GROUP_SENDING_OFF -> Kind.TOAST_GROUP_OFF
            ReactionOutcome.Reason.NOT_ELIGIBLE,
            ReactionOutcome.Reason.NO_RECIPIENTS,
            ReactionOutcome.Reason.SEND_FAILED -> Kind.TOAST_FAILED
            ReactionOutcome.Reason.DISABLED -> Kind.NONE
        }
    }

}
