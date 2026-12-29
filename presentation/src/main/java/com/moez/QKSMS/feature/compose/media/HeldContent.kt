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
package dev.octoshrimpy.quik.feature.compose.media

/**
 * What reached the composer (an undone message, keyboard content) while it was busy sending.
 * It is kept until the send has ended and then added after what the composer holds.
 */
class HeldContent<T> {

    private var text = ""
    private val attachments = ArrayList<T>()

    fun add(text: String, attachments: List<T>) {
        this.text = join(this.text, text)
        this.attachments.addAll(attachments)
    }

    /** Hands everything over, once. */
    fun take(): Pair<String, List<T>> {
        val taken = text to attachments.toList()
        text = ""
        attachments.clear()
        return taken
    }

    companion object {
        /** [added] on its own line after [current]; neither is lost or overwritten. */
        fun join(current: String, added: String): String =
            listOf(current, added).filter { it.isNotBlank() }.joinToString("\n")
    }

}
