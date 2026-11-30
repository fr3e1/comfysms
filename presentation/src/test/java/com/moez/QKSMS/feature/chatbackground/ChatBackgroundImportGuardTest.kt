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
import java.io.FileNotFoundException

class ChatBackgroundImportGuardTest {

    private fun guard(block: () -> ChatBackgroundImportError?) = ChatBackgroundImportGuard.run(block)

    @Test fun success_returns_null() {
        assertNull(guard { null })
    }

    @Test fun explicit_failure_keeps_its_code() {
        for (error in ChatBackgroundImportError.values()) {
            assertEquals(error, guard { throw ChatBackgroundImportFailure(error) })
        }
    }

    @Test fun io_errors_map_to_io() {
        assertEquals(ChatBackgroundImportError.IO, guard { throw FileNotFoundException("x") })
    }

    @Test fun security_exception_is_unreadable() {
        assertEquals(ChatBackgroundImportError.UNREADABLE, guard { throw SecurityException("revoked") })
    }

    @Test fun out_of_memory_is_too_large() {
        assertEquals(ChatBackgroundImportError.TOO_LARGE, guard { throw OutOfMemoryError() })
    }

    @Test fun provider_runtime_exceptions_never_escape() {
        val throwing = listOf<() -> Nothing>(
            { throw IllegalArgumentException("bad column") },
            { throw IllegalStateException() },
            { throw NullPointerException() },
            { throw UnsupportedOperationException() },
            { throw IndexOutOfBoundsException() })
        for (t in throwing) assertEquals(ChatBackgroundImportError.UNREADABLE, guard { t() })
    }

}
