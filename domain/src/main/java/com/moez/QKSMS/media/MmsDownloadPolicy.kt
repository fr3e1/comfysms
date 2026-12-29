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

object MmsDownloadPolicy {
    const val TYPE_NOTIFICATION_IND = 130
    const val STATUS_DOWNLOADING = 0x81
    const val STATUS_FAILED = 0x82
    const val STATUS_GONE = 0x87
    const val MAX_ATTEMPTS = 30

    enum class State { NONE, DOWNLOADING, FAILED, GONE }
    enum class Outcome { OK, TRANSIENT, PERMANENT }

    sealed class Decision {
        data class Retry(val delayMs: Long) : Decision()
        data class GiveUp(val gone: Boolean) : Decision()
    }

    /**
     * Maps a received message to its download state. Non-notification-indication types are NONE.
     */
    fun stateOf(messageType: Int, status: Int): State {
        return when {
            messageType != TYPE_NOTIFICATION_IND -> State.NONE
            status == STATUS_DOWNLOADING -> State.DOWNLOADING
            status == STATUS_GONE -> State.GONE
            else -> State.FAILED
        }
    }

    /**
     * Maps a send/download result code to an outcome. Only -1 is OK; anything else is TRANSIENT.
     */
    fun outcomeOfResult(resultCode: Int): Outcome {
        return if (resultCode == -1) Outcome.OK else Outcome.TRANSIENT
    }

    /**
     * Maps a retrieve status to an outcome. Content present is OK; high statuses without content are PERMANENT.
     */
    fun outcomeOfRetrieve(retrieveStatus: Int, hasContent: Boolean): Outcome {
        return if (hasContent) {
            Outcome.OK
        } else if (retrieveStatus in 0xE0..0xFF) {
            Outcome.PERMANENT
        } else {
            Outcome.TRANSIENT
        }
    }

    /**
     * Decides whether to retry a failed download or give up, honouring attempt caps and expiry.
     */
    fun decide(failedAttempts: Int, nowMs: Long, expiryMs: Long, outcome: Outcome): Decision {
        val effectiveOutcome = if (outcome == Outcome.OK) Outcome.TRANSIENT else outcome
        if (effectiveOutcome == Outcome.PERMANENT) {
            return Decision.GiveUp(gone = true)
        }
        if (expiryMs > 0 && nowMs >= expiryMs) {
            return Decision.GiveUp(gone = true)
        }
        if (failedAttempts >= MAX_ATTEMPTS) {
            return Decision.GiveUp(gone = false)
        }

        val baseDelayMs = when {
            failedAttempts <= 1 -> 60_000L
            failedAttempts == 2 -> 300_000L
            failedAttempts == 3 -> 900_000L
            failedAttempts == 4 -> 3_600_000L
            else -> 10_800_000L
        }

        val delayMs = if (expiryMs > 0 && nowMs + baseDelayMs >= expiryMs) {
            expiryMs - nowMs - 60_000
        } else {
            baseDelayMs
        }
        return if (delayMs <= 0) {
            Decision.GiveUp(gone = false)
        } else {
            Decision.Retry(delayMs)
        }
    }
}
