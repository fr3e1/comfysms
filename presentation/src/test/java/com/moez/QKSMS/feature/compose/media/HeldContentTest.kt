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
package dev.octoshrimpy.quik.feature.compose.media

import org.junit.Assert.assertEquals
import org.junit.Test

class HeldContentTest {

    @Test fun keepsEverythingAddedAndHandsItOverOnce() {
        val held = HeldContent<Int>()
        held.add("first", listOf(1))
        held.add("", listOf(2))
        held.add("second", emptyList())
        assertEquals("first\nsecond" to listOf(1, 2), held.take())
        assertEquals("" to emptyList<Int>(), held.take())
    }

    @Test fun joinNeverOverwritesEitherText() {
        assertEquals("typed\nundone", HeldContent.join("typed", "undone"))
        assertEquals("undone", HeldContent.join("", "undone"))
        assertEquals("typed", HeldContent.join("typed", " "))
    }

}
