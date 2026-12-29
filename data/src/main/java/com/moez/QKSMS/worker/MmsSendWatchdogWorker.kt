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
package dev.octoshrimpy.quik.worker

import timber.log.Timber
import java.util.concurrent.TimeUnit
import dev.octoshrimpy.quik.media.MmsSendError
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequest
import androidx.work.ExistingWorkPolicy
import androidx.work.Data
import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.octoshrimpy.quik.interactor.MarkFailed
import dev.octoshrimpy.quik.repository.MessageRepository
import javax.inject.Inject

/** Fails a send whose result never arrived; nothing schedules it yet. */
class MmsSendWatchdogWorker(appContext: Context, workerParams: WorkerParameters)
    : Worker(appContext, workerParams) {

    companion object {
        const val TIMEOUT_MS = 15 * 60 * 1000L
        private const val KEY_MESSAGE_ID = "messageId"

        private fun workName(messageId: Long) = "mms-send-$messageId"

        /** Fails the message if it is still sending after [delayMs]; replaces an earlier watchdog for it. */
        fun schedule(context: Context, messageId: Long, delayMs: Long) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                workName(messageId),
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequest.Builder(MmsSendWatchdogWorker::class.java)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(Data.Builder().putLong(KEY_MESSAGE_ID, messageId).build())
                    .build()
            )
        }

        /**
         * Sends the per-recipient copies of a message: all are watched and the original is closed before the first
         * one is handed over, so none stays "sending" if the process dies part way.
         */
        fun <M> watchAllThenHandOver(
            copies: List<M>, watch: (M) -> Unit, closeOriginal: () -> Unit, handOver: (M) -> Unit
        ) {
            copies.forEach(watch)
            closeOriginal()
            copies.forEach(handOver)
        }

        fun cancel(context: Context, messageId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(messageId))
        }
    }

    @Inject lateinit var markFailed: MarkFailed
    @Inject lateinit var messageRepo: MessageRepository

    override fun doWork(): Result {
        val messageId = inputData.getLong(KEY_MESSAGE_ID, 0)
        if (messageRepo.getUnmanagedMessage(messageId)?.isSending() == true) {
            Timber.w("message id $messageId timed out")
            // marks the message failed and notifies
            markFailed.buildObservable(MarkFailed.Params(messageId, MmsSendError.CODE_TIMEOUT)).blockingSubscribe()
        }
        return Result.success()
    }
}
