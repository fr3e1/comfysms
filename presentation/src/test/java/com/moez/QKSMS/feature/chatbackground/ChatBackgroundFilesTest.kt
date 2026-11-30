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
package dev.octoshrimpy.quik.feature.chatbackground

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatBackgroundFilesTest {

    @Test fun names() {
        assertEquals("global.jpg", ChatBackgroundFiles.fileName(0))
        assertEquals("thread_42.jpg", ChatBackgroundFiles.fileName(42))
        assertEquals("thread_9223372036854775807.jpg", ChatBackgroundFiles.fileName(Long.MAX_VALUE))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeNameThrows() {
        ChatBackgroundFiles.fileName(-1)
    }

    @Test fun threadIdOfAcceptsOnlyTheExactPattern() {
        assertEquals(1L, ChatBackgroundFiles.threadIdOf("thread_1.jpg"))
        assertEquals(123L, ChatBackgroundFiles.threadIdOf("thread_123.jpg"))
        assertEquals(Long.MAX_VALUE, ChatBackgroundFiles.threadIdOf("thread_9223372036854775807.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("global.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_..jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_-1.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_0.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_1.jpg.tmp"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_1.jpg\n"))
        assertNull(ChatBackgroundFiles.threadIdOf("../thread_1.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_1a.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("xthread_1.jpg"))
        assertNull(ChatBackgroundFiles.threadIdOf("thread_12345678901234567890.jpg"))     // 20 digits
        assertNull(ChatBackgroundFiles.threadIdOf("thread_9999999999999999999.jpg"))      // 19 digits, overflows Long
    }

    private val names = listOf("global.jpg", "thread_1.jpg", "thread_2.jpg", "thread_3.jpg", "thread_4.jpg.tmp", "junk")

    @Test fun orphansAreThreadsInNeitherSet() {
        assertEquals(listOf("thread_3.jpg"),
            ChatBackgroundFiles.orphans(names, setOf(1L), setOf(2L)))
    }

    @Test fun anIdOnlyInTheProviderIsKept() {
        assertEquals(listOf("thread_1.jpg", "thread_3.jpg"),
            ChatBackgroundFiles.orphans(names, setOf(2L), setOf(2L)))
    }

    @Test fun anIdOnlyInRealmIsKept() {
        assertEquals(listOf("thread_1.jpg", "thread_2.jpg"),
            ChatBackgroundFiles.orphans(names, setOf(3L), emptySet()))
    }

    @Test fun anEmptyRealmSetDeletesNothing() {
        assertEquals(emptyList<String>(), ChatBackgroundFiles.orphans(names, emptySet(), setOf(9L)))
        assertEquals(emptyList<String>(), ChatBackgroundFiles.orphans(names, emptySet(), emptySet()))
    }

    @Test fun aFailedProviderQueryDeletesNothing() {
        assertEquals(emptyList<String>(), ChatBackgroundFiles.orphans(names, setOf(9L), null))
    }

    @Test fun staleTempsAreOldJpgTmpFilesOnly() {
        val now = 10_000_000L
        val hour = ChatBackgroundFiles.TEMP_MAX_AGE_MS
        val files = listOf(
            "thread_1.jpg.tmp" to now - hour - 1,     // stale
            "global.jpg.tmp" to now - hour,           // exactly an hour: kept
            "thread_2.jpg.tmp" to now - 5,            // fresh
            "thread_3.jpg" to 0L,                     // not a temp
            "other.tmp" to 0L                         // not ours
        )
        assertEquals(listOf("thread_1.jpg.tmp"), ChatBackgroundFiles.staleTemps(files, now))
    }

    @Test fun staleImportCopiesAreSwept() {
        val now = 10_000_000L
        val files = listOf(
            "chat_bg_123456.tmp" to now - ChatBackgroundFiles.TEMP_MAX_AGE_MS - 1,
            "chat_bg_999.tmp" to now - 1,
            "chat_bg_1.jpg" to 0L
        )
        assertEquals(listOf("chat_bg_123456.tmp"), ChatBackgroundFiles.staleTemps(files, now))
    }

    @Test fun settledSkipsFilesWrittenDuringTheSweep() {
        val files = listOf("thread_1.jpg" to 100L, "thread_2.jpg" to 500L, "thread_3.jpg" to 501L)
        assertEquals(listOf("thread_1.jpg"), ChatBackgroundFiles.settled(files, 500L))
    }
}
