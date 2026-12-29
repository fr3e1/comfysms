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
package dev.octoshrimpy.quik.media

import android.net.Uri
import dev.octoshrimpy.quik.model.Attachment
import io.reactivex.Observable

/** Turns picked attachments into files small enough for one MMS. */
interface MediaPreparer {
    /** Cold. Runs on the subscriber's thread, emits Progress*, then exactly one Ready or Failed, then completes.
     *  Never calls onError. Disposing cancels work and deletes partial files. */
    fun prepare(request: MediaPrepareRequest): Observable<MediaPrepareEvent>
}

data class MediaPrepareRequest(
    val subId: Int,
    val recipientCount: Int,
    val body: String,
    val attachments: List<Attachment>
)

sealed class MediaPrepareEvent {
    data class Progress(val index: Int, val count: Int, val isVideo: Boolean, val percent: Int) : MediaPrepareEvent()
    data class Ready(val items: List<PreparedMedia>, val gifBecameStill: Boolean) : MediaPrepareEvent()
    data class Failed(val problem: MediaProblem) : MediaPrepareEvent()
}

data class PreparedMedia(val uri: Uri, val mimeType: String, val fileName: String, val sizeBytes: Long)

sealed class MediaProblem {
    /** Gone, no permission, empty, or can't be decoded. */
    object Unreadable : MediaProblem()
    data class VideoTooLong(val maxSeconds: Int, val limitKb: Int) : MediaProblem()
    data class TooLarge(val limitKb: Int) : MediaProblem()
    /** Codec or transcoder error. */
    object VideoFailed : MediaProblem()
    object NoSpace : MediaProblem()
    /** The message could not be stored. */
    object NotCreated : MediaProblem()
}

class MediaException(val problem: MediaProblem) : Exception(problem::class.java.simpleName)
