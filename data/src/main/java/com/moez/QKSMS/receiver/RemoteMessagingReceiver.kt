/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.receiver

import timber.log.Timber
import dev.octoshrimpy.quik.manager.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import dagger.android.AndroidInjection
import dev.octoshrimpy.quik.compat.SubscriptionManagerCompat
import dev.octoshrimpy.quik.interactor.MarkRead
import dev.octoshrimpy.quik.interactor.SendNewMessage
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import javax.inject.Inject

class RemoteMessagingReceiver : BroadcastReceiver() {
    @Inject lateinit var conversationRepo: ConversationRepository
    @Inject lateinit var markRead: MarkRead
    @Inject lateinit var messageRepo: MessageRepository
    @Inject lateinit var notificationManager: NotificationManager
    @Inject lateinit var sendNewMessage: SendNewMessage
    @Inject lateinit var subscriptionManager: SubscriptionManagerCompat

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        val remoteInput = RemoteInput.getResultsFromIntent(intent) ?: return
        // The thread id travels in the PendingIntent data URI (comfysms-reply://<threadId>), not in an extra
        val threadId = intent.data?.takeIf { it.scheme == "comfysms-reply" }?.authority?.toLongOrNull() ?: return

        markRead.execute(listOf(threadId))

        val lastMessage = messageRepo.getMessages(threadId).lastOrNull()
        val conversation = conversationRepo.getConversation(threadId)

        val addresses = conversation?.recipients?.map { it.address }
        val body = remoteInput.getCharSequence("body")?.toString()
        if (addresses == null || body == null) {
            Timber.e("no conversation or text for the reply in thread $threadId")
            return
        }
        val subId = subscriptionManager.activeSubscriptionInfoList
            .firstOrNull { it.subscriptionId == lastMessage?.subId }
            ?.subscriptionId ?: -1

        val pendingRepository = goAsync()
        sendNewMessage.executeWithResult(
            SendNewMessage.Params(subId, 0, addresses, body, conversation.sendAsGroup),
            { pendingRepository.finish() },
            {
                keepUnsentReply(conversationRepo, notificationManager, threadId, body)
                pendingRepository.finish()
            }
        )
    }
}

/** The draft holding both texts: an unsent reply never replaces what was already typed. */
internal fun mergedDraft(draft: String?, reply: String): String =
    if (draft.isNullOrEmpty()) reply else "$draft\n$reply"

/** A reply that could not be stored as a message is added to the thread's draft and reported. */
internal fun keepUnsentReply(
    conversationRepo: ConversationRepository,
    notificationManager: NotificationManager,
    threadId: Long,
    body: String
) {
    try {
        conversationRepo.saveDraft(threadId, mergedDraft(conversationRepo.getConversation(threadId)?.draft, body))
        notificationManager.notifyReplyFailed(threadId)
    } catch (e: Exception) {
        Timber.e(e, "couldn't keep the unsent reply for thread $threadId")
    }
}
