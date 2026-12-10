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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionPolicyTest {
    private val now = 1_000_000L
    private val ok = ReactionCandidate(
        threadId = 5, isSms = true, isMms = false, mmsMessageType = 0, text = "hello", isMe = false,
        isFailed = false, isSending = false, dateMs = now - 10, isEmojiReaction = false,
    )

    private fun can(c: ReactionCandidate, enabled: Boolean = true) = ReactionPolicy.canReact(enabled, c, now)

    @Test fun passes() = assertTrue(can(ok))
    @Test fun disabled() = assertFalse(can(ok, enabled = false))
    @Test fun noThread() = assertFalse(can(ok.copy(threadId = 0)))
    @Test fun neitherSmsNorMms() = assertFalse(can(ok.copy(isSms = false)))
    @Test fun undownloadedMms() = assertFalse(can(ok.copy(isSms = false, isMms = true, mmsMessageType = 130)))
    @Test fun downloadedMms() = assertTrue(can(ok.copy(isSms = false, isMms = true, mmsMessageType = 132)))
    @Test fun hidden() = assertFalse(can(ok.copy(isEmojiReaction = true)))
    @Test fun failed() = assertFalse(can(ok.copy(isFailed = true)))
    @Test fun sending() = assertFalse(can(ok.copy(isSending = true)))
    @Test fun ownFutureDate() = assertFalse(can(ok.copy(isMe = true, dateMs = now + 1)))
    @Test fun ownPastDate() = assertTrue(can(ok.copy(isMe = true, dateMs = now)))
    @Test fun incomingFutureDateAllowed() = assertTrue(can(ok.copy(dateMs = now + 5_000)))
    @Test fun reactionLooking() =
        assertFalse(can(ok.copy(text = ReactionText.build("👍", "hi")!!)))
    @Test fun textless() = assertFalse(can(ok.copy(text = " \u200b")))
}
