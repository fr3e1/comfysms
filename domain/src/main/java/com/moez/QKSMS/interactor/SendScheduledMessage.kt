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
package dev.octoshrimpy.quik.interactor

import timber.log.Timber
import java.io.File
import io.reactivex.schedulers.Schedulers
import io.reactivex.Single
import dev.octoshrimpy.quik.util.tryOrNull
import dev.octoshrimpy.quik.util.FileUtils
import dev.octoshrimpy.quik.util.ScheduledSendState
import dev.octoshrimpy.quik.model.ScheduledMessage
import dev.octoshrimpy.quik.manager.NotificationManager
import android.content.Context
import android.net.Uri
import dev.octoshrimpy.quik.model.Attachment
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.reactivex.Flowable
import javax.inject.Inject

class SendScheduledMessage @Inject constructor(
    private val context: Context,
    private val scheduledMessageRepo: ScheduledMessageRepository,
    private val sendNewMessage: SendNewMessage,
    private val notificationManager: NotificationManager
) : Interactor<Long>() {

    companion object {
        /** Sends to each target in turn, one failure not stopping the others, and emits the recipients that failed. */
        fun sendEach(
            targets: List<List<String>>,
            send: (List<String>) -> Flowable<*>,
            onSent: (List<String>) -> Unit = {}
        ): Single<List<String>> =
            Flowable.fromIterable(targets)
                .concatMap { target ->
                    Flowable.defer { send(target) }
                        .subscribeOn(Schedulers.io()) // preparing media must never run on the main thread
                        .ignoreElements()
                        .observeOn(Schedulers.io())
                        .doOnComplete { tryOrNull(true) { onSent(target) } }
                        .toSingleDefault(emptyList<String>())
                        .onErrorReturn { error ->
                            Timber.w(error)
                            target
                        }
                        .toFlowable()
                }
                .toList()
                .map { it.flatten() }
    }

    private val state get() = ScheduledSendState(scheduledMessageRepo, context.filesDir)

    /**
     * For automatic senders: true when [id] must wait for the user. Reports a send that was cut short, once.
     */
    fun holdBack(id: Long): Boolean {
        val held = state.holdBack(id)
        if (held == ScheduledSendState.Held.INTERRUPTED)
            tryOrNull(true) { notificationManager.notifyScheduledFailed(id) }
        return held != ScheduledSendState.Held.NO
    }

    /** Sends now, held or not: callers that act without the user check [holdBack] first. */
    override fun buildObservable(params: Long): Flowable<*> =
        // a second sender finds the message taken
        Flowable.defer { Flowable.fromIterable(listOfNotNull(state.begin(params))) }
            .subscribeOn(Schedulers.io())
            .concatMap(::send)

    private fun send(message: ScheduledMessage): Flowable<*> {
        val recipients = message.recipients.toList()
        val targets = if (message.sendAsGroup) listOf(recipients) else recipients.map { listOf(it) }
        val attachments = message.attachments.toList()
        val remaining = recipients.toMutableList()

        return sendEach(
            targets,
            send = { target ->
                sendNewMessage.buildObservable(
                    SendNewMessage.Params(
                        message.subId, 0, target, message.body, message.sendAsGroup,
                        attachments.map { Attachment(context, Uri.parse(it)) },
                        keepFiles = true
                    )
                )
            },
            onSent = { target ->
                target.forEach { remaining.remove(it) }
                if (remaining.isNotEmpty()) state.progress(message, remaining)
            }
        )
            .observeOn(Schedulers.io())
            .doOnSuccess { failed ->
                tryOrNull(true) {
                    if (state.finish(message, failed)) notificationManager.notifyScheduledFailed(message.id)
                    else if (failed.isEmpty()) deleteFiles(attachments)
                }
            }
            .toFlowable()
    }

    private fun deleteFiles(attachments: List<String>) {
        FileUtils.deleteCopies(
            attachments.map(Uri::parse).filter { it.scheme == "file" }.mapNotNull { it.path?.let(::File) }
        )
    }

}
