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
import java.util.UUID
import java.io.File
import io.reactivex.schedulers.Schedulers
import io.reactivex.Single
import dev.octoshrimpy.quik.util.tryOrNull
import dev.octoshrimpy.quik.util.ScheduledFiles
import dev.octoshrimpy.quik.util.FileUtils
import dev.octoshrimpy.quik.model.ScheduledMessage
import dev.octoshrimpy.quik.manager.NotificationManager
import android.content.Context
import android.net.Uri
import dev.octoshrimpy.quik.model.Attachment
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.reactivex.Flowable
import io.realm.RealmList
import javax.inject.Inject

class SendScheduledMessage @Inject constructor(
    private val context: Context,
    private val scheduledMessageRepo: ScheduledMessageRepository,
    private val sendNewMessage: SendNewMessage,
    private val notificationManager: NotificationManager
) : Interactor<Long>() {

    companion object {
        /** Sends to each target in turn, one failure not stopping the others, and emits the recipients that failed. */
        fun sendEach(targets: List<List<String>>, send: (List<String>) -> Flowable<*>): Single<List<String>> =
            Flowable.fromIterable(targets)
                .concatMap { target ->
                    Flowable.defer { send(target) }
                        .subscribeOn(Schedulers.io()) // preparing media must never run on the main thread
                        .ignoreElements()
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

    override fun buildObservable(params: Long): Flowable<*> =
        // claim first: a second sender finds nothing
        Flowable.defer { Flowable.fromIterable(listOfNotNull(scheduledMessageRepo.claimScheduledMessage(params))) }
            .subscribeOn(Schedulers.io())
            .concatMap(::send)

    private fun send(message: ScheduledMessage): Flowable<*> {
        val recipients = message.recipients.toList()
        val targets = if (message.sendAsGroup) listOf(recipients) else recipients.map { listOf(it) }
        val attachments = message.attachments.toList()

        return sendEach(targets) { target ->
            sendNewMessage.buildObservable(
                SendNewMessage.Params(
                    message.subId, 0, target, message.body, message.sendAsGroup,
                    attachments.map { Attachment(context, Uri.parse(it)) },
                    keepFiles = true
                )
            )
        }
            .observeOn(Schedulers.io())
            .doOnSuccess { failed ->
                if (failed.isEmpty()) deleteFiles(attachments) else keepUnsent(message, failed)
            }
            .toFlowable()
    }

    private fun deleteFiles(attachments: List<String>) {
        tryOrNull(true) {
            FileUtils.deleteCopies(
                attachments.map(Uri::parse).filter { it.scheme == "file" }.mapNotNull { it.path?.let(::File) }
            )
        }
    }

    /** Puts the message back for the recipients that didn't get it, and says so. */
    private fun keepUnsent(message: ScheduledMessage, failed: List<String>) {
        var id = message.id
        tryOrNull(true) {
            if (id !in scheduledMessageRepo.getAllScheduledMessageIdsSnapshot()) {
                scheduledMessageRepo.updateScheduledMessage(
                    message.copy(recipients = RealmList(*failed.toTypedArray()))
                )
            } else {
                // another message took the id while this one was sending: keep both, each with its own files
                val row = scheduledMessageRepo.saveScheduledMessage(
                    message.date, message.subId, failed, message.sendAsGroup, message.body,
                    message.attachments.toList(), message.conversationId
                )
                id = row.id
                row.attachments = RealmList(*message.attachments.map { move(it, row.id) }.toTypedArray())
                scheduledMessageRepo.updateScheduledMessage(row)
            }
        }
        tryOrNull(true) { notificationManager.notifyScheduledFailed(id) }
    }

    /** Moves a copied attachment into the directory of [id]; returns the old location if that isn't possible. */
    private fun move(attachment: String, id: Long): String {
        val source = Uri.parse(attachment).takeIf { it.scheme == "file" }?.path?.let(::File) ?: return attachment
        val target = File(context.filesDir, "${ScheduledFiles.dirName(id)}/${UUID.randomUUID()}/${source.name}")
        target.parentFile?.mkdirs()
        return if (source.renameTo(target)) Uri.fromFile(target).toString() else attachment
    }

}
