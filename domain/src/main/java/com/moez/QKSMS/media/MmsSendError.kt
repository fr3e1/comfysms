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

object MmsSendError {
    const val CODE_TOO_LARGE = 9001
    const val CODE_BUILD_FAILED = 9002
    const val CODE_TIMEOUT = 9003
    const val CODE_REJECTED = 9004

    enum class Kind { NO_CONNECTION, DATA_OFF, CARRIER, SETUP, SIM, TOO_LARGE, NOT_BUILT, TIMEOUT, UNKNOWN }

    /**
     * Classifies a send error code. Non-MMS messages only recognise build failures and timeouts.
     */
    fun kindOf(isMms: Boolean, code: Int): Kind {
        if (!isMms) {
            return when (code) {
                CODE_BUILD_FAILED -> Kind.NOT_BUILT
                CODE_TIMEOUT -> Kind.TIMEOUT
                else -> Kind.UNKNOWN
            }
        }
        return when (code) {
            // 4, "HTTP failure", is also what the platform reports for a connection that drops
            3, 4, 8 -> Kind.NO_CONNECTION
            11 -> Kind.DATA_OFF
            CODE_REJECTED -> Kind.CARRIER
            2, 7, 12 -> Kind.SETUP
            9, 10 -> Kind.SIM
            13, CODE_TOO_LARGE -> Kind.TOO_LARGE
            CODE_BUILD_FAILED -> Kind.NOT_BUILT
            CODE_TIMEOUT -> Kind.TIMEOUT
            else -> Kind.UNKNOWN
        }
    }

    /**
     * Whether a response status means the message was accepted (0x80 or absent/0).
     */
    fun isAccepted(responseStatus: Int): Boolean {
        return responseStatus == 0x80 || responseStatus == 0
    }
}
