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
package dev.octoshrimpy.quik.receiver

import dev.octoshrimpy.quik.media.MmsSendError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageSentCodeTest {

    private val ok = -1 // Activity.RESULT_OK

    private fun code(local: Int = 0, result: Int = ok, status: Int? = null) =
        MessageSentReceiver.failureCode(local, result, status)

    @Test fun sentWithoutConfirmationOrWithAcceptance() {
        assertNull(code())
        assertNull(code(status = 0x80))
        assertNull(code(status = 0))
    }

    @Test fun carrierRejectionIsAFailureDespiteResultOk() {
        listOf(0xC0, 0xE0, 0xE1, 0xEA).forEach { assertEquals(MmsSendError.CODE_REJECTED, code(status = it)) }
    }

    @Test fun partialSuccessCountsAsSent() = assertNull(code(status = 0xC4))

    @Test fun radioResultIsKept() {
        assertEquals(4, code(result = 4))
        assertEquals(0, code(result = 0))
        assertEquals(8, code(result = 8, status = 0x80))
    }

    @Test fun localErrorWins() {
        assertEquals(MmsSendError.CODE_BUILD_FAILED, code(local = MmsSendError.CODE_BUILD_FAILED, result = 0))
        assertEquals(MmsSendError.CODE_TOO_LARGE, code(local = MmsSendError.CODE_TOO_LARGE))
    }

    @Test fun anHttpErrorIsARefusalButADroppedConnectionIsNot() {
        org.junit.Assert.assertEquals(9004, MessageSentReceiver.failureCode(0, 4, null, 500))
        org.junit.Assert.assertEquals(4, MessageSentReceiver.failureCode(0, 4, null, 0))
        org.junit.Assert.assertEquals(9001, MessageSentReceiver.failureCode(9001, 4, null, 500))
    }
}
