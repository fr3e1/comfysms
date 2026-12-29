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

import java.io.File
import dev.octoshrimpy.quik.util.ScheduledFiles
import dev.octoshrimpy.quik.util.ScheduledSendState
import android.content.Context
import android.net.Uri
import dev.octoshrimpy.quik.extensions.getName
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import dev.octoshrimpy.quik.util.FileUtils
import io.reactivex.Flowable
import io.realm.RealmList
import dev.octoshrimpy.quik.util.FileNames
import java.util.UUID
import javax.inject.Inject

class AddScheduledMessage @Inject constructor(
    private val scheduledMessageRepo: ScheduledMessageRepository,
    private val updateScheduledMessageAlarms: UpdateScheduledMessageAlarms,
    private val context: Context,
) : Interactor<AddScheduledMessage.Params>() {
    data class Params(
        val date: Long,
        val subId: Int,
        val recipients: List<String>,
        val sendAsGroup: Boolean,
        val body: String,
        val attachments: List<Uri>,
        val conversationId: Long
    )

    override fun buildObservable(params: Params): Flowable<*> =
        Flowable.fromCallable { save(params) }
            .flatMap {
                // the message is saved: a problem arming alarms must not be reported as "not scheduled"
                Flowable.defer { updateScheduledMessageAlarms.buildObservable(Unit) }
                    .cast(Any::class.java)
                    .onErrorResumeNext(Flowable.empty())
            }

    /** Saves the message with its own copies of the attachments, or nothing at all. */
    private fun save(params: Params) {
        // saved first without attachments: the id names the directory they are copied into
        val message = synchronized(ScheduledSendState.LOCK) {
            scheduledMessageRepo.saveScheduledMessage(
                params.date,
                params.subId,
                params.recipients,
                params.sendAsGroup,
                params.body,
                listOf(),
                params.conversationId
            ).also { // a marker left under this id belongs to an older message
                ScheduledSendState(scheduledMessageRepo, context.filesDir).release(it.id)
            }
        }
        val copies = mutableListOf<File>()
        try {
            params.attachments.forEach { uri ->
                // files dir, so not deleted if the app cache is wiped by the user
                val target = File(
                    context.filesDir,
                    "${ScheduledFiles.dirName(message.id)}/${UUID.randomUUID()}/${FileNames.sanitize(uri.getName(context))}"
                )
                copies.add(target)
                FileUtils.copyChecked({ context.contentResolver.openInputStream(uri) }, target)
            }
            message.attachments = RealmList(*copies.map { Uri.fromFile(it).toString() }.toTypedArray())
            scheduledMessageRepo.updateScheduledMessage(message)
        } catch (e: Throwable) {
            FileUtils.deleteCopies(copies)
            scheduledMessageRepo.claimScheduledMessage(message.id) // removes the row right away
            throw e
        }
    }
}
