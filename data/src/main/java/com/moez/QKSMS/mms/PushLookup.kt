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
package dev.octoshrimpy.quik.mms

import dev.octoshrimpy.quik.media.MmsDownloadPolicy

/** What to do with a push, given the provider rows that already have its content location. */
object PushLookup {
    const val TYPE_RETRIEVE_CONF = 132
    const val DUPLICATE_WINDOW_SECONDS = 7L * 24 * 60 * 60

    data class Row(val id: Long, val messageType: Int, val dateSeconds: Long)

    sealed class Decision {
        /** The message is already stored: acknowledge only. */
        object Duplicate : Decision()
        data class Reuse(val id: Long) : Decision()
        object Persist : Decision()
    }

    fun decide(rows: List<Row>, nowMs: Long): Decision {
        val oldest = nowMs / 1000 - DUPLICATE_WINDOW_SECONDS
        if (rows.any { it.messageType == TYPE_RETRIEVE_CONF && it.dateSeconds >= oldest }) return Decision.Duplicate
        return rows.filter { it.messageType == MmsDownloadPolicy.TYPE_NOTIFICATION_IND }
            .maxByOrNull { it.id }
            ?.let { Decision.Reuse(it.id) }
            ?: Decision.Persist
    }
}
