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
import dev.octoshrimpy.quik.reaction.ReactionPolicy
import dev.octoshrimpy.quik.reaction.ReactionSendParams
import dev.octoshrimpy.quik.reaction.ReactionText
import dev.octoshrimpy.quik.reaction.ReactionToggle
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.EmojiReactionRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import dev.octoshrimpy.quik.repository.ParsedEmojiReaction
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Flowable
import javax.inject.Inject

/** Sends, removes or changes our own reaction on a message, or undoes a pending one (CONTRACT 14.7). */
class ToggleReaction @Inject constructor(
    private val conversationRepo: ConversationRepository,
    private val messageRepo: MessageRepository,
    private val reactionRepo: EmojiReactionRepository,
    private val prefs: Preferences,
) : Interactor<ToggleReaction.Params>() {

    data class Params(
        val threadId: Long,
        val targetMessageId: Long,
        val emoji: String,
        val stateSubId: Int?,          // state.subscription?.subscriptionId
        val activeSubIds: List<Int>,   // subscriptionManager.activeSubscriptionInfoList ids
        val groupSettingOn: Boolean,   // state.sendAsGroup (raw)
        val delayMs: Int,              // ReactionSendTiming.delayMs(...)
    )

    override fun buildObservable(params: Params): Flowable<*> = Flowable.fromCallable { run(params) }

    /** Synchronous; call on a background thread. */
    fun run(params: Params): ReactionOutcome = synchronized(ReactionLock) {
        if (!prefs.reactionsEnabled.get()) return ReactionOutcome.Refused(ReactionOutcome.Reason.DISABLED)

        val now = System.currentTimeMillis()
        val target = messageRepo.getUnmanagedMessage(params.targetMessageId)
        if (target == null || target.threadId != params.threadId ||
            !ReactionPolicy.canReact(true, ReactionPolicy.candidateOf(target), now)
        ) return ReactionOutcome.Refused(ReactionOutcome.Reason.NOT_ELIGIBLE)

        val recipients = conversationRepo.getConversation(params.threadId)
            ?.recipients?.map { it.address }.orEmpty()
        val threadLastSubId = messageRepo.getMessagesSync(params.threadId).lastOrNull()?.subId ?: -1
        val resolved = ReactionSendParams.resolve(
            params.stateSubId, threadLastSubId, params.activeSubIds, recipients, params.groupSettingOn
        )
        val ok = when (resolved) {
            is ReactionSendParams.Result.Refused -> return ReactionOutcome.Refused(resolved.reason)
            is ReactionSendParams.Result.Ok -> resolved
        }

        val steps = ReactionToggle.decide(reactionRepo.getOwnReaction(params.targetMessageId), params.emoji, now)

        var outcome: ReactionOutcome = ReactionOutcome.Refused(ReactionOutcome.Reason.NOT_ELIGIBLE)
        for (step in steps) {
            outcome = when (step) {
                is ReactionToggle.Step.CancelPending ->
                    if (messageRepo.cancelPendingReaction(step.reactionMessageId)) ReactionOutcome.Cancelled
                    else ReactionOutcome.TooLate

                is ReactionToggle.Step.Send -> {
                    val text = target.getText(false)
                    val body = ReactionText.build(step.emoji, text, step.isRemoval)
                    val quote = ReactionText.quoteFor(text)
                    if (body == null || quote == null) {
                        ReactionOutcome.Refused(ReactionOutcome.Reason.SEND_FAILED)
                    } else {
                        val sent = messageRepo.sendReaction(
                            ok.subId, ok.addresses, body,
                            ParsedEmojiReaction(step.emoji, quote, step.isRemoval),
                            params.targetMessageId, params.delayMs
                        )
                        if (sent.isNotEmpty()) ReactionOutcome.Sent(step.isRemoval, params.delayMs)
                        else ReactionOutcome.Refused(ReactionOutcome.Reason.SEND_FAILED)
                    }
                }
            }
        }

        conversationRepo.updateConversations(listOf(params.threadId))
        return outcome
    }
}
