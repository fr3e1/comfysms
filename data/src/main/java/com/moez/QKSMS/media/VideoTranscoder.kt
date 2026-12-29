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
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import timber.log.Timber
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** True once [timeoutMs] passed without the observed value changing. */
internal class StallDetector(private val timeoutMs: Long, startMs: Long) {
    private var last: Any? = null
    private var changedAtMs = startMs

    fun isStalled(value: Any, nowMs: Long): Boolean {
        if (value != last) {
            last = value
            changedAtMs = nowMs
        }
        return nowMs - changedAtMs >= timeoutMs
    }
}

/** Probes videos and re-encodes them to H.264 + AAC with Media3, on a thread of its own. */
@SuppressLint("UnsafeOptInUsageError")
internal class VideoTranscoder(private val context: Context) {

    fun probe(uri: Uri): VideoInfo? {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(context, uri, null)
            val formats = (0 until extractor.trackCount).map(extractor::getTrackFormat)
            fun mime(format: MediaFormat) = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val video = formats.firstOrNull { mime(it).startsWith("video/") } ?: return null

            retriever.setDataSource(context, uri)
            fun metadata(key: Int) = retriever.extractMetadata(key)?.toLongOrNull()?.takeIf { it > 0 }
            val duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: return null
            fun dimension(formatKey: String, metadataKey: Int): Int =
                if (video.containsKey(formatKey) && video.getInteger(formatKey) > 0) video.getInteger(formatKey)
                else metadata(metadataKey)?.toInt() ?: 0

            return VideoInfo(
                dimension(MediaFormat.KEY_WIDTH, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),
                dimension(MediaFormat.KEY_HEIGHT, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
                duration,
                frameRate(video),
                mime(video),
                formats.map(::mime).filter { it.startsWith("audio/") },
                !retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION).isNullOrBlank() ||
                    context.contentResolver.openInputStream(uri)?.use(VideoMetadata::mayCarryLocation) != false
            )
        } finally {
            extractor.release()
            retriever.release()
        }
    }

    /** False also when the file can't be parsed: [probe] then decides. */
    fun isAudioOnly(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val mimes = (0 until extractor.trackCount)
                .map { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }
            mimes.any { it.startsWith("audio/") } && mimes.none { it.startsWith("video/") }
        } catch (e: Exception) {
            Timber.w("track listing failed: %s", e.javaClass.simpleName)
            false
        } finally {
            extractor.release()
        }
    }

    /** 0 when unknown. The platform stores it as an int or a float depending on the container. */
    private fun frameRate(format: MediaFormat): Float {
        if (!format.containsKey(MediaFormat.KEY_FRAME_RATE)) return 0f
        return try {
            format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
        } catch (e: ClassCastException) {
            format.getFloat(MediaFormat.KEY_FRAME_RATE)
        }
    }

    /** Like [transcode], but the encoded streams are only repackaged. */
    fun remux(uri: Uri, output: File, isCancelled: () -> Boolean, onPercent: (Int) -> Unit) =
        export(output, isCancelled, onPercent) { thread, listener ->
            val transformer = builder(thread, listener).build()
            transformer to { transformer.start(MediaItem.fromUri(uri), output.absolutePath) }
        }

    /** Blocks until [output] is written. Throws [MediaException] or [CancellationException]. */
    fun transcode(
        uri: Uri,
        info: VideoInfo,
        plan: VideoPlanner.Plan,
        output: File,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit
    ) = export(output, isCancelled, onPercent) { thread, listener ->
        val transformer = build(thread, plan, listener)
        transformer to { transformer.start(composition(uri, info, plan), output.absolutePath) }
    }

    /** Runs one Media3 export on its own thread; [create] returns the transformer and how to start it. */
    private fun export(
        output: File,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit,
        create: (HandlerThread, Transformer.Listener) -> Pair<Transformer, () -> Unit>
    ) {
        val thread = HandlerThread("mms-transcode").apply { start() }
        val handler = Handler(thread.looper)
        val done = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()
        val percent = AtomicInteger(0)
        val transformer = AtomicReference<Transformer?>()
        var completed = false

        fun onThread(block: () -> Unit) {
            handler.post {
                try {
                    block()
                } catch (e: Exception) {
                    failure.set(e)
                    done.countDown()
                }
            }
        }

        try {
            onThread {
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        done.countDown()
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        failure.set(exportException)
                        done.countDown()
                    }
                }
                val (built, start) = create(thread, listener)
                transformer.set(built)
                start()
            }

            val stall = StallDetector(STALL_MS, nowMs())
            var reported = 0
            val holder = ProgressHolder()
            while (!done.await(POLL_MS, TimeUnit.MILLISECONDS)) {
                if (isCancelled()) throw CancellationException()
                onThread {
                    val current = transformer.get() ?: return@onThread
                    if (current.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                        percent.set(holder.progress)
                    }
                }
                val latest = percent.get()
                if (latest != reported) {
                    reported = latest
                    onPercent(latest)
                }
                // the file growing counts too: one percent of a long video can take a while
                if (stall.isStalled(latest to output.length(), nowMs())) {
                    Timber.w("video transcoder stalled")
                    throw MediaException(MediaProblem.VideoFailed)
                }
            }

            failure.get()?.let { error ->
                Timber.w(
                    "video transcoder failed: %s",
                    (error as? ExportException)?.errorCodeName ?: error.javaClass.simpleName
                )
                val full = MediaFiles.isNoSpace(error) || context.cacheDir.usableSpace < MIN_FREE_BYTES
                throw MediaException(if (full) MediaProblem.NoSpace else MediaProblem.VideoFailed)
            }
            completed = true
        } finally {
            if (!completed) stop(handler, transformer)
            thread.quitSafely()
        }
    }

    /** Cancels on the transformer's thread and waits, so nothing writes to the file afterwards. */
    private fun stop(handler: Handler, transformer: AtomicReference<Transformer?>) {
        val stopped = CountDownLatch(1)
        handler.post {
            try {
                transformer.get()?.cancel()
            } catch (e: Exception) {
                Timber.w("video transcoder cancel failed: %s", e.javaClass.simpleName)
            } finally {
                stopped.countDown()
            }
        }
        try {
            stopped.await(STOP_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun build(thread: HandlerThread, plan: VideoPlanner.Plan, listener: Transformer.Listener): Transformer {
        val encoders = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(plan.videoBitrate).build())
            .setEnableFallback(true)
        if (plan.audioBitrate > 0) {
            encoders.setRequestedAudioEncoderSettings(
                AudioEncoderSettings.Builder().setBitrate(plan.audioBitrate).build()
            )
        }
        return builder(thread, listener)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoders.build())
            .build()
    }

    private fun builder(thread: HandlerThread, listener: Transformer.Listener) = Transformer.Builder(context)
        .setLooper(thread.looper)
        // no padding, and no location or other metadata of the source
        .setMuxerFactory(CompactMp4Muxer.Factory())
        .addListener(listener)

    private fun composition(uri: Uri, info: VideoInfo, plan: VideoPlanner.Plan): Composition {
        val effects = mutableListOf<Effect>()
        if (info.frameRate > plan.maxFrameRate) {
            effects += FrameDropEffect.createDefaultFrameDropEffect(plan.maxFrameRate.toFloat())
        }
        effects += Presentation.createForShortSide(plan.shortSide)
        val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
            .setEffects(Effects(emptyList(), effects))
            .build()
        return Composition.Builder(EditedMediaItemSequence.Builder(item).build())
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
    }

    private fun nowMs() = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())

    private companion object {
        const val POLL_MS = 250L
        const val STALL_MS = 60_000L
        const val STOP_MS = 5_000L
        const val MIN_FREE_BYTES = 256L * 1024
    }
}
