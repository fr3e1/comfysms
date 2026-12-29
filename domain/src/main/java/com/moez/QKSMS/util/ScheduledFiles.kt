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
package dev.octoshrimpy.quik.util

import dev.octoshrimpy.quik.model.ScheduledMessage
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.realm.RealmList
import java.io.File
import timber.log.Timber

/** Names of the directories under filesDir that hold a scheduled message's attachments. */
object ScheduledFiles {
    // older versions added a second dash
    private val DIR_NAME = Regex("${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}-?([0-9]+)")

    fun dirName(id: Long): String = "${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}$id"

    /** The scheduled message id of a directory called [name], or null when it isn't one. */
    fun parseId(name: String): Long? = DIR_NAME.matchEntire(name)?.groupValues?.get(1)?.toLongOrNull()

    fun allNames(id: Long): List<String> = listOf(dirName(id), "${Constants.SCHEDULED_MESSAGE_FILE_PREFIX}-$id")
}

/**
 * A scheduled message keeps its row while it is being sent, listing the recipients still to do, and is "held" from
 * then on: a marker in its directory stops every automatic send. So a send cut short by process death, or one that
 * failed, stays in the scheduled list and only goes out again when the user says "send now".
 */
class ScheduledSendState(
    private val repo: ScheduledMessageRepository,
    private val filesDir: File,
    private val inFlight: MutableSet<Long> = processInFlight
) {
    enum class Held { NO, YES, INTERRUPTED }

    companion object {
        /** Guards the row and marker changes; also held while a new row takes an id. */
        val LOCK = Any()
        private val processInFlight = mutableSetOf<Long>()
        private const val MARKER = ".held"
        private const val REPORTED = "reported"
    }

    /** Takes the message for sending, or null when it is gone or already being sent. */
    fun begin(id: Long): ScheduledMessage? = synchronized(LOCK) {
        if (id in inFlight) return null
        // the claim is what makes a single sender; the row goes straight back so a death can't lose it
        val message = repo.claimScheduledMessage(id) ?: return null
        mark(id, "")
        repo.updateScheduledMessage(message)
        inFlight.add(id)
        message
    }

    /**
     * Removes the row of [id] and passes it to [open] for editing. Returns false, leaving it alone, while it is being
     * sent: the edited copy would reach the same people again. The row is kept if [open] fails.
     */
    fun edit(id: Long, open: (ScheduledMessage) -> Unit): Boolean = synchronized(LOCK) {
        if (id in inFlight) return false
        repo.claimScheduledMessage(id)?.let { message ->
            try {
                open(message)
            } catch (e: Exception) {
                repo.updateScheduledMessage(message)
                Timber.e(e, "scheduled message $id not opened for editing")
            }
        }
        true
    }

    /** Records that only [remaining] still have to get [message]. */
    fun progress(message: ScheduledMessage, remaining: List<String>) {
        synchronized(LOCK) { rewrite(message, remaining) }
    }

    /** Ends a send. Returns true when the message is kept because [failed] did not get it. */
    fun finish(message: ScheduledMessage, failed: List<String>): Boolean = synchronized(LOCK) {
        inFlight.remove(message.id)
        val kept = rewrite(message, failed)
        if (kept) mark(message.id, REPORTED)
        kept
    }

    /**
     * Whether automatic senders must leave [id] alone. [Held.INTERRUPTED] is returned once, for a send that never
     * finished, so that it can be reported.
     */
    fun holdBack(id: Long): Held = synchronized(LOCK) {
        val marker = marker(id)
        when {
            !marker.exists() -> Held.NO
            id in inFlight || marker.readText() == REPORTED -> Held.YES
            else -> {
                mark(id, REPORTED)
                Held.INTERRUPTED
            }
        }
    }

    fun release(id: Long) {
        synchronized(LOCK) {
            val marker = marker(id)
            marker.delete()
            marker.parentFile?.delete() // only goes when empty
        }
    }

    /** Updates the row, or removes it when nobody is [remaining]. Returns whether it is still there for them. */
    private fun rewrite(message: ScheduledMessage, remaining: List<String>): Boolean {
        val row = repo.claimScheduledMessage(message.id) ?: return false // deleted by the user meanwhile
        if (row.date != message.date || row.body != message.body || row.conversationId != message.conversationId) {
            repo.updateScheduledMessage(row) // the id now belongs to a newer message
            return false
        }
        if (remaining.isEmpty()) {
            release(message.id)
            return false
        }
        repo.updateScheduledMessage(row.copy(recipients = RealmList(*remaining.toTypedArray())))
        return true
    }

    private fun marker(id: Long) = File(filesDir, "${ScheduledFiles.dirName(id)}/$MARKER")

    private fun mark(id: Long, content: String) {
        tryOrNull(true) {
            val marker = marker(id)
            marker.parentFile?.mkdirs()
            marker.writeText(content)
        }
    }
}
