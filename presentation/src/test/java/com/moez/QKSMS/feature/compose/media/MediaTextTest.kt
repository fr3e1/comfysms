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

import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.media.MediaProblem
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.media.MmsSendError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTextTest {

    @Test fun tooLongVideoNamesTheLimitThenTheSeconds() {
        val dialog = MediaText.dialog(MediaProblem.VideoTooLong(12, 300))
        assertEquals(R.string.comfy_media_too_long_text, dialog.text)
        assertEquals(listOf(300, 12), dialog.args)
    }

    @Test fun underOneSecondUsesTooMuchToSend() {
        val dialog = MediaText.dialog(MediaProblem.VideoTooLong(0, 300))
        assertEquals(MediaText.dialog(MediaProblem.TooLarge(300)), dialog)
    }

    @Test fun onlyUnknownSendErrorsKeepTheGenericText() {
        MmsSendError.Kind.values().forEach { kind ->
            assertEquals(kind == MmsSendError.Kind.UNKNOWN, MediaText.sendError(kind) == null)
        }
    }

    @Test fun onlyMessagesWithoutContentGetADownloadText() {
        assertNull(MediaText.download(MmsDownloadPolicy.State.NONE))
        assertEquals(R.string.comfy_media_failed, MediaText.download(MmsDownloadPolicy.State.FAILED))
    }

}
