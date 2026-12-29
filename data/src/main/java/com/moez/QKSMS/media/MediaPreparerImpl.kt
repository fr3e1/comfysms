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

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.telephony.SmsManager
import androidx.core.net.toFile
import com.klinker.android.send_message.SmsManagerFactory
import dev.octoshrimpy.quik.model.Attachment
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
import timber.log.Timber
import java.io.File
import java.io.InputStream
import javax.inject.Inject

/** Fits attachments into one MMS: photos and GIFs are re-encoded, videos transcoded. */
class MediaPreparerImpl @Inject constructor(
    private val context: Context,
    private val prefs: Preferences
) : MediaPreparer {

    private class AttachmentSource(private val context: Context, private val attachment: Attachment) : SourceMedia {
        val uri: Uri get() = attachment.uri

        override fun ownFile(): File? = uri
            .takeIf { it.scheme == ContentResolver.SCHEME_FILE }
            ?.toFile()
            ?.takeIf { MediaFiles.isOwnFile(it, context.cacheDir, context.filesDir) }

        override fun declaredType(): String = attachment.getType(context)
        override fun name(): String = attachment.getName(context)
        override fun reportedSize(): Long = attachment.getSize(context)
        override fun open(): InputStream? = context.contentResolver.openInputStream(uri)
    }

    private val codecs = object : MediaCodecs {
        private val images = ImagePreparer(context)
        private val gifs = GifPreparer(context)
        private val videos = VideoTranscoder(context)

        private fun SourceMedia.uri() = (this as AttachmentSource).uri

        override fun probeVideo(source: SourceMedia) = videos.probe(source.uri())

        override fun <T> withImage(source: SourceMedia, maxEdge: Int, block: (ImageEncoder) -> T): T =
            images.withImage(source.uri(), maxEdge, block)

        override fun isAudioOnly(source: SourceMedia) = videos.isAudioOnly(source.uri())

        override fun scaleGif(source: SourceMedia, maxEdge: Int, shouldStop: () -> Boolean) =
            gifs.scale(source.uri(), maxEdge, shouldStop)

        override fun remux(
            source: SourceMedia,
            info: VideoInfo,
            output: File,
            isCancelled: () -> Boolean,
            onPercent: (Int) -> Unit
        ) = videos.remux(source.uri(), info, output, isCancelled, onPercent)

        override fun transcode(
            source: SourceMedia,
            info: VideoInfo,
            plan: VideoPlanner.Plan,
            output: File,
            toneMapping: ToneMapping,
            isCancelled: () -> Boolean,
            onPercent: (Int) -> Unit
        ) = videos.transcode(source.uri(), info, plan, output, toneMapping, isCancelled, onPercent)
    }

    override fun prepare(request: MediaPrepareRequest): Observable<MediaPrepareEvent> =
        Observable.create { emitter ->
            val pipeline = MediaPipeline(
                codecs,
                { MediaFiles.newOutputDir(context.cacheDir) },
                { emitter.isDisposed },
                { emitter.onNext(it) }
            )
            try {
                val signature = prefs.signature.get()
                val text = if (signature.isEmpty()) request.body else "${request.body}\n$signature"
                val result = pipeline.run(
                    request.attachments.map { AttachmentSource(context, it) },
                    MmsLimits.limitBytes(prefs.mmsSize.get(), carrierMaxBytes(request.subId)),
                    request.recipientCount,
                    text.toByteArray().size
                )
                if (emitter.isDisposed) {
                    result.directory?.deleteRecursively()
                } else {
                    val items = result.items.map {
                        PreparedMedia(Uri.fromFile(it.file), it.mimeType, it.fileName, it.sizeBytes)
                    }
                    emitter.onNext(MediaPrepareEvent.Ready(items, result.gifBecameStill))
                }
            } catch (e: Throwable) {
                // a disposed subscription gets nothing; the pipeline has already removed its files
                if (!emitter.isDisposed) emitter.onNext(MediaPrepareEvent.Failed(problemOf(e)))
            }
            emitter.onComplete()
        }

    private fun problemOf(error: Throwable): MediaProblem {
        val problem = when {
            error is MediaException -> error.problem
            MediaFiles.isNoSpace(error) || context.cacheDir.usableSpace == 0L -> MediaProblem.NoSpace
            else -> MediaProblem.Unreadable
        }
        Timber.w("media not prepared: %s (%s)", problem.javaClass.simpleName, error.javaClass.simpleName)
        return problem
    }

    /** 0 when the carrier configuration can't be read. */
    private fun carrierMaxBytes(subId: Int): Int = try {
        val smsManager = if (subId != -1) SmsManagerFactory.createSmsManager(subId) else SmsManager.getDefault()
        smsManager.carrierConfigValues?.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE) ?: 0
    } catch (e: Exception) {
        Timber.w("carrier config unreadable: %s", e.javaClass.simpleName)
        0
    }
}
