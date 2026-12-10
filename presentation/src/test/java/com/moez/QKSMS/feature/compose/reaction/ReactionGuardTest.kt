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
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionGuardTest {

    @Test fun passesTheOutcomeThrough() {
        assertEquals(ReactionOutcome.Cancelled, ReactionGuard.run { ReactionOutcome.Cancelled })
    }

    @Test fun aThrowBecomesSendFailed() {
        assertEquals(
            ReactionOutcome.Refused(ReactionOutcome.Reason.SEND_FAILED),
            ReactionGuard.run { throw NullPointerException() }
        )
    }

}
