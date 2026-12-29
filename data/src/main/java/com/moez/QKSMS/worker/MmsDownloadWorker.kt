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

import android.content.Context
import androidx.core.net.toUri
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import timber.log.Timber
import javax.inject.Inject

/** Timed retry or watchdog of an MMS download. */
class MmsDownloadWorker(appContext: Context, workerParams: WorkerParameters)
    : Worker(appContext, workerParams) {

    companion object {
        const val INPUT_URI = "uri"
        const val INPUT_SUB_ID = "subId"
        const val INPUT_ATTEMPT = "attempt"
        const val INPUT_STAGE = "stage"
        private const val MAX_RUNS = 5
    }

    @Inject lateinit var downloads: MmsDownloadManager

    override fun doWork(): Result {
        val uri = inputData.getString(INPUT_URI) ?: return Result.failure()
        return try {
            downloads.onWatchdog(
                uri.toUri(),
                inputData.getInt(INPUT_SUB_ID, -1),
                inputData.getInt(INPUT_ATTEMPT, 1),
                inputData.getInt(INPUT_STAGE, 0)
            )
            Result.success()
        } catch (e: Exception) {
            Timber.e("mms download timer failed: ${e.javaClass.simpleName}") // log-ok: exception class name
            if (runAttemptCount < MAX_RUNS - 1) Result.retry() else Result.failure()
        }
    }
}
