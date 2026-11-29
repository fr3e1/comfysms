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
package dev.octoshrimpy.quik.util

import java.io.File
import java.util.UUID

/** Pure helpers that keep externally supplied names (provider DISPLAY_NAME, share names) inside their directory. */
object FileNames {
    const val MAX_LENGTH = 100

    /**
     * One safe path segment: the last segment after splitting on '/' and '\\', without control characters, never
     * "." or "..", at most [MAX_LENGTH] characters; a random UUID when nothing usable is left.
     */
    fun sanitize(name: String?): String {
        val last = name.orEmpty().split('/', '\\').lastOrNull().orEmpty()
        val cleaned = last.filter { it.code >= 0x20 && it.code != 0x7f }.trim().take(MAX_LENGTH)
        return if (cleaned.isEmpty() || cleaned.all { it == '.' }) UUID.randomUUID().toString() else cleaned
    }

    /** true if [file] resolves to a location strictly inside [dir] (symlinks and ".." resolved). */
    fun isInside(dir: File, file: File): Boolean =
        file.canonicalPath.startsWith(dir.canonicalPath + File.separator)
}
