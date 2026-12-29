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
package dev.octoshrimpy.quik.mms

import org.junit.Assert.assertEquals
import org.junit.Test

class PushLookupTest {
    private val now = 1_000_000_000_000L
    private val seconds = now / 1000
    private fun decide(vararg rows: PushLookup.Row) = PushLookup.decide(rows.toList(), now)

    @Test fun nothingStoredPersists() = assertEquals(PushLookup.Decision.Persist, decide())

    @Test fun recentMessageIsADuplicate() {
        val edge = PushLookup.Row(1, 132, seconds - PushLookup.DUPLICATE_WINDOW_SECONDS)
        assertEquals(PushLookup.Decision.Duplicate, decide(edge, PushLookup.Row(2, 130, seconds)))
    }

    @Test fun oldMessageIsNotADuplicate() = assertEquals(
        PushLookup.Decision.Persist,
        decide(PushLookup.Row(1, 132, seconds - PushLookup.DUPLICATE_WINDOW_SECONDS - 1))
    )

    @Test fun newestNotificationRowIsReused() = assertEquals(
        PushLookup.Decision.Reuse(4),
        decide(PushLookup.Row(3, 130, seconds), PushLookup.Row(4, 130, seconds))
    )
}
