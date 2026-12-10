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

import dev.octoshrimpy.quik.reaction.ReactionToggle.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionToggleTest {
    private val now = 1_000L
    private val up = "👍"
    private val down = "👎"
    private val heart = "❤\ufe0f"
    private val heartPlain = "❤"

    private fun own(
        emoji: String = up, pendingUntil: Long = 0, removal: Boolean = false, restores: String? = null,
    ) = OwnReaction(emoji, 77, pendingUntil, removal, restores)

    private fun decide(o: OwnReaction?, tapped: String) = ReactionToggle.decide(o, tapped, now)

    @Test fun row1NoOwn() = assertEquals(listOf(Step.Send(up, false)), decide(null, up))
    @Test fun row1PendingRemovalExpired() =
        assertEquals(listOf(Step.Send(down, false)), decide(own(removal = true, pendingUntil = now), down))
    @Test fun row2SameRemoves() = assertEquals(listOf(Step.Send(up, true)), decide(own(), up))
    @Test fun row2SameEmojiVariant() =
        assertEquals(listOf(Step.Send(heart, true)), decide(own(emoji = heart), heartPlain))
    @Test fun row3Different() = assertEquals(listOf(Step.Send(down, false)), decide(own(), down))
    @Test fun row4PendingSame() = assertEquals(listOf(Step.CancelPending(77)), decide(own(pendingUntil = now + 1), up))
    @Test fun row5BackToPrevious() =
        assertEquals(listOf(Step.CancelPending(77)), decide(own(pendingUntil = now + 1, restores = heart), heartPlain))
    @Test fun row6Otherwise() =
        assertEquals(
            listOf(Step.CancelPending(77), Step.Send(down, false)),
            decide(own(pendingUntil = now + 1, restores = heart), down)
        )
    @Test fun row6NoRestore() =
        assertEquals(
            listOf(Step.CancelPending(77), Step.Send(down, false)),
            decide(own(pendingUntil = now + 1), down)
        )
    @Test fun row7UndoRemoval() =
        assertEquals(listOf(Step.CancelPending(77)), decide(own(emoji = heart, pendingUntil = now + 1, removal = true), heartPlain))
    @Test fun row8DifferentWhileRemovalPending() =
        assertEquals(
            listOf(Step.CancelPending(77), Step.Send(down, false)),
            decide(own(pendingUntil = now + 1, removal = true), down)
        )

    @Test fun isPendingBoundary() {
        assertFalse(ReactionToggle.isPending(null, now))
        assertFalse(ReactionToggle.isPending(own(pendingUntil = now), now))
        assertTrue(ReactionToggle.isPending(own(pendingUntil = now + 1), now))
    }
}
