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

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException

/** One attachment as the pipeline sees it. */
internal interface SourceMedia {
    /** The backing file when this is one of our own send files, else null. */
    fun ownFile(): File?
    fun declaredType(): String?
    fun name(): String?
    /** The size the source reports; 0 or less when unknown. */
    fun reportedSize(): Long
    fun open(): InputStream?
}

/** [width] and [height] are 0 when the file doesn't say. */
internal data class VideoInfo(
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frameRate: Float,
    val videoMime: String,
    val audioMimes: List<String>
) {
    val hasAudio: Boolean get() = audioMimes.isNotEmpty()
}

/** A decoded still picture that can be written as JPEG at any [ImageFit.Step]. */
internal interface ImageEncoder {
    val width: Int
    val height: Int
    fun encode(step: ImageFit.Step): ByteArray
}

/** The platform codecs. */
internal interface MediaCodecs {
    /** Null when there is no readable video track or duration. */
    fun probeVideo(source: SourceMedia): VideoInfo?
    fun <T> withImage(source: SourceMedia, maxEdge: Int, block: (ImageEncoder) -> T): T
    fun scaleGif(source: SourceMedia, maxEdge: Int): ByteArray
    fun transcode(
        source: SourceMedia,
        info: VideoInfo,
        plan: VideoPlanner.Plan,
        output: File,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit
    )
}

internal data class PreparedFile(val file: File, val mimeType: String, val fileName: String, val sizeBytes: Long)

/** [directory] holds newly written files; null when nothing was written. */
internal data class PipelineResult(val items: List<PreparedFile>, val gifBecameStill: Boolean, val directory: File?)

