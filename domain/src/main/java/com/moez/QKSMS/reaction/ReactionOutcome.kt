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

sealed class ReactionOutcome {
    data class Sent(val isRemoval: Boolean, val delayMs: Int) : ReactionOutcome()
    object Cancelled : ReactionOutcome()          // a pending reaction or removal was withdrawn; nothing sent
    object TooLate : ReactionOutcome()            // the pending message was already handed to the send path
    data class Refused(val reason: Reason) : ReactionOutcome()
    enum class Reason { DISABLED, NOT_ELIGIBLE, NO_RECIPIENTS, GROUP_SENDING_OFF, SEND_FAILED }
}
