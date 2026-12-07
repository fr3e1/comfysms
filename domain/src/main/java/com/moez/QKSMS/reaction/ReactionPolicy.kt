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

import dev.octoshrimpy.quik.model.Message

data class ReactionCandidate(
    val threadId: Long,
    val isSms: Boolean,
    val isMms: Boolean,
    val mmsMessageType: Int,      // Message.messageType; 130 = m-notification-ind (MMS not downloaded)
    val text: String,             // Message.getText(false)
    val isMe: Boolean,            // Message.isMe()
    val isFailed: Boolean,        // Message.isFailedMessage()
    val isSending: Boolean,       // Message.isSending()
    val dateMs: Long,             // Message.date
    val isEmojiReaction: Boolean, // Message.isEmojiReaction
)

object ReactionPolicy {
    const val MMS_TYPE_NOTIFICATION_IND = 130

    fun canReact(enabled: Boolean, c: ReactionCandidate, nowMs: Long): Boolean =
        enabled &&
            c.threadId > 0 &&
            (c.isSms || c.isMms) &&
            !(c.isMms && c.mmsMessageType == MMS_TYPE_NOTIFICATION_IND) &&
            !c.isEmojiReaction && !c.isFailed && !c.isSending &&
            !(c.isMe && c.dateMs > nowMs) &&
            !ReactionText.looksLikeReaction(c.text) &&
            ReactionText.quoteFor(c.text) != null

    fun candidateOf(message: Message): ReactionCandidate = ReactionCandidate(
        threadId = message.threadId,
        isSms = message.isSms(),
        isMms = message.isMms(),
        mmsMessageType = message.messageType,
        text = message.getText(false),
        isMe = message.isMe(),
        isFailed = message.isFailedMessage(),
        isSending = message.isSending(),
        dateMs = message.date,
        isEmojiReaction = message.isEmojiReaction,
    )
}
