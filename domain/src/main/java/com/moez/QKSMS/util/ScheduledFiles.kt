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
package dev.octoshrimpy.quik.util

/** Names of the directories under filesDir that hold a scheduled message's attachments. */
object ScheduledFiles {
    // older versions added a second dash
    private val DIR_NAME = Regex("${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}-?([0-9]+)")

    fun dirName(id: Long): String = "${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}$id"

    /** The scheduled message id of a directory called [name], or null when it isn't one. */
    fun parseId(name: String): Long? = DIR_NAME.matchEntire(name)?.groupValues?.get(1)?.toLongOrNull()

    fun allNames(id: Long): List<String> = listOf(dirName(id), "${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}-$id")
}
