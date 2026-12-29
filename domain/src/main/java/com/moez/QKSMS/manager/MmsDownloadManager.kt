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
package dev.octoshrimpy.quik.manager

import android.net.Uri
import dev.octoshrimpy.quik.media.MmsDownloadPolicy

/** Drives the download of received MMS: retries, placeholders and user-visible failures. */
interface MmsDownloadManager {
    /** A new or repeated push whose notification row is already stored. */
    fun onNotification(indUri: Uri, subId: Int)

    /** User tap; no-op unless the message is FAILED or DOWNLOADING. */
    fun retryNow(messageId: Long)

    fun onDownloadFailed(indUri: Uri, subId: Int, attempt: Int, outcome: MmsDownloadPolicy.Outcome)

    /** The message was stored: cancel pending work and remove the placeholder. */
    fun onDownloadStored(indContentId: Long)

    fun onWatchdog(indUri: Uri, subId: Int, attempt: Int, stage: Int)
}
