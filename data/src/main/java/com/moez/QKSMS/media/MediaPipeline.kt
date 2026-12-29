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

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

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
    val audioMimes: List<String>,
    val hasLocation: Boolean = false,
    val isHdr: Boolean = false,
    /** A repaired copy to read instead of the source; the pipeline deletes it. */
    val repaired: File? = null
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
    /** True for a container that holds sound and no picture track. */
    fun isAudioOnly(source: SourceMedia): Boolean
    fun <T> withImage(source: SourceMedia, maxEdge: Int, block: (ImageEncoder) -> T): T
    /** Gives up with an exception once [shouldStop] is true. */
    fun scaleGif(source: SourceMedia, maxEdge: Int, shouldStop: () -> Boolean): ByteArray
    /** Repackages the streams without re-encoding and without any metadata. */
    fun remux(
        source: SourceMedia,
        info: VideoInfo,
        output: File,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit
    )
    fun transcode(
        source: SourceMedia,
        info: VideoInfo,
        plan: VideoPlanner.Plan,
        output: File,
        toneMapping: ToneMapping,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit
    )
}

/** How HDR video becomes SDR, in the order tried. SDR input is unaffected. */
internal enum class ToneMapping { OPEN_GL, DECODER, NONE }

internal data class PreparedFile(val file: File, val mimeType: String, val fileName: String, val sizeBytes: Long)

/** [directory] holds newly written files; null when nothing was written. */
internal data class PipelineResult(val items: List<PreparedFile>, val gifBecameStill: Boolean, val directory: File?)

