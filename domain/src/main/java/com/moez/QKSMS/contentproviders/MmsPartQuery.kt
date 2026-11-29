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
package com.moez.QKSMS.contentproviders

import dev.octoshrimpy.quik.util.FileNames

/**
 * What [MmsPartProvider.query] is willing to answer. Callers choose only among these columns; their selection,
 * selectionArgs and sortOrder never reach the system mms provider, which we may read as the default SMS app.
 */
object MmsPartQuery {
    const val COLUMN_ID = "_id"
    const val COLUMN_CONTENT_TYPE = "ct"
    const val COLUMN_DISPLAY_NAME = "_display_name"
    const val COLUMN_SIZE = "_size"

    val ALLOWED_COLUMNS: List<String> = listOf(COLUMN_DISPLAY_NAME, COLUMN_SIZE, COLUMN_ID, COLUMN_CONTENT_TYPE)

    /** The columns to answer: the openable defaults for a null/empty projection; null if any requested column is not allowed. */
    fun columns(projection: Array<String>?): List<String>? {
        if (projection == null || projection.isEmpty()) return listOf(COLUMN_DISPLAY_NAME, COLUMN_SIZE)
        if (projection.any { it !in ALLOWED_COLUMNS }) return null
        return projection.toList()
    }

    /** The `_display_name` we hand out: the remote sender controls the part name, so reduce it to one safe segment. */
    fun displayName(nameSegment: String): String = FileNames.sanitize(nameSegment)
}
