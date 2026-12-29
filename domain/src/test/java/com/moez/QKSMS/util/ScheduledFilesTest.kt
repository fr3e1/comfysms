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
package dev.octoshrimpy.quik.util

import dev.octoshrimpy.quik.media.MediaException
import dev.octoshrimpy.quik.media.MediaProblem
import dev.octoshrimpy.quik.media.MmsLimits
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScheduledFilesTest {

    @get:Rule val folder = TemporaryFolder()

    @Test fun parsesBothNamings() {
        assertEquals("scheduled-7", ScheduledFiles.dirName(7))
        assertEquals(7L, ScheduledFiles.parseId("scheduled-7"))
        assertEquals(7L, ScheduledFiles.parseId("scheduled--7"))
        assertEquals(listOf("scheduled-7", "scheduled--7"), ScheduledFiles.allNames(7))
    }

    @Test fun leavesOtherNamesAlone() {
        listOf("scheduled-", "scheduled---7", "scheduled-x", "scheduled-7.bak", "datastore",
            "scheduled-99999999999999999999").forEach { assertNull(it, ScheduledFiles.parseId(it)) }
    }

    private fun target() = File(folder.root, "scheduled-1/u/a.jpg")

    private fun problemOf(open: () -> InputStream?, target: File = target()): MediaProblem? = try {
        FileUtils.copyChecked(open, target)
        null
    } catch (e: MediaException) {
        e.problem
    }

    @Test fun copiesEveryByte() {
        val bytes = ByteArray(100_000) { it.toByte() }
        assertNull(problemOf({ ByteArrayInputStream(bytes) }))
        assertArrayEquals(bytes, target().readBytes())
    }

    @Test fun missingEmptyOrFailingSourceIsUnreadable() {
        assertEquals(MediaProblem.Unreadable, problemOf({ null }))
        assertEquals(MediaProblem.Unreadable, problemOf({ throw SecurityException() }))
        assertEquals(MediaProblem.Unreadable, problemOf({ ByteArrayInputStream(ByteArray(0)) }))
        assertEquals(MediaProblem.Unreadable, problemOf({
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            }
        }))
    }

    @Test fun anOverLimitSourceIsTooLargeAndNeverWrittenPastTheLimit() {
        val endless = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray): Int = b.size
        }
        val cap = MmsLimits.HARD_CAP_BYTES.toLong()
        assertEquals(MediaProblem.TooLarge(5 * 1024), problemOf({ endless }))
        assertTrue(target().length() <= cap)

        FileUtils.copyChecked({ ByteArrayInputStream(ByteArray(4)) }, target(), 4)
        assertEquals(4L, target().length())
        assertThrows(MediaException::class.java) {
            FileUtils.copyChecked({ ByteArrayInputStream(ByteArray(5)) }, target(), 4)
        }
    }

    @Test fun failedWriteIsNoSpace() {
        val blocker = folder.newFile("blocker")
        assertEquals(MediaProblem.NoSpace, problemOf({ ByteArrayInputStream(byteArrayOf(1)) }, File(blocker, "a")))
    }

    @Test fun savingFailsUnlessSomethingWasCopied() {
        val saved = ByteArrayOutputStream()
        FileUtils.copyNonEmpty({ ByteArrayInputStream(byteArrayOf(1, 2)) }, { saved })
        assertArrayEquals(byteArrayOf(1, 2), saved.toByteArray())

        val one = { ByteArrayInputStream(byteArrayOf(1)) }
        listOf<() -> Unit>(
            { FileUtils.copyNonEmpty({ null }, { saved }) },
            { FileUtils.copyNonEmpty(one, { null }) },
            { FileUtils.copyNonEmpty({ ByteArrayInputStream(ByteArray(0)) }, { saved }) }
        ).forEach { copy -> assertThrows(IOException::class.java) { copy() } }
    }

    @Test fun deletingCopiesKeepsDirectoriesStillInUse() {
        val mine = target().also { it.parentFile?.mkdirs(); it.writeText("a") }
        val other = File(folder.root, "scheduled-1/v/b.jpg").also { it.parentFile?.mkdirs(); it.writeText("b") }

        FileUtils.deleteCopies(listOf(mine))
        assertFalse(mine.parentFile!!.exists())
        assertTrue(other.exists())

        FileUtils.deleteCopies(listOf(other))
        assertFalse(File(folder.root, "scheduled-1").exists())
        assertTrue(folder.root.exists())
    }
}
