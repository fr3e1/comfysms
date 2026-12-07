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

import dev.octoshrimpy.quik.model.EmojiReaction

object ReactionSender {
    private const val SHADOW_PREFIX = EmojiReaction.SELF_ADDRESS + "~"

    fun of(isMe: Boolean, address: String): String = if (isMe) EmojiReaction.SELF_ADDRESS else address

    fun shadowOf(reactionMessageId: Long): String = SHADOW_PREFIX + reactionMessageId

    fun isShadow(sender: String): Boolean = sender.startsWith(SHADOW_PREFIX)

    fun shadowOwner(sender: String): Long? =
        if (isShadow(sender)) sender.removePrefix(SHADOW_PREFIX).toLongOrNull() else null

    fun isDisplayed(sender: String): Boolean = !isShadow(sender)
}
