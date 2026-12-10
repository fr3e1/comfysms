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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionEmojisTest {
    @Test fun sizes() {
        assertEquals(6, ReactionEmojis.QUICK.size)
        assertEquals(49, ReactionEmojis.MORE.size)
        assertEquals(55, ReactionEmojis.ALL.size)
        assertEquals(55, ReactionEmojis.ALL.toSet().size)
    }

    @Test fun quickOrder() {
        assertEquals(
            listOf("👍", "❤\ufe0f", "😂", "😮", "😢", "🙏"),
            ReactionEmojis.QUICK
        )
    }

    @Test fun entriesAreSimple() {
        ReactionEmojis.ALL.forEach { e ->
            assertTrue(e, e.length <= 2)
            assertFalse(e, e.contains('\u200d'))
            assertFalse(e, e.contains('\u200a') || e.contains('\u200b') || e.contains('\u200c'))
            assertFalse(e, e.contains('\u20e3'))
            assertFalse(e, e.codePoints().anyMatch { it in 0x1F3FB..0x1F3FF })
        }
    }
}
