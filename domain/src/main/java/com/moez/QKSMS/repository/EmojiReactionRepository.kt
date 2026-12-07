/*
 * Copyright (C) 2025
 *
 * This file is part of QUIK.
 *
 * QUIK is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QUIK is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QUIK.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.repository

import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.reaction.OwnReaction
import dev.octoshrimpy.quik.reaction.ReactionLifecycle
import io.realm.Realm

data class ParsedEmojiReaction(val emoji: String, val originalMessage: String, val isRemoval: Boolean = false)

interface EmojiReactionRepository {
    fun parseEmojiReaction(body: String): ParsedEmojiReaction?

    fun findTargetMessage(
        threadId: Long,
        originalMessageText: String,
        realm: Realm,
        reactionDate: Long?,
    ): Message?

    fun saveEmojiReaction(
        reactionMessage: Message,
        parsedReaction: ParsedEmojiReaction,
        targetMessage: Message?,
        realm: Realm,
    )

    fun deleteAndReparseAllEmojiReactions(
        realm: Realm,
        onProgress: (SyncRepository.SyncProgress) -> Unit
    )

    /** Own state on the target (live SELF row first; else a shadow whose owner R is a pending removal).
     *  Opens/refreshes/closes its own Realm; any thread. */
    fun getOwnReaction(targetMessageId: Long): OwnReaction?

    /** Inside the caller's transaction. Add: every SELF row on target -> shadowOf(R.id); then insert a new SELF row
     *  into target.emojiReactions. Removal: every SELF row on target with sameEmoji(emoji) -> shadowOf(R.id).
     *  Both: R.isEmojiReaction = true. */
    fun applyOwnPending(reactionMessage: Message, reaction: ParsedEmojiReaction, target: Message, realm: Realm)

    /** Inside the caller's transaction. SENT deletes the shadows of R; CANCELLED/FAILED delete every SELF row with
     *  reactionMessageId == R, then set those shadows' sender back to SELF_ADDRESS. */
    fun settleOwn(reactionMessageId: Long, settlement: ReactionLifecycle.Settlement, realm: Realm)
}
