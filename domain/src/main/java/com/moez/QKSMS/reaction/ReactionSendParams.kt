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

object ReactionSendParams {
    sealed class Result {
        data class Ok(val subId: Int, val addresses: List<String>, val asGroup: Boolean) : Result()
        data class Refused(val reason: ReactionOutcome.Reason) : Result()
    }

    fun resolve(
        stateSubId: Int?,
        threadLastSubId: Int,
        activeSubIds: List<Int>,
        recipients: List<String>,
        groupSettingOn: Boolean,
    ): Result {
        if (recipients.isEmpty()) return Result.Refused(ReactionOutcome.Reason.NO_RECIPIENTS)
        if (recipients.size > 1 && !groupSettingOn) return Result.Refused(ReactionOutcome.Reason.GROUP_SENDING_OFF)
        val subId = when {
            activeSubIds.size <= 1 -> -1
            stateSubId != null && stateSubId in activeSubIds -> stateSubId
            threadLastSubId in activeSubIds -> threadLastSubId
            else -> activeSubIds[0]
        }
        return Result.Ok(subId, recipients, recipients.size > 1)
    }
}
