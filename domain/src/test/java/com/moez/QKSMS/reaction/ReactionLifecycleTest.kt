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

import dev.octoshrimpy.quik.reaction.ReactionLifecycle.Settlement
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionLifecycleTest {
    @Test fun parseAllowed() {
        assertEquals(true, ReactionLifecycle.parseAllowed(false, false))
        assertEquals(true, ReactionLifecycle.parseAllowed(false, true))
        assertEquals(true, ReactionLifecycle.parseAllowed(true, false))
        assertEquals(false, ReactionLifecycle.parseAllowed(true, true))
    }

    @Test fun hideOnParse() {
        for (me in listOf(false, true)) for (target in listOf(false, true)) for (marker in listOf(false, true)) {
            assertEquals("$me $target $marker", target || (me && marker), ReactionLifecycle.hideOnParse(me, target, marker))
        }
    }

    @Test fun restoresShadows() {
        assertEquals(false, ReactionLifecycle.restoresShadows(Settlement.SENT))
        assertEquals(true, ReactionLifecycle.restoresShadows(Settlement.CANCELLED))
        assertEquals(true, ReactionLifecycle.restoresShadows(Settlement.FAILED))
    }

    @Test fun awaitsSendOnlyForAnUnappliedOwnRowStillSending() {
        for (me in listOf(false, true)) for (sending in listOf(false, true)) for (applied in listOf(false, true)) {
            assertEquals(
                "$me $sending $applied", me && sending && !applied,
                ReactionLifecycle.awaitsSend(me, sending, applied)
            )
        }
    }

    @Test fun orDiscardReturnsTheResultAndKeepsIt() {
        var discarded = false
        assertEquals("row", ReactionLifecycle.orDiscard({ discarded = true }) { "row" })
        assertEquals(false, discarded)
    }

    @Test fun orDiscardRemovesWhatWasCreatedWhenTheBlockThrows() {
        val rows = mutableListOf<String>()
        val result = ReactionLifecycle.orDiscard({ rows.clear() }) {
            rows.add("provider row")
            error("existing primary key value")
        }
        assertEquals(null, result as Any?)
        assertEquals(emptyList<String>(), rows)
    }
}
