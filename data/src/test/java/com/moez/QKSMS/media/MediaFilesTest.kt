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
package dev.octoshrimpy.quik.media

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaFilesTest {

    @get:Rule val temp = TemporaryFolder()

    @Test fun ownFilesArePreparedAndScheduledOnly() {
        val cache = temp.newFolder("cache")
        val files = temp.newFolder("files")
        fun own(file: File) = MediaFiles.isOwnFile(file, cache, files)
        assertTrue(own(File(cache, "prepared-media/u/0/a.jpg")))
        assertTrue(own(File(files, "scheduled-7/a.jpg")))
        assertFalse(own(File(cache, "keyboard-media/u/a.gif")))
        assertFalse(own(File(cache, "prepared-media/../a.jpg")))
        assertFalse(own(File(files, "scheduled-notes.txt")))
        assertFalse(own(File(files, "logs/a")))
    }

    @Test fun headerIsAtMostSniffBytes() {
        assertEquals(16, MediaFiles.readHeader(ByteArrayInputStream(ByteArray(40))).size)
        assertEquals(3, MediaFiles.readHeader(ByteArrayInputStream(ByteArray(3))).size)
    }

    @Test(expected = CancellationException::class)
    fun copyStopsWhenCancelled() {
        MediaFiles.copy(ByteArrayInputStream(ByteArray(10)), temp.newFile(), { true }, 100)
    }

    @Test fun noSpaceIsFoundInTheCauseChain() {
        assertTrue(MediaFiles.isNoSpace(RuntimeException(IOException("write failed: ENOSPC"))))
        assertTrue(MediaFiles.isNoSpace(IOException("No space left on device")))
        assertFalse(MediaFiles.isNoSpace(IOException("broken pipe")))
    }

    @Test fun stallNeedsAnUnchangedValueForTheWholeTimeout() {
        val stall = StallDetector(1_000, 0)
        assertFalse(stall.isStalled(1, 500))
        assertFalse(stall.isStalled(1, 1_499))
        assertFalse(stall.isStalled(2, 1_500))
        assertTrue(stall.isStalled(2, 2_500))
    }
}
