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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AttachmentFileNameTest {

    private fun s(name: String?) = AttachmentFileName.sanitize(name) { "fallback" }

    @Test fun normalNamesPass() {
        assertEquals("photo 1.jpg", s("photo 1.jpg"))
    }

    @Test fun traversalKeepsOnlyLastSegment() {
        assertEquals("x", s("../x"))
        assertEquals("x", s("a/../../x"))
        assertEquals("x", s("/abs/x"))
        assertEquals("x", s("..\\..\\x"))
    }

    @Test fun unusableNamesFallBack() {
        assertEquals("fallback", s(".."))
        assertEquals("fallback", s("."))
        assertEquals("fallback", s(""))
        assertEquals("fallback", s(null))
        assertEquals("fallback", s("a/"))
        assertEquals("fallback", s("\u0000\n"))
    }

    @Test fun controlCharsAreDropped() {
        assertEquals("ab.jpg", s("a\u0000b\n.jpg"))
    }

    @Test fun longNamesAreCapped() {
        assertEquals(AttachmentFileName.MAX_LENGTH, s("a".repeat(500)).length)
    }

    @Test fun defaultFallbackIsNotEmptyOrTraversal() {
        val name = AttachmentFileName.sanitize("../..")
        assertFalse(name.isEmpty() || name.contains("/") || name.contains(".."))
    }

}
