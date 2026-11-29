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
package dev.octoshrimpy.quik.feature.compose

import java.util.UUID

/** Pure helpers for names that come from other apps (provider display names) and end up in file paths. */
object AttachmentFileName {

    const val MAX_LENGTH = 100

    /**
     * Last path segment only (split on / and \), without control characters, NUL or a "." / ".." name,
     * capped at [MAX_LENGTH] chars; falls back to [fallback] when nothing usable is left.
     */
    fun sanitize(name: String?, fallback: () -> String = { UUID.randomUUID().toString() }): String {
        val last = (name ?: "").split('/', '\\').lastOrNull().orEmpty()
        val cleaned = last.filter { it.code >= 0x20 && it.code != 0x7f }.trim().take(MAX_LENGTH)
        return if (cleaned.isEmpty() || cleaned.all { it == '.' }) fallback() else cleaned
    }

}
