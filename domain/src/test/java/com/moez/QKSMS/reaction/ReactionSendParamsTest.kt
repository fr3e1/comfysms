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

import dev.octoshrimpy.quik.reaction.ReactionOutcome.Reason
import dev.octoshrimpy.quik.reaction.ReactionSendParams.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionSendParamsTest {
    private val one = listOf("+1555")
    private val two = listOf("+1555", "+1666")

    @Test fun noRecipients() =
        assertEquals(Result.Refused(Reason.NO_RECIPIENTS), ReactionSendParams.resolve(1, 1, listOf(1, 2), emptyList(), true))

    @Test fun groupOffRefused() =
        assertEquals(Result.Refused(Reason.GROUP_SENDING_OFF), ReactionSendParams.resolve(null, -1, emptyList(), two, false))

    @Test fun groupOn() =
        assertEquals(Result.Ok(-1, two, true), ReactionSendParams.resolve(null, -1, emptyList(), two, true))

    @Test fun oneRecipientIgnoresGroupSetting() =
        assertEquals(Result.Ok(-1, one, false), ReactionSendParams.resolve(null, -1, emptyList(), one, false))

    @Test fun singleSimIsMinusOne() =
        assertEquals(Result.Ok(-1, one, false), ReactionSendParams.resolve(3, 3, listOf(3), one, true))

    @Test fun stateSimWins() =
        assertEquals(Result.Ok(4, one, false), ReactionSendParams.resolve(4, 3, listOf(3, 4), one, true))

    @Test fun threadSimWhenStateMissing() =
        assertEquals(Result.Ok(3, one, false), ReactionSendParams.resolve(null, 3, listOf(3, 4), one, true))

    @Test fun threadSimWhenStateNotActive() =
        assertEquals(Result.Ok(3, one, false), ReactionSendParams.resolve(9, 3, listOf(3, 4), one, true))

    @Test fun firstActiveWhenNeither() =
        assertEquals(Result.Ok(3, one, false), ReactionSendParams.resolve(null, -1, listOf(3, 4), one, true))
}
