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

import android.annotation.SuppressLint
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.container.Mp4OrientationData
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.Muxer
import androidx.media3.muxer.MuxerException
import androidx.media3.transformer.InAppMp4Muxer
import java.io.FileOutputStream
import java.io.IOException

/**
 * An MP4 muxer for files that have to be small. Media3's [InAppMp4Muxer] always reserves about 400 KB in front of
 * the video for a streamable header; this one writes the header at the end. No metadata of the source is kept.
 */
@SuppressLint("UnsafeOptInUsageError")
internal class CompactMp4Muxer private constructor(private val muxer: Mp4Muxer) : Muxer by muxer {

    override fun addTrack(format: Format): Int {
        val track = muxer.addTrack(format)
        if (MimeTypes.isVideo(format.sampleMimeType)) {
            muxer.addMetadataEntry(Mp4OrientationData(format.rotationDegrees))
        }
        return track
    }

    /** Location, dates and the like stay behind. */
    override fun addMetadataEntry(metadataEntry: Metadata.Entry) = Unit

    class Factory : Muxer.Factory {
        private val defaults = InAppMp4Muxer.Factory()

        override fun create(path: String): Muxer {
            val output = try {
                FileOutputStream(path)
            } catch (e: IOException) {
                throw MuxerException("Error creating file output stream", e)
            }
            return CompactMp4Muxer(Mp4Muxer.Builder(output).setAttemptStreamableOutputEnabled(false).build())
        }

        override fun getSupportedSampleMimeTypes(trackType: Int) = defaults.getSupportedSampleMimeTypes(trackType)

        override fun supportsWritingNegativeTimestampsInEditList() =
            defaults.supportsWritingNegativeTimestampsInEditList()
    }
}
