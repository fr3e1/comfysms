/*
 * Copyright (C) 2026 ComfySMS contributors.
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
package dev.octoshrimpy.quik.feature.compose.media

import androidx.annotation.StringRes
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.media.MediaProblem
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.media.MmsSendError

/** Which strings the composer and the bubbles show. */
object MediaText {

    data class Dialog(@StringRes val title: Int, @StringRes val text: Int, val args: List<Int> = emptyList())

    fun dialog(problem: MediaProblem): Dialog = when (problem) {
        MediaProblem.Unreadable ->
            Dialog(R.string.comfy_media_unreadable_title, R.string.comfy_media_unreadable_text)
        is MediaProblem.VideoTooLong ->
            if (problem.maxSeconds < 1) tooLarge(problem.limitKb)
            else Dialog(
                R.string.comfy_media_too_long_title,
                R.string.comfy_media_too_long_text,
                listOf(problem.limitKb, problem.maxSeconds)
            )
        is MediaProblem.TooLarge -> tooLarge(problem.limitKb)
        MediaProblem.VideoFailed ->
            Dialog(R.string.comfy_media_video_failed_title, R.string.comfy_media_video_failed_text)
        MediaProblem.NoSpace ->
            Dialog(R.string.comfy_media_no_space_title, R.string.comfy_media_no_space_text)
        MediaProblem.NotCreated ->
            Dialog(R.string.comfy_media_not_created_title, R.string.comfy_media_not_created_text)
    }

    private fun tooLarge(limitKb: Int) =
        Dialog(R.string.comfy_media_too_large_title, R.string.comfy_media_too_large_text, listOf(limitKb))

    /** The reason shown on a failed MMS; null keeps the generic failure text. */
    @StringRes
    fun sendError(kind: MmsSendError.Kind): Int? = when (kind) {
        MmsSendError.Kind.NO_CONNECTION -> R.string.comfy_send_error_no_connection
        MmsSendError.Kind.DATA_OFF -> R.string.comfy_send_error_data_off
        MmsSendError.Kind.CARRIER -> R.string.comfy_send_error_carrier
        MmsSendError.Kind.SETUP -> R.string.comfy_send_error_setup
        MmsSendError.Kind.SIM -> R.string.comfy_send_error_sim
        MmsSendError.Kind.TOO_LARGE -> R.string.comfy_send_error_too_large
        MmsSendError.Kind.NOT_BUILT -> R.string.comfy_send_error_not_built
        MmsSendError.Kind.TIMEOUT -> R.string.comfy_send_error_timeout
        MmsSendError.Kind.UNKNOWN -> null
    }

    /** The bubble text of a received MMS without content; null for any other message. */
    @StringRes
    fun download(state: MmsDownloadPolicy.State): Int? = when (state) {
        MmsDownloadPolicy.State.NONE -> null
        MmsDownloadPolicy.State.DOWNLOADING -> R.string.comfy_media_downloading
        MmsDownloadPolicy.State.FAILED -> R.string.comfy_media_failed
        MmsDownloadPolicy.State.GONE -> R.string.comfy_media_gone
    }

}
