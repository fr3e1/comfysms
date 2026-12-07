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

import dev.octoshrimpy.quik.feature.compose.reaction.ReactionFeedback.Kind
import dev.octoshrimpy.quik.reaction.ReactionOutcome
import dev.octoshrimpy.quik.reaction.ReactionOutcome.Reason
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionFeedbackTest {

    @Test fun delayedSendOffersUndo() {
        assertEquals(Kind.UNDO_ADD, ReactionFeedback.of(ReactionOutcome.Sent(false, 3000)))
        assertEquals(Kind.UNDO_REMOVAL, ReactionFeedback.of(ReactionOutcome.Sent(true, 5000)))
    }

    @Test fun immediateSendIsSilent() {
        assertEquals(Kind.NONE, ReactionFeedback.of(ReactionOutcome.Sent(false, 0)))
        assertEquals(Kind.NONE, ReactionFeedback.of(ReactionOutcome.Sent(true, 0)))
    }

    @Test fun cancelIsSilentAndTooLateToasts() {
        assertEquals(Kind.NONE, ReactionFeedback.of(ReactionOutcome.Cancelled))
        assertEquals(Kind.TOAST_TOO_LATE, ReactionFeedback.of(ReactionOutcome.TooLate))
    }

    @Test fun refusals() {
        assertEquals(Kind.TOAST_GROUP_OFF, ReactionFeedback.of(ReactionOutcome.Refused(Reason.GROUP_SENDING_OFF)))
        assertEquals(Kind.TOAST_FAILED, ReactionFeedback.of(ReactionOutcome.Refused(Reason.NOT_ELIGIBLE)))
        assertEquals(Kind.TOAST_FAILED, ReactionFeedback.of(ReactionOutcome.Refused(Reason.NO_RECIPIENTS)))
        assertEquals(Kind.TOAST_FAILED, ReactionFeedback.of(ReactionOutcome.Refused(Reason.SEND_FAILED)))
        assertEquals(Kind.NONE, ReactionFeedback.of(ReactionOutcome.Refused(Reason.DISABLED)))
    }

}
