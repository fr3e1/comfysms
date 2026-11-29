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

/**
 * Validates the path of a URI served by [MmsPartProvider]: `content://<appId>.mmspart/part/<digits>/<name>`.
 * Pure: takes `Uri.getPathSegments()` (already percent-decoded).
 */
object MmsPartUriParser {
    private val PART_ID = Regex("^[0-9]{1,18}$")

    /**
     * Valid iff there are exactly three segments, the first is "part", the second is 1..18 digits and the third is
     * non-empty. Returns the part id, else null. The name segment is opaque: it may contain '/', '%' or '..' text
     * and is never used to build a path.
     */
    fun partId(pathSegments: List<String>): String? {
        if (pathSegments.size != 3) return null
        if (pathSegments[0] != "part") return null
        if (!PART_ID.matches(pathSegments[1])) return null
        if (pathSegments[2].isEmpty()) return null
        return pathSegments[1]
    }
}
