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

import dev.octoshrimpy.quik.media.MediaException
import dev.octoshrimpy.quik.media.MediaProblem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class KeyboardMediaTest {

    @get:Rule val folder = TemporaryFolder()

    @Test fun copiesIntoItsOwnDirectoryWithASafeName() {
        val file = KeyboardMedia.copy(folder.root, "../../a", "gif") { byteArrayOf(1, 2).inputStream() }
        assertEquals("a.gif", file.name)
        assertEquals(folder.root.resolve("keyboard-media"), file.parentFile?.parentFile)
        assertArrayEquals(byteArrayOf(1, 2), file.readBytes())
    }

    @Test fun missingEmptyOrFailingSourceLeavesNothing() {
        val sources: List<() -> InputStream?> = listOf(
            { null },
            { ByteArray(0).inputStream() },
            { throw SecurityException() },
            { object : InputStream() { override fun read(): Int = throw IOException() } }
        )
        sources.forEach { source ->
            try {
                KeyboardMedia.copy(folder.root, "a.png", null, open = source)
                fail()
            } catch (e: MediaException) {
                assertEquals(MediaProblem.Unreadable, e.problem)
            }
        }
        assertTrue(folder.root.resolve("keyboard-media").list().isNullOrEmpty())
    }

    @Test fun contentOverTheLimitIsRefusedAndRemoved() {
        try {
            KeyboardMedia.copy(folder.root, "a.gif", null, maxBytes = 2048L) { ByteArray(2049).inputStream() }
            fail()
        } catch (e: MediaException) {
            assertEquals(MediaProblem.TooLarge(2), e.problem)
        }
        assertTrue(folder.root.resolve("keyboard-media").list().isNullOrEmpty())
    }

}
