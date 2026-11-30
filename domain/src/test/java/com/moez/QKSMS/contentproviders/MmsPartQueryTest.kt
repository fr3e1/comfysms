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
package com.moez.QKSMS.contentproviders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MmsPartQueryTest {

    @Test
    fun nullOrEmptyProjectionGivesOpenableColumns() {
        assertEquals(listOf("_display_name", "_size"), MmsPartQuery.columns(null))
        assertEquals(listOf("_display_name", "_size"), MmsPartQuery.columns(arrayOf()))
    }

    @Test
    fun allowedColumnsPassThroughInOrder() {
        assertEquals(listOf("_size", "_id"), MmsPartQuery.columns(arrayOf("_size", "_id")))
        assertEquals(listOf("ct"), MmsPartQuery.columns(arrayOf("ct")))
    }

    @Test
    fun injectionAndUnknownColumnsAreRejected() {
        assertNull(MmsPartQuery.columns(arrayOf("(SELECT address FROM addr)")))
        assertNull(MmsPartQuery.columns(arrayOf("_id", "SELECT")))
        assertNull(MmsPartQuery.columns(arrayOf("_data")))
        assertNull(MmsPartQuery.columns(arrayOf("_display_name,_data")))
        assertNull(MmsPartQuery.columns(arrayOf("_ID")))
    }

    @Test
    fun displayNameIsASingleSafeSegment() {
        assertEquals("x", MmsPartQuery.displayName("../x"))
        assertEquals("b", MmsPartQuery.displayName("a/b"))       // decoded form of a%2Fb
        assertEquals("x", MmsPartQuery.displayName("..\\x"))
        assertEquals("photo.jpg", MmsPartQuery.displayName("photo.jpg"))
        assertEquals("%2e%2e", MmsPartQuery.displayName("%2e%2e")) // literal text, not a path component
        assertEquals(36, MmsPartQuery.displayName("..").length)    // UUID fallback
    }
}
