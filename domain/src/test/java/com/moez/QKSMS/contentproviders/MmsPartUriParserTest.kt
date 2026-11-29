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

class MmsPartUriParserTest {

    @Test
    fun validUriReturnsPartId() {
        assertEquals("12", MmsPartUriParser.partId(listOf("part", "12", "photo.jpg")))
    }

    @Test
    fun eighteenDigitsAccepted() {
        assertEquals("123456789012345678", MmsPartUriParser.partId(listOf("part", "123456789012345678", "a")))
    }

    @Test
    fun nineteenDigitsRejected() {
        assertNull(MmsPartUriParser.partId(listOf("part", "1234567890123456789", "a")))
    }

    @Test
    fun nonDigitIdsRejected() {
        assertNull(MmsPartUriParser.partId(listOf("part", "1a", "a")))
        assertNull(MmsPartUriParser.partId(listOf("part", "-1", "a")))
        assertNull(MmsPartUriParser.partId(listOf("part", "", "a")))
        assertNull(MmsPartUriParser.partId(listOf("part", "1.5", "a")))
        assertNull(MmsPartUriParser.partId(listOf("part", " 1", "a")))
        assertNull(MmsPartUriParser.partId(listOf("part", "1\n", "a")))
    }

    @Test
    fun dotDotSegmentsRejected() {
        assertNull(MmsPartUriParser.partId(listOf("part", "..", "a")))
        assertNull(MmsPartUriParser.partId(listOf("..", "12", "a")))
        // %2e%2e is decoded by Uri to ".." before it reaches the parser
        assertNull(MmsPartUriParser.partId(listOf("part", "..", "..")))
    }

    @Test
    fun wrongFirstSegmentRejected() {
        assertNull(MmsPartUriParser.partId(listOf("Part", "12", "a")))
        assertNull(MmsPartUriParser.partId(listOf("parts", "12", "a")))
    }

    @Test
    fun wrongSegmentCountRejected() {
        assertNull(MmsPartUriParser.partId(emptyList()))
        assertNull(MmsPartUriParser.partId(listOf("part")))
        assertNull(MmsPartUriParser.partId(listOf("part", "12")))
        assertNull(MmsPartUriParser.partId(listOf("part", "12", "a", "b")))
    }

    @Test
    fun emptyNameRejected() {
        assertNull(MmsPartUriParser.partId(listOf("part", "12", "")))
    }

    @Test
    fun opaqueNameWithDecodedSlashIsValid() {
        // content://x.mmspart/part/12/a%2Fb.jpg decodes to the single segment "a/b.jpg"
        assertEquals("12", MmsPartUriParser.partId(listOf("part", "12", "a/b.jpg")))
        assertEquals("12", MmsPartUriParser.partId(listOf("part", "12", "100%.jpg")))
        assertEquals("12", MmsPartUriParser.partId(listOf("part", "12", "..")))
    }
}