/** CONTRACT 15.8: decides what each attachment needs and writes files that fit one MMS together. */
internal class MediaPipeline(
    private val codecs: MediaCodecs,
    private val newDirectory: () -> File,
    private val isCancelled: () -> Boolean,
    private val onProgress: (MediaPrepareEvent.Progress) -> Unit,
    private val nowMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) }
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
        try {
            return prepare(items, limitBytes, recipientCount, textBytes)
        } finally {
            items.forEach { it.video?.repaired?.delete() }
        }
    }

    private fun prepare(items: List<Inspected>, limitBytes: Int, recipientCount: Int, textBytes: Int): PipelineResult {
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
                    MediaBudget.Kind.IMAGE -> {
                        val animated = isAnimatedWebp(item)
                        (if (animated) animatedWebp(item, target, itemDir, usedNames) else null)
                            ?: image(item, target, limitKb, itemDir, usedNames)
                                .also { if (animated) gifBecameStill = true }
                    }
                    MediaBudget.Kind.GIF -> gif(item, target, limitKb, itemDir, usedNames)
                        ?: image(item, target, limitKb, itemDir, usedNames).also { gifBecameStill = true }
                    MediaBudget.Kind.VIDEO -> video(item, index, items.size, target, limitKb, itemDir, usedNames)
                    MediaBudget.Kind.FIXED -> unchanged(item, itemDir, usedNames, usable, limitKb)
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
            val header = requireNotNull(source.open()).use { MediaFiles.readHeader(it) }
            if (header.isEmpty()) fail(MediaProblem.Unreadable)
            val name = source.name()
            var mimeType = MediaTypes.resolve(source.declaredType(), name, header)
            // voice memos are 3GPP or MP4 files too: without a picture track they are sound
            if (mimeType.startsWith("video/") && codecs.isAudioOnly(source)) mimeType = audioType(mimeType)
            if (mimeType.startsWith("audio/")) mimeType = sniffedAudioType(header) ?: mimeType
            val size = source.reportedSize().takeIf { it > 0 }
                ?: requireNotNull(source.open()).use { MediaFiles.countBytes(it, isCancelled, COUNT_LIMIT) }
            val kind = when {
                mimeType == "image/gif" -> MediaBudget.Kind.GIF
                mimeType.startsWith("image/") -> MediaBudget.Kind.IMAGE
                mimeType.startsWith("video/") -> MediaBudget.Kind.VIDEO
                else -> MediaBudget.Kind.FIXED
            }
            Inspected(source, mimeType, header, name, size, kind)
        }
    }

    private fun audioType(videoType: String) = when (videoType) {
        "video/3gpp" -> "audio/3gpp"
        "video/webm" -> "audio/webm"
        "video/x-matroska" -> "audio/x-matroska"
        else -> "audio/mp4"
    }

    /** Providers label AMR, raw or in 3GPP, as other audio: the content decides. */
    private fun sniffedAudioType(header: ByteArray): String? = when (MediaTypes.sniff(header)) {
        "audio/amr" -> "audio/amr"
        "video/3gpp" -> "audio/3gpp"
        else -> null
    }

    /** The animation flag of an extended WebP header. */
    private fun isAnimatedWebp(item: Inspected): Boolean {
        if (item.mimeType != "image/webp") return false
        val header = readable { requireNotNull(item.source.open()).use { MediaFiles.readHeader(it, WEBP_HEADER) } }
        return header.size == WEBP_HEADER &&
            String(header, 12, 4, Charsets.US_ASCII) == "VP8X" &&
            header[WEBP_HEADER - 1].toInt() and WEBP_ANIMATION != 0
    }

    /** The animation without its metadata; null when it doesn't fit or can't be parsed. */
    private fun animatedWebp(item: Inspected, target: Long, directory: File, usedNames: Set<String>): PreparedFile? {
        if (item.size > target) return null
        val cleaned = readBytes(item, target)?.let(ImageMetadata::cleanWebp) ?: return null
        return write(cleaned, "image/webp", item, directory, usedNames)
    }

    private fun passThrough(items: List<Inspected>, usable: Long): List<PreparedFile>? {
        val files = items.map { item -> item.source.ownFile() ?: return null }
        val sizes = files.map { it.length() }
        if (sizes.any { it <= 0 } || sizes.sum() > usable) return null
        if (!items.indices.all { carriesNoMetadata(items[it], files[it]) }) return null
        return items.indices.map { PreparedFile(files[it], items[it].mimeType, files[it].name, sizes[it]) }
    }

    /** Scheduled rows may hold untouched originals: only what is known to be free of location passes as it is. */
    private fun carriesNoMetadata(item: Inspected, file: File): Boolean = when (item.kind) {
        MediaBudget.Kind.IMAGE, MediaBudget.Kind.GIF -> readable { isClean(item.mimeType, file.readBytes()) }
        MediaBudget.Kind.VIDEO -> probe(item)?.hasLocation == false
        MediaBudget.Kind.FIXED -> true
    }

    private fun isClean(mimeType: String, bytes: ByteArray): Boolean = when (mimeType) {
        "image/jpeg" -> ImageMetadata.isCleanJpeg(bytes)
        "image/webp" -> ImageMetadata.isCleanWebp(bytes)
        "image/gif" -> ImageMetadata.cleanGif(bytes)?.contentEquals(bytes) == true
        else -> false
    }

    /** The whole source, or null when it holds more than [maxBytes]. */
    private fun readBytes(item: Inspected, maxBytes: Long): ByteArray? = readable {
        val output = ByteArrayOutputStream()
        requireNotNull(item.source.open()).use { MediaFiles.transfer(it, output, isCancelled, maxBytes) }
        output.toByteArray().takeIf { it.size <= maxBytes }
    }

    private fun probe(item: Inspected): VideoInfo? =
        item.video ?: readable { codecs.probeVideo(item.source) }.also { item.video = it }

    private fun measure(item: Inspected) {
        checkCancelled()
        item.minBytes = when (item.kind) {
            MediaBudget.Kind.FIXED -> item.size
            MediaBudget.Kind.IMAGE -> ImageFit.MIN_IMAGE_BYTES
            MediaBudget.Kind.GIF -> minOf(ImageFit.MIN_GIF_BYTES, item.size)
            MediaBudget.Kind.VIDEO -> {
                val info = probe(item) ?: fail(MediaProblem.Unreadable)
                val smallest = VideoPlanner.minBytes(info.durationMs, info.hasAudio)
                if (isCompatible(item, info)) minOf(smallest, item.size) else smallest
            }
        }
    }

    private fun split(items: List<Inspected>, usable: Long, limitKb: Int): List<Long> {
        val budgetItems = items.map {
            val video = it.video
            val wanted = if (video?.hasLocation == true) {
                // repackaging to drop the location can change the size a little; if that fails, encoding needs more
                maxOf(it.size + it.size / 20 + REMUX_ROOM, VideoPlanner.minBytes(video.durationMs, video.hasAudio))
            } else {
                it.size
            }
            MediaBudget.Item(it.kind, wanted, it.minBytes)
        }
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

    private fun unchanged(
        item: Inspected,
        directory: File,
        usedNames: Set<String>,
        maxBytes: Long,
        limitKb: Int
    ): PreparedFile {
        val name = MediaTypes.uniqueFileName(item.name, item.mimeType, usedNames)
        val file = File(directory, name)
        val input = readable { requireNotNull(item.source.open()) }
        // a source may stream far more than it reports: stop at what could be sent
        val size = input.use { MediaFiles.copy(it, file, isCancelled, maxBytes) }
        if (size <= 0) fail(MediaProblem.Unreadable)
        if (size > maxBytes) fail(MediaProblem.TooLarge(limitKb))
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
        } catch (e: Throwable) {
            // Glide decodes on its own thread and wraps what fails there, out of memory included
            rethrowIfDecided(e)
            try {
                fitImage(item.source, RETRY_EDGE, target)
            } catch (again: Throwable) {
                rethrowIfDecided(again)
                fail(MediaProblem.Unreadable)
            }
        } ?: fail(MediaProblem.TooLarge(limitKb))
        return write(bytes, "image/jpeg", item, directory, usedNames)
    }

    /** The largest JPEG found within [target], or null when no step is small enough. */
    private fun fitImage(source: SourceMedia, maxEdge: Int, target: Long): ByteArray? =
        codecs.withImage(source, maxEdge) { encoder ->
            var step: ImageFit.Step? = ImageFit.first(encoder.width, encoder.height)
            var best: ByteArray? = null
            var fits: ImageFit.Step? = null
            var tooBig: ImageFit.Step? = null
            var attempts = 0
            while (step != null) {
                checkCancelled()
                val bytes = encoder.encode(step)
                attempts++
                if (bytes.isEmpty()) fail(MediaProblem.Unreadable)
                if (bytes.size <= target) {
                    fits = step
                    if (bytes.size > (best?.size ?: 0)) best = bytes
                } else {
                    tooBig = step
                }
                step = when {
                    fits == null -> ImageFit.next(step, bytes.size.toLong(), target)
                    // well under the budget: try a step back up
                    tooBig != null && attempts < MAX_ENCODES && checkNotNull(best).size < target * 3 / 4 ->
                        ImageFit.between(fits, tooBig)
                    else -> null
                }
            }
            best
        }

    /** The GIF unchanged or scaled down; null when only a still picture can fit. */
    private fun gif(
        item: Inspected,
        target: Long,
        limitKb: Int,
        directory: File,
        usedNames: Set<String>
    ): PreparedFile? {
        if (item.size <= target) {
            val original = readBytes(item, target) ?: fail(MediaProblem.TooLarge(limitKb))
            // a GIF that can't be parsed is drawn again below, which leaves its metadata behind
            ImageMetadata.cleanGif(original)?.let { return write(it, "image/gif", item, directory, usedNames) }
        }
        val deadline = nowMs() + GIF_TIME_LIMIT_MS
        val shouldStop = { isCancelled() || nowMs() >= deadline }
        for (edge in GIF_EDGES) {
            checkCancelled()
            if (shouldStop()) break
            val bytes = try {
                codecs.scaleGif(item.source, edge, shouldStop)
            } catch (e: Throwable) {
                checkCancelled()
                rethrowIfDecided(e)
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
        val compatible = isCompatible(item, info)
        if (compatible && !info.hasLocation && item.size <= budget) {
            return unchanged(item, directory, usedNames, budget, limitKb)
        }

        val name = MediaTypes.uniqueFileName(item.name, "video/mp4", usedNames)
        val file = File(directory, name)
        val report = { percent: Int -> onProgress(MediaPrepareEvent.Progress(index, count, true, percent)) }
        if (compatible && info.hasLocation && item.size <= budget) {
            try {
                codecs.remux(item.source, info, file, isCancelled, report)
                if (file.length() in 1..budget) return PreparedFile(file, "video/mp4", name, file.length())
            } catch (e: MediaException) {
                // never send the original: encoding anew also drops the location
                if (e.problem != MediaProblem.VideoFailed) throw e
            }
        }
        // unknown dimensions: let the bitrate alone pick the resolution, instead of the planner's 2 px
        val sized = info.width > 0 && info.height > 0
        val source = VideoPlanner.Source(
            if (sized) info.width else Int.MAX_VALUE,
            if (sized) info.height else Int.MAX_VALUE,
            info.durationMs,
            info.frameRate,
            info.hasAudio
        )
        var plan = VideoPlanner.plan(source, budget) ?: fail(tooLong(budget, info, limitKb))
        val attempt = File(directory, "attempt.tmp")
        var best = 0L
        var previous: VideoPlanner.Plan? = null
        var previousSize = 0L
        var steppedUp = false
        var toneMapping = ToneMapping.OPEN_GL
        var run = 1
        while (run <= VIDEO_RUNS) {
            checkCancelled()
            attempt.delete()
            try {
                codecs.transcode(item.source, info, plan, attempt, toneMapping, isCancelled, report)
            } catch (e: MediaException) {
                if (e.problem != MediaProblem.VideoFailed) throw e
                if (info.isHdr && toneMapping != ToneMapping.NONE) {
                    toneMapping = ToneMapping.values()[toneMapping.ordinal + 1]
                    continue
                }
                // a failed improvement doesn't spoil a result that already fits
                if (best > 0) break
                throw e
            }
            val size = attempt.length()
            if (size <= 0 && best == 0L) fail(MediaProblem.VideoFailed)
            if (size in (best + 1)..budget) {
                file.delete()
                if (!attempt.renameTo(file)) throw IOException("attempt not kept")
                best = size
            }
            if (best >= budget * 7 / 10 || steppedUp) break
            steppedUp = size <= budget
            // the bitrate went down and the size hardly did: the encoder is at its floor for this resolution
            val stuck = previous != null && size > budget && previous.shortSide == plan.shortSide &&
                plan.videoBitrate < previous.videoBitrate && size > previousSize * 9 / 10
            val lastChance = best == 0L && run == VIDEO_RUNS - 1
            previous = plan
            previousSize = size
            plan = VideoPlanner.retry(plan, size, budget, info.durationMs, stuck || lastChance) ?: break
            run++
        }
        attempt.delete()
        if (best == 0L) fail(MediaProblem.VideoFailed)
        return PreparedFile(file, "video/mp4", name, best)
    }

    /** Anything a source or decoder throws means the attachment can't be read. */
    private fun <T> readable(block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        rethrowIfDecided(e)
        fail(MediaProblem.Unreadable)
    }

    /** Cancellation, decided problems and a full disk stay as they are. */
    private fun rethrowIfDecided(e: Throwable) {
        if (e is CancellationException || e is InterruptedException || e is MediaException ||
            MediaFiles.isNoSpace(e)
        ) throw e
    }

    private fun checkCancelled() {
        if (isCancelled()) throw CancellationException()
    }

    private fun fail(problem: MediaProblem): Nothing = throw MediaException(problem)

    private companion object {
        const val RETRY_EDGE = 1024
        const val VIDEO_RUNS = 4
        const val MAX_ENCODES = 10
        const val REMUX_ROOM = 4096L
        const val COUNT_LIMIT = 1L shl 30
        const val GIF_TIME_LIMIT_MS = 60_000L
        const val WEBP_HEADER = 21
        const val WEBP_ANIMATION = 0x02
        val GIF_EDGES = intArrayOf(480, 320, 240, 160)
    }
}
