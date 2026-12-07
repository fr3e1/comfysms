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
package dev.octoshrimpy.quik.interactor

import dev.octoshrimpy.quik.reaction.ReactionLock
import dev.octoshrimpy.quik.reaction.ReactionOutcome
import dev.octoshrimpy.quik.reaction.ReactionToggle
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.EmojiReactionRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import io.reactivex.Flowable
import javax.inject.Inject

/** Undo for the Snackbar: withdraws our reaction on a message while it is still inside its send delay. */
class CancelPendingReaction @Inject constructor(
    private val conversationRepo: ConversationRepository,
    private val messageRepo: MessageRepository,
    private val reactionRepo: EmojiReactionRepository,
) : Interactor<CancelPendingReaction.Params>() {

    data class Params(val targetMessageId: Long)

    override fun buildObservable(params: Params): Flowable<*> = Flowable.fromCallable { run(params) }

    fun run(params: Params): ReactionOutcome = synchronized(ReactionLock) {
        val own = reactionRepo.getOwnReaction(params.targetMessageId)
        val outcome =
            if (own != null && ReactionToggle.isPending(own, System.currentTimeMillis()) &&
                messageRepo.cancelPendingReaction(own.reactionMessageId)
            ) ReactionOutcome.Cancelled
            else ReactionOutcome.TooLate

        messageRepo.getUnmanagedMessage(params.targetMessageId)?.threadId
            ?.let { conversationRepo.updateConversations(listOf(it)) }
        return outcome
    }
}
