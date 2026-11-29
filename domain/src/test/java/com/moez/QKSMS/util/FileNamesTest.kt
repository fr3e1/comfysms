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
package dev.octoshrimpy.quik.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileNamesTest {

    private fun assertUuid(name: String) = assertEquals(36, name.length)

    @Test
    fun plainNameIsKept() = assertEquals("photo 1.jpg", FileNames.sanitize("photo 1.jpg"))

    @Test
    fun traversalKeepsOnlyTheLastSegment() {
        assertEquals("x", FileNames.sanitize("../x"))
        assertEquals("x", FileNames.sanitize("a/../../x"))
        assertEquals("x", FileNames.sanitize("/abs/x"))
        assertEquals("x", FileNames.sanitize("..\\..\\x"))
        assertEquals("b", FileNames.sanitize("a/b"))
    }

    @Test
    fun undecodedPercentSequencesStayLiteralText() {
        // "%2e%2e" is not a path component for java.io.File; it is kept as an ordinary (harmless) name
        assertEquals("%2e%2e", FileNames.sanitize("%2e%2e"))
    }

    @Test
    fun unusableNamesFallBackToUuid() {
        assertUuid(FileNames.sanitize(".."))
        assertUuid(FileNames.sanitize("."))
        assertUuid(FileNames.sanitize(""))
        assertUuid(FileNames.sanitize(null))
        assertUuid(FileNames.sanitize("a/"))
        assertUuid(FileNames.sanitize("\u0000\u0007"))
    }

    @Test
    fun controlCharactersAreDroppedAndLengthCapped() {
        assertEquals("ab.txt", FileNames.sanitize("a\u0000b\n.txt"))
        assertEquals(FileNames.MAX_LENGTH, FileNames.sanitize("x".repeat(500)).length)
    }

    @Test
    fun containmentRejectsEscapes() {
        val dir = File(System.getProperty("java.io.tmpdir"), "filenames-test")
        assertTrue(FileNames.isInside(dir, File(dir, "sub/ok.txt")))
        assertFalse(FileNames.isInside(dir, File(dir, "../x")))
        assertFalse(FileNames.isInside(dir, File(dir, "sub/../../x")))
        assertFalse(FileNames.isInside(dir, dir))
    }
}
