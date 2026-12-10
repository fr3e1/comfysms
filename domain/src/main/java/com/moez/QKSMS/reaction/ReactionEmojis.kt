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
package dev.octoshrimpy.quik.reaction

/** The emoji a reaction may carry: the quick bar and the "more" grid (ADR-053). */
object ReactionEmojis {
    val QUICK: List<String> = listOf("👍", "❤\ufe0f", "😂", "😮", "😢", "🙏")

    val MORE: List<String> = listOf(
        "😀", "😁", "😅", "🤣", "😊", "😇", "🥰",
        "😍", "😘", "😜", "🤔", "🤨", "😐", "🙄",
        "😬", "😴", "😷", "🤯", "🥳", "😎", "🤓",
        "😕", "😟", "😭", "😱", "😡", "🤬", "💀",
        "💩", "🤡", "👏", "🙌", "💪", "🤝", "👌",
        "✌\ufe0f", "🔥", "✨", "🎉", "💯", "💔", "⭐",
        "👎", "‼\ufe0f", "❓", "👀", "🤷", "😏", "😳",
    )

    val ALL: List<String> = QUICK + MORE
}
