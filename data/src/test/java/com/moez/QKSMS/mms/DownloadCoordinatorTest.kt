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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadCoordinatorTest {

    private class Fake : DownloadEffects {
        var row: IndRow? = IndRow(130, 0, 0, "http://mmsc/1")
        var pending = false
        var work: Triple<Int, Int, Long>? = null // attempt, stage, delay
        var thread: Long? = 7L
        var downloadError: Exception? = null
        var surfaceError: Exception? = null
        var time = 1_000_000L
        val downloads = mutableListOf<Int>()
        val notified = mutableListOf<Long>()
        val removed = mutableListOf<Long>()
        var surfaced = 0

        override fun row(contentId: Long) = row
        override fun setStatus(contentId: Long, status: Int) {
            row = row!!.copy(status = status)
        }
        override fun isWorkPending(contentId: Long) = pending
        override fun schedule(contentId: Long, subId: Int, attempt: Int, stage: Int, delayMs: Long) {
            work = Triple(attempt, stage, delayMs)
        }
        override fun cancelWork(contentId: Long) {
            work = null
        }
        override fun requestDownload(contentId: Long, subId: Int, attempt: Int, location: String) {
            downloadError?.let { throw it }
            downloads += attempt
        }
        override fun surface(contentId: Long): Long? {
            surfaceError?.let { throw it }
            surfaced++
            return thread
        }
        override fun notify(threadId: Long) {
            notified += threadId
        }
        override fun removePlaceholder(contentId: Long) {
            removed += contentId
        }
        override fun now() = time
        var blocked = false
        var badBodies: Int? = null
        override fun isBlocked(contentId: Long) = blocked
        override fun takeBadBodyCount(contentId: Long) = badBodies.also { badBodies = null }
        var storageFull = false
        override fun takeStorageFull(contentId: Long) = storageFull.also { storageFull = false }
    }

    private val fake = Fake()
    private val coordinator = DownloadCoordinator(fake)
    private val status get() = fake.row!!.status

    @Test fun newNotificationDownloadsWithAWatchdog() {
        coordinator.onNotification(1, 0)
        assertEquals(listOf(1), fake.downloads)
        assertEquals(MmsDownloadPolicy.STATUS_DOWNLOADING, status)
        assertEquals(Triple(1, 0, 30_000L), fake.work)
    }

    @Test fun repeatedPushDoesNotDownloadTwiceWhileRunning() {
        coordinator.onNotification(1, 0)
        fake.pending = true
        coordinator.onNotification(1, 0)
        assertEquals(listOf(1), fake.downloads)
    }

    @Test fun repeatedPushRestartsADownloadWithoutWork() {
        coordinator.onNotification(1, 0)
        coordinator.onNotification(1, 0)
        assertEquals(listOf(1, 1), fake.downloads)
    }

    @Test fun downloadThatCannotStartIsRetriedAndShown() {
        fake.downloadError = IllegalStateException()
        coordinator.onNotification(1, 0)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        assertEquals(Triple(1, DownloadCoordinator.STAGE_RETRY, 60_000L), fake.work)
        assertEquals(listOf(7L), fake.notified)
    }

    @Test fun surfaceStageShowsThenArmsTheTimeout() {
        coordinator.onNotification(1, 0)
        coordinator.onWatchdog(1, 0, 1, DownloadCoordinator.STAGE_SURFACE)
        assertEquals(1, fake.surfaced)
        assertEquals(Triple(1, 1, 600_000L), fake.work)
    }

    @Test fun silentDownloadTimesOut() {
        coordinator.onNotification(1, 0)
        coordinator.onWatchdog(1, 0, 1, DownloadCoordinator.STAGE_TIMEOUT)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        assertEquals(DownloadCoordinator.STAGE_RETRY, fake.work!!.second)
    }

    @Test fun retryStageStartsTheNextAttempt() {
        coordinator.onNotification(1, 0)
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        coordinator.onWatchdog(1, 0, 1, DownloadCoordinator.STAGE_RETRY)
        assertEquals(listOf(1, 2), fake.downloads)
    }

    @Test fun aRetryShowsDownloadingAtOnceButANewMessageStaysQuiet() {
        coordinator.onNotification(1, 0)
        assertEquals(0, fake.surfaced)
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertEquals(1, fake.surfaced)
        coordinator.retry(1, 0)
        assertEquals(2, fake.surfaced)
        assertEquals(MmsDownloadPolicy.STATUS_DOWNLOADING, status)
    }

    @Test fun surfaceFailureDoesNotStopRetries() {
        fake.surfaceError = IllegalStateException()
        coordinator.onNotification(1, 0)
        coordinator.onWatchdog(1, 0, 1, DownloadCoordinator.STAGE_SURFACE)
        assertEquals(DownloadCoordinator.STAGE_TIMEOUT, fake.work!!.second)
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertEquals(DownloadCoordinator.STAGE_RETRY, fake.work!!.second)
    }

    @Test fun laterRetriesDoNotNotifyAgain() {
        coordinator.onDownloadFailed(1, 0, 2, Outcome.TRANSIENT)
        assertEquals(emptyList<Long>(), fake.notified)
    }

    @Test fun permanentFailureIsGoneAndNotified() {
        coordinator.onDownloadFailed(1, 0, 3, Outcome.PERMANENT)
        assertEquals(MmsDownloadPolicy.STATUS_GONE, status)
        assertNull(fake.work)
        assertEquals(listOf(7L), fake.notified)
    }

    @Test fun lastAttemptStaysTappable() {
        coordinator.onDownloadFailed(1, 0, MmsDownloadPolicy.MAX_ATTEMPTS, Outcome.TRANSIENT)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        assertNull(fake.work)
    }

    @Test fun expiryIsInSeconds() {
        fake.row = IndRow(130, 0, 999, "http://mmsc/1")
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertEquals(MmsDownloadPolicy.STATUS_GONE, status)
    }

    @Test fun unusableBodyIsRetriedTwiceThenWaitsForATap() {
        for (failures in 1..2) {
            fake.badBodies = failures
            coordinator.onDownloadFailed(1, 0, failures, Outcome.TRANSIENT)
            assertEquals(DownloadCoordinator.STAGE_RETRY, fake.work!!.second)
        }
        fake.badBodies = 3
        coordinator.onDownloadFailed(1, 0, 3, Outcome.TRANSIENT)
        assertNull(fake.work)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        coordinator.retry(1, 0)
        assertEquals(listOf(1), fake.downloads)
    }

    @Test fun networkFailuresKeepTheNormalPolicyAfterBadBodies() {
        coordinator.onDownloadFailed(1, 0, 7, Outcome.TRANSIENT)
        assertEquals(DownloadCoordinator.STAGE_RETRY, fake.work!!.second)
    }

    @Test fun fullStorageStopsTheWatchdogWithoutANewDownload() {
        coordinator.onNotification(1, 0)
        fake.storageFull = true
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        assertNull(fake.work)
        fake.storageFull = true
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertEquals(listOf(7L), fake.notified)
        assertEquals(listOf(1), fake.downloads)
    }

    @Test fun blockedSenderIsNotFetchedAgain() {
        fake.blocked = true
        fake.thread = null
        coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT)
        assertNull(fake.work)
        assertEquals(MmsDownloadPolicy.STATUS_FAILED, status)
        assertEquals(emptyList<Long>(), fake.notified)
    }

    @Test fun tapRetriesOnlyAFailedDownload() {
        fake.row = fake.row!!.copy(status = MmsDownloadPolicy.STATUS_GONE)
        coordinator.retry(1, 0)
        fake.row = fake.row!!.copy(status = MmsDownloadPolicy.STATUS_DOWNLOADING)
        coordinator.retry(1, 0)
        assertEquals(emptyList<Int>(), fake.downloads)
        fake.row = fake.row!!.copy(status = MmsDownloadPolicy.STATUS_FAILED)
        coordinator.retry(1, 0)
        assertEquals(listOf(1), fake.downloads)
    }

    @Test fun vanishedRowCancelsWorkAndRemovesThePlaceholder() {
        for (call in listOf<() -> Unit>(
            { coordinator.onNotification(1, 0) },
            { coordinator.retry(1, 0) },
            { coordinator.onWatchdog(1, 0, 1, DownloadCoordinator.STAGE_RETRY) },
            { coordinator.onDownloadFailed(1, 0, 1, Outcome.TRANSIENT) }
        )) {
            fake.row = null
            fake.work = Triple(1, 0, 0L)
            call()
            assertNull(fake.work)
        }
        assertEquals(listOf(1L, 1L, 1L, 1L), fake.removed)
        assertEquals(emptyList<Int>(), fake.downloads)
    }
}
