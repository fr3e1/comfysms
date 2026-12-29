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
import dev.octoshrimpy.quik.media.MmsDownloadPolicy.Decision
import dev.octoshrimpy.quik.media.MmsDownloadPolicy.Outcome
import dev.octoshrimpy.quik.media.MmsDownloadPolicy.State
import timber.log.Timber

/** The provider's notification row of a message that isn't downloaded yet. */
data class IndRow(val messageType: Int, val status: Int, val expirySeconds: Long, val location: String)

/** Everything [DownloadCoordinator] does to the outside world; [contentId] is the notification row's id. */
interface DownloadEffects {
    /** Null only when the row is gone; throws when it can't be read. */
    fun row(contentId: Long): IndRow?
    fun setStatus(contentId: Long, status: Int)
    fun isWorkPending(contentId: Long): Boolean
    /** Replaces any pending work of this message. */
    fun schedule(contentId: Long, subId: Int, attempt: Int, stage: Int, delayMs: Long)
    fun cancelWork(contentId: Long)
    fun requestDownload(contentId: Long, subId: Int, attempt: Int, location: String)
    /** Shows the row in the app. Returns its thread, or null when the sender is blocked. */
    fun surface(contentId: Long): Long?
    fun notify(threadId: Long)
    fun isBlocked(contentId: Long): Boolean
    /** How often the body couldn't be parsed or stored, if that just happened; asking again gives null. */
    fun takeBadBodyCount(contentId: Long): Int?
    /** True once if the message just couldn't be stored for lack of space. */
    fun takeStorageFull(contentId: Long): Boolean
    fun removePlaceholder(contentId: Long)
    fun now(): Long
}

/** Download state machine: watchdog, retries, placeholder. The state lives in the provider and in WorkManager. */
class DownloadCoordinator(private val effects: DownloadEffects) {

    companion object {
        const val STAGE_SURFACE = 0
        const val STAGE_TIMEOUT = 1
        const val STAGE_RETRY = 2
        const val MAX_BAD_BODY_RETRIES = 2
        const val SURFACE_DELAY_MS = 30_000L
        const val TIMEOUT_DELAY_MS = 600_000L
    }

    fun onNotification(contentId: Long, subId: Int) {
        val row = rowOrForget(contentId) ?: return
        if (stateOf(row) == State.DOWNLOADING && effects.isWorkPending(contentId)) return
        start(contentId, subId, 1)
    }

    fun retry(contentId: Long, subId: Int) {
        val row = rowOrForget(contentId) ?: return
        if (stateOf(row) == State.FAILED) start(contentId, subId, 1, shown = true)
    }

    fun onWatchdog(contentId: Long, subId: Int, attempt: Int, stage: Int) {
        val row = rowOrForget(contentId) ?: return
        val downloading = stateOf(row) == State.DOWNLOADING
        when {
            stage == STAGE_RETRY -> start(contentId, subId, attempt + 1, shown = true)
            stage == STAGE_SURFACE && downloading -> {
                bestEffort("surface") { effects.surface(contentId) }
                effects.schedule(contentId, subId, attempt, STAGE_TIMEOUT, TIMEOUT_DELAY_MS)
            }
            stage == STAGE_TIMEOUT && downloading -> onDownloadFailed(contentId, subId, attempt, Outcome.TRANSIENT)
        }
    }

    fun onDownloadFailed(contentId: Long, subId: Int, attempt: Int, outcome: Outcome) {
        val row = rowOrForget(contentId) ?: return
        if (effects.takeStorageFull(contentId)) {
            waitForSpace(contentId, attempt, row)
            return
        }
        var decision = MmsDownloadPolicy.decide(attempt, effects.now(), row.expirySeconds * 1000, outcome)
        val badBodies = effects.takeBadBodyCount(contentId) ?: 0
        // neither a broken message nor a blocked sender is fetched over and over; a tap still retries
        if (decision is Decision.Retry && (badBodies > MAX_BAD_BODY_RETRIES || isBlocked(contentId)))
            decision = Decision.GiveUp(gone = false)
        when (decision) {
            is Decision.Retry -> {
                effects.setStatus(contentId, MmsDownloadPolicy.STATUS_FAILED)
                effects.schedule(contentId, subId, attempt, STAGE_RETRY, decision.delayMs)
            }
            is Decision.GiveUp -> {
                effects.setStatus(contentId,
                    if (decision.gone) MmsDownloadPolicy.STATUS_GONE else MmsDownloadPolicy.STATUS_FAILED)
                effects.cancelWork(contentId)
            }
        }
        bestEffort("surface") {
            val threadId = effects.surface(contentId)
            if (threadId != null && (attempt == 1 || decision is Decision.GiveUp)) effects.notify(threadId)
        }
    }

    /** The downloaded file is kept and stored later: no watchdog or retry may fetch it again meanwhile. */
    private fun waitForSpace(contentId: Long, attempt: Int, row: IndRow) {
        if (stateOf(row) != State.DOWNLOADING) return
        effects.setStatus(contentId, MmsDownloadPolicy.STATUS_FAILED)
        effects.cancelWork(contentId)
        bestEffort("surface") {
            val threadId = effects.surface(contentId)
            if (threadId != null && attempt == 1) effects.notify(threadId)
        }
    }

    /** The message is stored, or its notification row no longer exists. */
    fun forget(contentId: Long) {
        effects.cancelWork(contentId)
        effects.removePlaceholder(contentId)
    }

    /** [shown]: a failed placeholder is already on screen, so it must say "downloading" at once. */
    private fun start(contentId: Long, subId: Int, attempt: Int, shown: Boolean = false) {
        val row = rowOrForget(contentId) ?: return
        effects.setStatus(contentId, MmsDownloadPolicy.STATUS_DOWNLOADING)
        if (shown) bestEffort("surface") { effects.surface(contentId) }
        effects.schedule(contentId, subId, attempt, STAGE_SURFACE, SURFACE_DELAY_MS)
        try {
            effects.requestDownload(contentId, subId, attempt, row.location)
        } catch (e: Exception) {
            Timber.e("mms download $contentId not started: ${e.javaClass.simpleName}") // log-ok: exception class name
            onDownloadFailed(contentId, subId, attempt, Outcome.TRANSIENT)
        }
    }

    private fun rowOrForget(contentId: Long): IndRow? {
        val row = effects.row(contentId)
            ?.takeIf { it.messageType == MmsDownloadPolicy.TYPE_NOTIFICATION_IND }
        if (row == null) forget(contentId)
        return row
    }

    private fun isBlocked(contentId: Long): Boolean {
        var blocked = false
        bestEffort("block check") { blocked = effects.isBlocked(contentId) }
        return blocked
    }

    private fun stateOf(row: IndRow) = MmsDownloadPolicy.stateOf(row.messageType, row.status)

    /** Showing a failure must never stop the retries. */
    private fun bestEffort(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Timber.e("mms download $what failed: ${e.javaClass.simpleName}") // log-ok: exception class name
        }
    }
}
