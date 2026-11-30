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
package dev.octoshrimpy.quik.feature.compose

import dev.octoshrimpy.quik.feature.compose.MessageDecorations.AvatarSlot
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageDecorationsTest {

    private val minute = 60_000L

    private fun grouped(date: Long, prev: Long?, subChanged: Boolean = false, known: Boolean = false, revealed: Boolean = false) =
        MessageDecorations.showTimestamp(Preferences.TIMESTAMP_GROUPED, date, prev, subChanged, known, revealed)

    @Test fun alwaysShowsRegardlessOfInputs() {
        assertTrue(MessageDecorations.showTimestamp(Preferences.TIMESTAMP_ALWAYS, 1000, 1000, false, false, false))
    }

    @Test fun tapFollowsRevealed() {
        assertTrue(MessageDecorations.showTimestamp(Preferences.TIMESTAMP_TAP, 0, 0, false, false, true))
        assertFalse(MessageDecorations.showTimestamp(Preferences.TIMESTAMP_TAP, 100 * minute, null, true, true, false))
    }

    @Test fun groupedShowsAtThreshold() {
        assertTrue(grouped(10 * minute, 0))
        assertFalse(grouped(10 * minute - 1, 0))
        assertFalse(grouped(5 * minute, 0))
    }

    @Test fun groupedShowsForFirstMessage() {
        assertTrue(grouped(50 * minute, null))
    }

    @Test fun groupedShowsOnKnownSimChange() {
        assertTrue(grouped(11 * minute, 10 * minute, subChanged = true, known = true))
        assertFalse(grouped(11 * minute, 10 * minute, subChanged = true, known = false))
        assertFalse(grouped(11 * minute, 10 * minute, subChanged = false, known = true))
    }

    @Test fun groupedIgnoresReveal() {
        assertFalse(grouped(11 * minute, 10 * minute, revealed = true))
    }

    @Test fun unknownModeUsesGroupedRule() {
        assertTrue(MessageDecorations.showTimestamp(99, 20 * minute, 0, false, false, false))
        assertFalse(MessageDecorations.showTimestamp(99, minute, 0, false, false, true))
    }

    @Test fun tapModeTogglesFromTimestampVisibility() {
        // status already visible, timestamp hidden: the first tap must reveal the timestamp
        assertTrue(MessageDecorations.nextExpanded(Preferences.TIMESTAMP_TAP, timestampVisible = false, statusVisible = true))
        assertFalse(MessageDecorations.nextExpanded(Preferences.TIMESTAMP_TAP, timestampVisible = true, statusVisible = true))
        assertTrue(MessageDecorations.nextExpanded(Preferences.TIMESTAMP_TAP, timestampVisible = false, statusVisible = false))
    }

    @Test fun otherModesToggleFromStatusVisibility() {
        for (mode in listOf(Preferences.TIMESTAMP_GROUPED, Preferences.TIMESTAMP_ALWAYS, 99)) {
            assertTrue(MessageDecorations.nextExpanded(mode, timestampVisible = true, statusVisible = false))
            assertFalse(MessageDecorations.nextExpanded(mode, timestampVisible = false, statusVisible = true))
        }
    }

    @Test fun avatarSlots() {
        assertEquals(AvatarSlot.GONE, MessageDecorations.avatarSlot(true, true, false))
        assertEquals(AvatarSlot.GONE, MessageDecorations.avatarSlot(true, true, true))
        assertEquals(AvatarSlot.GONE, MessageDecorations.avatarSlot(false, false, false))
        assertEquals(AvatarSlot.GONE, MessageDecorations.avatarSlot(false, false, true))
        assertEquals(AvatarSlot.INVISIBLE, MessageDecorations.avatarSlot(true, false, true))
        assertEquals(AvatarSlot.VISIBLE, MessageDecorations.avatarSlot(true, false, false))
    }

}