/** CONTRACT 15.8: decides what each attachment needs and writes files that fit one MMS together. */
internal class MediaPipeline(
    private val codecs: MediaCodecs,
    private val newDirectory: () -> File,
    private val isCancelled: () -> Boolean,
    private val onProgress: (MediaPrepareEvent.Progress) -> Unit
) {

    private class Inspected(
        val source: SourceMedia,
        val mimeType: String,
        val header: ByteArray,
        val name: String?,
        val size: Long,
        val kind: MediaBudget.Kind
    ) {
        var video: VideoInfo? = null
        var minBytes = 0L
    }

    /** Throws [MediaException] or [CancellationException]; on any throw the output directory is deleted. */
    fun run(sources: List<SourceMedia>, limitBytes: Int, recipientCount: Int, textBytes: Int): PipelineResult {
        if (sources.isEmpty()) return PipelineResult(emptyList(), false, null)

        val items = sources.map(::inspect)
        val usable = MmsLimits.usableBytes(limitBytes, recipientCount, items.size + 2, textBytes).toLong()
        passThrough(items, usable)?.let { return PipelineResult(it, false, null) }

        val limitKb = limitBytes / 1024
        items.forEach(::measure)
        val budgets = split(items, usable, limitKb)

        val directory = newDirectory()
        var finished = false
        try {
            val usedNames = mutableSetOf<String>()
            var gifBecameStill = false
            val prepared = items.mapIndexed { index, item ->
                checkCancelled()
                onProgress(MediaPrepareEvent.Progress(index, items.size, item.kind == MediaBudget.Kind.VIDEO, 0))
                val itemDir = File(directory, index.toString())
                if (!itemDir.mkdirs()) throw IOException("output directory not created")
                val target = budgets[index]
                val result = when (item.kind) {
                    MediaBudget.Kind.IMAGE -> image(item, target, limitKb, itemDir, usedNames)
                    MediaBudget.Kind.GIF -> gif(item, target, itemDir, usedNames)
                        ?: image(item, target, limitKb, itemDir, usedNames).also { gifBecameStill = true }
                    MediaBudget.Kind.VIDEO -> video(item, index, items.size, target, limitKb, itemDir, usedNames)
                    MediaBudget.Kind.FIXED -> unchanged(item, itemDir, usedNames)
                }
                usedNames += result.fileName.substringBeforeLast('.')
                result
            }
            // a source may report less than it holds
            if (prepared.sumOf { it.sizeBytes } > usable) fail(MediaProblem.TooLarge(limitKb))
            checkCancelled()
            finished = true
            return PipelineResult(prepared, gifBecameStill, directory)
        } finally {
            if (!finished) directory.deleteRecursively()
        }
    }

    private fun inspect(source: SourceMedia): Inspected {
        checkCancelled()
        return readable {
            val header = requireNotNull(source.open()).use(MediaFiles::readHeader)
            if (header.isEmpty()) fail(MediaProblem.Unreadable)
            val name = source.name()
            val mimeType = MediaTypes.resolve(source.declaredType(), name, header)
            val size = source.reportedSize().takeIf { it > 0 }
                ?: requireNotNull(source.open()).use { MediaFiles.countBytes(it, isCancelled) }
            val kind = when {
                mimeType == "image/gif" -> MediaBudget.Kind.GIF
                mimeType.startsWith("image/") -> MediaBudget.Kind.IMAGE
                mimeType.startsWith("video/") -> MediaBudget.Kind.VIDEO
                else -> MediaBudget.Kind.FIXED
            }
            Inspected(source, mimeType, header, name, size, kind)
        }
    }

    private fun passThrough(items: List<Inspected>, usable: Long): List<PreparedFile>? {
        val files = items.map { item -> item.source.ownFile() ?: return null }
        val sizes = files.map { it.length() }
        if (sizes.any { it <= 0 } || sizes.sum() > usable) return null
        return items.indices.map { PreparedFile(files[it], items[it].mimeType, files[it].name, sizes[it]) }
    }

    private fun measure(item: Inspected) {
        checkCancelled()
        item.minBytes = when (item.kind) {
            MediaBudget.Kind.FIXED -> item.size
            MediaBudget.Kind.IMAGE -> ImageFit.MIN_IMAGE_BYTES
            MediaBudget.Kind.GIF -> minOf(ImageFit.MIN_GIF_BYTES, item.size)
            MediaBudget.Kind.VIDEO -> {
                val info = readable { codecs.probeVideo(item.source) } ?: fail(MediaProblem.Unreadable)
                item.video = info
                val smallest = VideoPlanner.minBytes(info.durationMs, info.hasAudio)
                if (isCompatible(item, info)) minOf(smallest, item.size) else smallest
            }
        }
    }

    private fun split(items: List<Inspected>, usable: Long, limitKb: Int): List<Long> {
        val budgetItems = items.map { MediaBudget.Item(it.kind, it.size, it.minBytes) }
        return when (val result = MediaBudget.split(usable, budgetItems)) {
            is MediaBudget.Result.Ok -> result.bytes
            is MediaBudget.Result.TooLarge -> {
                val video = items.singleOrNull()?.video
                fail(if (video != null) tooLong(usable, video, limitKb) else MediaProblem.TooLarge(limitKb))
            }
        }
    }

    private fun isCompatible(item: Inspected, info: VideoInfo): Boolean =
        MediaTypes.sniff(item.header) in setOf("video/mp4", "video/3gpp") &&
            info.videoMime in setOf("video/avc", "video/3gpp", "video/mp4v-es") &&
            info.audioMimes.all { it in setOf("audio/mp4a-latm", "audio/3gpp", "audio/amr-wb") }

    private fun tooLong(targetBytes: Long, info: VideoInfo, limitKb: Int) =
        MediaProblem.VideoTooLong(VideoPlanner.maxSeconds(targetBytes, info.hasAudio), limitKb)

    private fun unchanged(item: Inspected, directory: File, usedNames: Set<String>): PreparedFile {
        val name = MediaTypes.uniqueFileName(item.name, item.mimeType, usedNames)
        val file = File(directory, name)
        val input = readable { requireNotNull(item.source.open()) }
        val size = input.use { MediaFiles.copy(it, file, isCancelled) }
        if (size <= 0) fail(MediaProblem.Unreadable)
        return PreparedFile(file, item.mimeType, name, size)
    }

    private fun write(
        bytes: ByteArray,
        mimeType: String,
        item: Inspected,
        directory: File,
        usedNames: Set<String>
    ): PreparedFile {
        val name = MediaTypes.uniqueFileName(item.name, mimeType, usedNames)
        val file = File(directory, name)
        file.writeBytes(bytes)
        return PreparedFile(file, mimeType, name, bytes.size.toLong())
    }

    private fun image(
        item: Inspected,
        target: Long,
        limitKb: Int,
        directory: File,
        usedNames: Set<String>
    ): PreparedFile {
        val bytes = try {
            fitImage(item.source, ImageFit.MAX_EDGE, target)
        } catch (e: OutOfMemoryError) {
            try {
                fitImage(item.source, RETRY_EDGE, target)
            } catch (again: OutOfMemoryError) {
                fail(MediaProblem.Unreadable)
            }
        } ?: fail(MediaProblem.TooLarge(limitKb))
        return write(bytes, "image/jpeg", item, directory, usedNames)
    }

    /** JPEG bytes within [target], or null when no step is small enough. */
    private fun fitImage(source: SourceMedia, maxEdge: Int, target: Long): ByteArray? = readable {
        codecs.withImage(source, maxEdge) { encoder ->
            var step: ImageFit.Step? = ImageFit.first(encoder.width, encoder.height)
            var fitted: ByteArray? = null
            while (step != null && fitted == null) {
                checkCancelled()
                val bytes = encoder.encode(step)
                if (bytes.isEmpty()) fail(MediaProblem.Unreadable)
                if (bytes.size <= target) fitted = bytes
                else step = ImageFit.next(step, bytes.size.toLong(), target)
            }
            fitted
        }
    }

    /** The GIF unchanged or scaled down; null when only a still picture can fit. */
    private fun gif(item: Inspected, target: Long, directory: File, usedNames: Set<String>): PreparedFile? {
        if (item.size <= target) return unchanged(item, directory, usedNames)
        for (edge in GIF_EDGES) {
            checkCancelled()
            val bytes = try {
                codecs.scaleGif(item.source, edge)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InterruptedException) {
                throw e
            } catch (e: Exception) {
                continue
            } catch (e: OutOfMemoryError) {
                continue
            }
            if (bytes.isNotEmpty() && bytes.size <= target) {
                return write(bytes, "image/gif", item, directory, usedNames)
            }
        }
        return null
    }

    private fun video(
        item: Inspected,
        index: Int,
        count: Int,
        budget: Long,
        limitKb: Int,
        directory: File,
        usedNames: Set<String>
    ): PreparedFile {
        val info = checkNotNull(item.video)
        if (isCompatible(item, info) && item.size <= budget) return unchanged(item, directory, usedNames)

        val name = MediaTypes.uniqueFileName(item.name, "video/mp4", usedNames)
        val file = File(directory, name)
        // unknown dimensions: let the bitrate alone pick the resolution, instead of the planner's 2 px
        val sized = info.width > 0 && info.height > 0
        val source = VideoPlanner.Source(
            if (sized) info.width else Int.MAX_VALUE,
            if (sized) info.height else Int.MAX_VALUE,
            info.durationMs,
            info.frameRate,
            info.hasAudio
        )
        var target = budget
        repeat(VIDEO_RUNS) {
            checkCancelled()
            val plan = VideoPlanner.plan(source, target) ?: fail(tooLong(target, info, limitKb))
            file.delete()
            codecs.transcode(item.source, info, plan, file, isCancelled) { percent ->
                onProgress(MediaPrepareEvent.Progress(index, count, true, percent))
            }
            val size = file.length()
            if (size <= 0) fail(MediaProblem.VideoFailed)
            if (size <= budget) return PreparedFile(file, "video/mp4", name, size)
            target = VideoPlanner.nextTarget(target, size, budget)
        }
        fail(tooLong(target, info, limitKb))
    }

    /** Anything a source or decoder throws means the attachment can't be read. */
    private fun <T> readable(block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        // keep cancellation, decided problems and a full disk as they are
        if (e is CancellationException || e is InterruptedException || e is MediaException ||
            MediaFiles.isNoSpace(e)
        ) throw e
        fail(MediaProblem.Unreadable)
    }

    private fun checkCancelled() {
        if (isCancelled()) throw CancellationException()
    }

    private fun fail(problem: MediaProblem): Nothing = throw MediaException(problem)

    private companion object {
        const val RETRY_EDGE = 1024
        const val VIDEO_RUNS = 3
        val GIF_EDGES = intArrayOf(480, 320, 240, 160)
    }
}
