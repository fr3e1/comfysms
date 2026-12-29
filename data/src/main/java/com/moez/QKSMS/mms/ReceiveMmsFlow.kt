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
package dev.octoshrimpy.quik.mms

import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.media.MmsDownloadPolicy.Outcome
import timber.log.Timber
import java.io.IOException

/** What a downloaded m-retrieve-conf holds; [hasContent] means it has a part other than SMIL. */
data class Retrieved(val retrieveStatus: Int, val hasContent: Boolean)

/**
 * Order of work on a download result. The file is deleted last, and the MMSC is only acknowledged after the message
 * is stored, so a message can't be lost by a failure or by the process dying in between.
 */
class ReceiveMmsFlow<M : Any>(private val steps: Steps<M>) {

    interface Steps<M : Any> {
        /** Null when the file is missing or empty; throws when its content can't be parsed. */
        fun read(): Retrieved?
        /** Called before [downloadFailed] when a body arrived but can't be parsed or stored. */
        fun badBody()
        /** Whether there is too little space to store the message. */
        fun isStorageFull(): Boolean
        /** The file is kept to be stored later: show that, and don't download again meanwhile. */
        fun waitForSpace()
        /** The provider id of the stored message (new or already there), or null when it couldn't be stored. */
        fun store(): Long?
        fun sync(id: Long): M?
        fun onStored()
        fun acknowledge()
        fun deliver(message: M)
        fun downloadFailed(outcome: Outcome)
        fun deleteFile()
    }

    companion object {
        const val MAX_RUNS = 3
        private const val STATUS_ABSENT = 0
        private const val STATUS_OK = 0x80
    }

    enum class Status { DONE, RETRY }

    /** [previousRuns] is how many times this work has already run. */
    fun run(resultCode: Int, previousRuns: Int): Status {
        val result = MmsDownloadPolicy.outcomeOfResult(resultCode)
        if (result != Outcome.OK) return fail(result)

        val retrieved = try {
            steps.read()
        } catch (e: IOException) {
            log("read", e)
            null
        } catch (t: Throwable) { // also OutOfMemoryError and StackOverflowError
            log("parse", t)
            attempt("count") { steps.badBody() }
            null
        } ?: return fail(Outcome.TRANSIENT)
        // an accepted message is stored even without parts (subject only, or empty): retrying would lose it
        val accepted = retrieved.retrieveStatus == STATUS_ABSENT || retrieved.retrieveStatus == STATUS_OK
        if (!retrieved.hasContent && !accepted)
            return fail(MmsDownloadPolicy.outcomeOfRetrieve(retrieved.retrieveStatus, false))

        val lastRun = previousRuns >= MAX_RUNS - 1
        val id = attempt("store") { steps.store() } ?: return notStored(previousRuns)

        val message = attempt("sync") { steps.sync(id) }
        if (message == null && !lastRun) return Status.RETRY

        attempt("cleanup") { steps.onStored() }
        attempt("acknowledge") { steps.acknowledge() }
        if (message != null) attempt("deliver") { steps.deliver(message) }
        steps.deleteFile()
        return Status.DONE
    }

    private fun notStored(previousRuns: Int): Status {
        // a full disk says nothing about the message: keep it for as long as a download would be retried
        if (attempt("space check") { steps.isStorageFull() } == true) {
            if (previousRuns >= MmsDownloadPolicy.MAX_ATTEMPTS - 1) return fail(Outcome.TRANSIENT)
            attempt("wait") { steps.waitForSpace() }
            return Status.RETRY
        }
        if (previousRuns < MAX_RUNS - 1) return Status.RETRY
        attempt("count") { steps.badBody() }
        return fail(Outcome.TRANSIENT)
    }

    private fun fail(outcome: Outcome): Status {
        steps.downloadFailed(outcome)
        steps.deleteFile()
        return Status.DONE
    }

    private fun <T> attempt(what: String, block: () -> T): T? = try {
        block()
    } catch (t: Throwable) { // an Error must not skip the cleanup either
        log(what, t)
        null
    }

    private fun log(what: String, t: Throwable) {
        Timber.e("mms receive: $what failed: ${t.javaClass.simpleName}") // log-ok: exception class name
    }
}
