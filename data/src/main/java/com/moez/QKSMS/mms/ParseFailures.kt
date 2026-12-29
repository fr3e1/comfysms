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

import android.content.Context

/** Counts, across restarts, how often the body of a message downloaded but couldn't be parsed. */
object ParseFailures {

    fun record(context: Context, contentId: Long) {
        val prefs = prefs(context)
        prefs.edit()
            .putInt("count.$contentId", prefs.getInt("count.$contentId", 0) + 1)
            .putBoolean("new.$contentId", true)
            .commit() // the process may be in trouble right after a parse failure
    }

    /** The count if a failure was recorded since the last call, else null. */
    fun take(context: Context, contentId: Long): Int? {
        val prefs = prefs(context)
        if (!prefs.getBoolean("new.$contentId", false)) return null
        prefs.edit().remove("new.$contentId").commit()
        return prefs.getInt("count.$contentId", 0)
    }

    fun clear(context: Context, contentId: Long) {
        prefs(context).edit().remove("count.$contentId").remove("new.$contentId").apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("mms_parse_failures", Context.MODE_PRIVATE)
}
