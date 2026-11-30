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
package dev.octoshrimpy.quik.feature.chatbackground

import dev.octoshrimpy.quik.repository.SyncRepository.SyncProgress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBackgroundSweepTriggerTest {

    private val running = SyncProgress.Running(10, 5, false)
    private val emojis = SyncProgress.ParsingEmojis(0, 0, true)

    @Test fun finishingASyncTriggers() {
        assertTrue(ChatBackgroundSweepTrigger.isCompletion(running, SyncProgress.Idle))
        assertTrue(ChatBackgroundSweepTrigger.isCompletion(emojis, SyncProgress.Idle))
    }

    @Test fun idleToIdleAndStartingDoNotTrigger() {
        assertFalse(ChatBackgroundSweepTrigger.isCompletion(SyncProgress.Idle, SyncProgress.Idle))
        assertFalse(ChatBackgroundSweepTrigger.isCompletion(SyncProgress.Idle, running))
        assertFalse(ChatBackgroundSweepTrigger.isCompletion(running, emojis))
        assertFalse(ChatBackgroundSweepTrigger.isCompletion(running, running))
    }
}
