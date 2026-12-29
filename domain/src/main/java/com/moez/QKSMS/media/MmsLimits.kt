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

object MmsLimits {
    const val CARRIER_FALLBACK_BYTES = 300 * 1024
    const val HARD_CAP_BYTES = 5 * 1024 * 1024

    /**
     * Size limit in bytes: automatic (carrier or fallback, capped) when preference < 0,
     * the hard cap when preference == 0, otherwise preference KiB capped at the hard cap.
     */
    fun limitBytes(preference: Int, carrierMaxBytes: Int): Int {
        return when {
            preference < 0 -> {
                val automatic = if (carrierMaxBytes > 0) carrierMaxBytes else CARRIER_FALLBACK_BYTES
                Math.min(automatic, HARD_CAP_BYTES)
            }
            preference == 0 -> HARD_CAP_BYTES
            else -> Math.min(preference.toLong() * 1024L, HARD_CAP_BYTES.toLong()).toInt()
        }
    }

    /**
     * Usable bytes after overhead, never negative.
     */
    fun usableBytes(limitBytes: Int, recipientCount: Int, partCount: Int, textBytes: Int): Int {
        val value = limitBytes.toLong() * 95 / 100 - 2048 - 40L * recipientCount - 256L * partCount - textBytes.toLong()
        return Math.max(value, 0L).toInt()
    }

    /**
     * Null when the PDU already fits the limit, otherwise the next safe size capped at the hard cap.
     */
    fun overrideBytes(pduBytes: Int, carrierMaxBytes: Int): Int? {
        val limit = limitBytes(-1, carrierMaxBytes)
        return if (pduBytes <= limit) null else Math.min(pduBytes.toLong() + 1024, HARD_CAP_BYTES.toLong()).toInt()
    }
}
