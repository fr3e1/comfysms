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

/**
 * Why the last download failed, kept across restarts and read by the download manager: a body that couldn't be
 * parsed or stored is counted per message, full storage only marked.
 */
object ReceiveFailures {

    fun recordBadBody(context: Context, contentId: Long) {
        val prefs = prefs(context)
        prefs.edit()
            .putInt("count.$contentId", prefs.getInt("count.$contentId", 0) + 1)
            .putBoolean("bad.$contentId", true)
            .commit() // the process may be in trouble right after such a failure
    }

    /** The count if a bad body was recorded since the last call, else null. */
    fun takeBadBody(context: Context, contentId: Long): Int? =
        if (take(context, "bad.$contentId")) prefs(context).getInt("count.$contentId", 0) else null

    fun recordStorageFull(context: Context, contentId: Long) {
        prefs(context).edit().putBoolean("full.$contentId", true).commit()
    }

    fun takeStorageFull(context: Context, contentId: Long): Boolean = take(context, "full.$contentId")

    fun clear(context: Context, contentId: Long) {
        prefs(context).edit()
            .remove("count.$contentId").remove("bad.$contentId").remove("full.$contentId")
            .apply()
    }

    private fun take(context: Context, key: String): Boolean {
        val prefs = prefs(context)
        if (!prefs.getBoolean(key, false)) return false
        prefs.edit().remove(key).commit()
        return true
    }

    private fun prefs(context: Context) = context.getSharedPreferences("mms_receive_failures", Context.MODE_PRIVATE)
}
