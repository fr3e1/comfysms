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

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val LIMIT = 300 * 1024

class MediaPipelineTest {

    @get:Rule val temp = TemporaryFolder()

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val gif = "GIF89a".toByteArray()
    private val cleanJpeg = TestImages.jpeg()
    private val mp4 = byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray()
    private val pdf = "%PDF".toByteArray()

    private fun bytes(header: ByteArray, size: Int) = header.copyOf(size)

    private class Source(
        private val data: ByteArray?,
        private val name: String? = "a",
        private val own: File? = null,
        private val reported: Long = data?.size?.toLong() ?: -1
    ) : SourceMedia {
        override fun ownFile() = own
        override fun declaredType(): String? = null
        override fun name() = name
        override fun reportedSize() = reported
        override fun open(): InputStream? = data?.let(::ByteArrayInputStream)
    }

    private class Codecs : MediaCodecs {
        var info: VideoInfo? = VideoInfo(1280, 720, 10_000, 30f, "video/avc", listOf("audio/mp4a-latm"))
        var imageSize: (ImageFit.Step) -> Int = { 10_000 }
        var decode: (Int) -> Unit = {}
        var gifSize: (Int) -> Int = { 10_000 }
        var videoSize: (Int) -> Int = { 100_000 }
        val edges = mutableListOf<Int>()
        val gifEdges = mutableListOf<Int>()
        val plans = mutableListOf<VideoPlanner.Plan>()

        var audioOnly = false
        var gifWork: (() -> Boolean) -> Unit = {}

        override fun probeVideo(source: SourceMedia) = info
        override fun isAudioOnly(source: SourceMedia) = audioOnly

        override fun <T> withImage(source: SourceMedia, maxEdge: Int, block: (ImageEncoder) -> T): T {
            edges += maxEdge
            decode(maxEdge)
            return block(object : ImageEncoder {
                override val width = maxEdge
                override val height = maxEdge / 2
                override fun encode(step: ImageFit.Step) = ByteArray(imageSize(step))
            })
        }

        override fun scaleGif(source: SourceMedia, maxEdge: Int, shouldStop: () -> Boolean): ByteArray {
            gifEdges += maxEdge
            gifWork(shouldStop)
            return ByteArray(gifSize(maxEdge))
        }

        var remuxSize: Int? = 100_000
        var remuxes = 0
        val toneMappings = mutableListOf<ToneMapping>()
        var unsupported = setOf<ToneMapping>()

        override fun remux(
            source: SourceMedia,
            info: VideoInfo,
            output: File,
            isCancelled: () -> Boolean,
            onPercent: (Int) -> Unit
        ) {
            remuxes++
            val size = remuxSize ?: throw MediaException(MediaProblem.VideoFailed)
            output.writeBytes(ByteArray(size))
        }

        override fun transcode(
            source: SourceMedia,
            info: VideoInfo,
            plan: VideoPlanner.Plan,
            output: File,
            toneMapping: ToneMapping,
            isCancelled: () -> Boolean,
            onPercent: (Int) -> Unit
        ) {
            toneMappings += toneMapping
            if (toneMapping in unsupported) throw MediaException(MediaProblem.VideoFailed)
            plans += plan
            onPercent(50)
            output.writeBytes(ByteArray(videoSize(plans.size)))
        }
    }

    private val codecs = Codecs()
    private val progress = mutableListOf<MediaPrepareEvent.Progress>()
    private var cancelled = false
    private var clock = 0L
    private val output by lazy { File(temp.root, "out") }

    private fun run(vararg sources: SourceMedia) =
        MediaPipeline(codecs, { output }, { cancelled }, { progress += it }, { clock })
            .run(sources.toList(), LIMIT, 1, 0)

    private fun problem(vararg sources: SourceMedia): MediaProblem {
        try {
            run(*sources)
        } catch (e: MediaException) {
            assertFalse("output must be deleted", output.exists())
            return e.problem
        }
        throw AssertionError("expected a failure")
    }

    @Test fun nothingToDo() {
        assertEquals(PipelineResult(emptyList(), false, null), run())
    }

    @Test fun unreadableSources() {
        assertEquals(MediaProblem.Unreadable, problem(Source(null)))
        assertEquals(MediaProblem.Unreadable, problem(Source(ByteArray(0))))
        val throwing = object : SourceMedia by Source(jpeg) {
            override fun open(): InputStream = throw SecurityException()
        }
        assertEquals(MediaProblem.Unreadable, problem(Source(bytes(pdf, 100)), throwing))
    }

    @Test fun unknownSizeIsCounted() {
        val result = run(Source(bytes(pdf, 5_000), reported = -1))
        assertEquals(5_000L, result.items.single().sizeBytes)
    }

    @Test fun ownFilesThatFitPassThrough() {
        val file = temp.newFile("p.jpg").apply { writeBytes(cleanJpeg) }
        val result = run(Source(file.readBytes(), own = file))
        assertEquals(PreparedFile(file, "image/jpeg", "p.jpg", cleanJpeg.size.toLong()), result.items.single())
        assertNull(result.directory)
        assertTrue(codecs.edges.isEmpty())
    }

    @Test fun ownFileTooBigIsPrepared() {
        val file = temp.newFile("p.jpg").apply { writeBytes(bytes(jpeg, LIMIT)) }
        val result = run(Source(file.readBytes(), own = file))
        assertEquals(output, result.directory)
        assertEquals(1, codecs.edges.size)
    }

    @Test fun imagesBecomeUniquelyNamedJpegsInOrder() {
        codecs.imageSize = { if (it.quality > 70) 200_000 else 10_000 }
        val source = Source(bytes(jpeg, 500_000), name = "IMG.png")
        val result = run(source, source)
        assertEquals(listOf("IMG.jpg", "IMG_2.jpg"), result.items.map { it.fileName })
        assertEquals(listOf("0", "1"), result.items.map { it.file.parentFile?.name })
        assertTrue(result.items.all { it.mimeType == "image/jpeg" && it.file.length() == 10_000L })
    }

    /** Noise: size falls much faster than the area when it is scaled down. */
    @Test fun imageWellUnderBudgetStepsBackUp() {
        val sizes = mutableListOf<Int>()
        codecs.imageSize = { step ->
            (Math.pow(step.maxEdge / 1024.0, 3.0) * step.quality * 3_000).toInt().also { sizes += it }
        }
        val result = run(Source(bytes(jpeg, 5_000_000)))
        val size = result.items.single().sizeBytes
        assertTrue("$sizes", size >= LIMIT * 0.7 && size <= LIMIT)
        assertTrue(sizes.size <= 10)
    }

    @Test fun imageThatNeverFitsIsTooLarge() {
        codecs.imageSize = { LIMIT }
        assertEquals(MediaProblem.TooLarge(300), problem(Source(bytes(jpeg, 500_000))))
    }

    @Test fun outOfMemoryRetriesSmallerThenGivesUp() {
        codecs.decode = { if (it > 1024) throw OutOfMemoryError() }
        run(Source(bytes(jpeg, 500_000)))
        assertEquals(listOf(2048, 1024), codecs.edges)
        output.deleteRecursively()
        codecs.decode = { throw OutOfMemoryError() }
        assertEquals(MediaProblem.Unreadable, problem(Source(bytes(jpeg, 500_000))))
    }

    @Test fun decoderErrorIsUnreadable() {
        codecs.decode = { throw IOException("decode") }
        assertEquals(MediaProblem.Unreadable, problem(Source(bytes(jpeg, 500_000))))
    }

    @Test fun smallGifKeepsItsFrames() {
        val data = TestImages.gif()
        val result = run(Source(data, name = "x.gif"))
        assertArrayEquals(data, result.items.single().file.readBytes())
        assertTrue(codecs.gifEdges.isEmpty())
    }

    @Test fun smallGifLosesItsComment() {
        val result = run(Source(TestImages.gif(comment = "52.1,4.3"), name = "x.gif"))
        assertArrayEquals(TestImages.gif(), result.items.single().file.readBytes())
    }

    @Test fun scheduledGpsJpegIsReencoded() {
        val tagged = TestImages.jpeg(gps = true)
        val file = temp.newFile("p.jpg").apply { writeBytes(tagged) }
        val result = run(Source(tagged, name = "p.jpg", own = file))
        assertEquals(1, codecs.edges.size)
        assertEquals(output, result.directory)
        assertFalse(result.items.single().file == file)
    }

    @Test fun smallScheduledPngIsReencoded() {
        val data = bytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47), 1_000)
        val file = temp.newFile("p.png").apply { writeBytes(data) }
        assertEquals("image/jpeg", run(Source(data, own = file)).items.single().mimeType)
    }

    private fun located() = codecs.info?.copy(hasLocation = true)

    @Test fun videoWithLocationIsRemuxedNotCopied() {
        codecs.info = located()
        val data = bytes(mp4, 100_000)
        val file = temp.newFile("v.mp4").apply { writeBytes(data) }
        val result = run(Source(data, name = "v.mp4", own = file))
        assertEquals(1, codecs.remuxes)
        assertTrue(codecs.plans.isEmpty())
        assertFalse(result.items.single().file == file)
    }

    @Test fun failedRemuxEncodesInstead() {
        codecs.info = located()
        codecs.remuxSize = null
        run(Source(bytes(mp4, 100_000)))
        assertEquals(1, codecs.plans.size)
    }

    @Test fun endlessSourceStopsAtTheLimit() {
        var served = 0L
        val endless = object : SourceMedia by Source(bytes(pdf, 10), reported = 10) {
            override fun open(): InputStream = object : InputStream() {
                override fun read(): Int = 0
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    "%PDF".toByteArray().copyInto(b, off, 0, minOf(len, 4))
                    served += len
                    return len
                }
            }
        }
        assertEquals(MediaProblem.TooLarge(300), problem(endless))
        assertTrue(served < 2L * LIMIT)
    }

    @Test fun bigGifIsScaledDownInSteps() {
        codecs.gifSize = { if (it > 240) LIMIT else 1_000 }
        val result = run(Source(bytes(gif, 900_000)))
        assertEquals(listOf(480, 320, 240), codecs.gifEdges)
        assertEquals("image/gif", result.items.single().mimeType)
        assertFalse(result.gifBecameStill)
    }

    @Test fun gifThatCannotShrinkBecomesStill() {
        codecs.gifSize = { if (it == 480) throw IOException("gif encode") else LIMIT }
        val result = run(Source(bytes(gif, 900_000), name = "x.gif"))
        assertEquals(listOf(480, 320, 240, 160), codecs.gifEdges)
        assertTrue(result.gifBecameStill)
        assertEquals("x.jpg", result.items.single().fileName)
    }

    @Test fun compatibleVideoWithinBudgetIsCopied() {
        val result = run(Source(bytes(mp4, 100_000), name = "v.mp4"))
        assertEquals(100_000L, result.items.single().sizeBytes)
        assertTrue(codecs.plans.isEmpty())
    }

    @Test fun incompatibleVideoIsTranscodedWithProgress() {
        codecs.info = codecs.info?.copy(videoMime = "video/hevc")
        val result = run(Source(bytes(mp4, 100_000), name = "v.mov"))
        assertEquals("v.mp4", result.items.single().fileName)
        assertEquals(listOf(0, 50), progress.map { it.percent })
        assertTrue(progress.all { it.isVideo && it.count == 1 })
    }

    @Test fun unknownDimensionsAreNotTranscodedToTwoPixels() {
        codecs.info = codecs.info?.copy(width = 0, height = 0)
        run(Source(bytes(mp4, 2_000_000)))
        assertTrue(codecs.plans.first().shortSide >= 144)
    }

    @Test fun overshootLowersTheBitrate() {
        codecs.videoSize = { if (it == 1) 400_000 else 250_000 }
        run(Source(bytes(mp4, 2_000_000)))
        assertEquals(2, codecs.plans.size)
        assertTrue(codecs.plans[1].videoBitrate < codecs.plans[0].videoBitrate)
        assertEquals(codecs.plans[0].shortSide, codecs.plans[1].shortSide)
    }

    @Test fun bestFittingAttemptIsKept() {
        // over, far under, then a step up that overshoots again
        codecs.videoSize = { listOf(400_000, 100_000, 500_000)[it - 1] }
        val result = run(Source(bytes(mp4, 2_000_000)))
        assertEquals(3, codecs.plans.size)
        assertEquals(100_000L, result.items.single().file.length())
        assertEquals(listOf("a.mp4"), result.items.single().file.parentFile?.list()?.toList())
    }

    @Test fun stepUpThatFitsReplacesTheSmallerResult() {
        codecs.videoSize = { if (it == 1) 100_000 else 250_000 }
        assertEquals(250_000L, run(Source(bytes(mp4, 2_000_000))).items.single().sizeBytes)
    }

    @Test fun encoderThatIgnoresTheBitrateGetsALowerResolution() {
        codecs.videoSize = { if (codecs.plans.last().shortSide > 144) 320_000 else 250_000 }
        run(Source(bytes(mp4, 2_000_000)))
        assertEquals(144, codecs.plans.last().shortSide)
    }

    @Test fun videoThatNeverFitsFails() {
        codecs.videoSize = { 600_000 }
        assertEquals(MediaProblem.VideoFailed, problem(Source(bytes(mp4, 2_000_000))))
        assertTrue(codecs.plans.size in 2..4)
    }

    @Test fun hdrFallsBackToOtherToneMapping() {
        codecs.info = codecs.info?.copy(videoMime = "video/hevc", isHdr = true)
        codecs.unsupported = setOf(ToneMapping.OPEN_GL, ToneMapping.DECODER)
        codecs.videoSize = { 250_000 }
        run(Source(bytes(mp4, 2_000_000)))
        assertEquals(ToneMapping.values().toList(), codecs.toneMappings)
    }

    @Test fun sdrFailureIsNotRetried() {
        codecs.unsupported = setOf(ToneMapping.OPEN_GL)
        assertEquals(MediaProblem.VideoFailed, problem(Source(bytes(mp4, 2_000_000))))
        assertEquals(1, codecs.toneMappings.size)
    }

    @Test fun amrLabelledAsOtherAudioKeepsItsOwnType() {
        val labelled = { data: ByteArray ->
            object : SourceMedia by Source(data, name = "memo.3ga") {
                override fun declaredType() = "audio/mp4"
            }
        }
        val result = run(labelled("....ftyp3gp4....".toByteArray()), labelled("#!AMR\n........".toByteArray()))
        assertEquals(listOf("audio/3gpp", "audio/amr"), result.items.map { it.mimeType })
        assertEquals("memo.3gp", result.items.first().fileName)
    }

    @Test fun encoderOvershootIsNotReportedAsTooLong() {
        codecs.info = codecs.info?.copy(durationMs = 5_000)
        codecs.videoSize = { 600_000 }
        assertEquals(MediaProblem.VideoFailed, problem(Source(bytes(mp4, 2_000_000))))
        assertTrue(codecs.plans.size <= 4)
    }

    @Test fun audioOnlyContainersAreSentAsSound() {
        codecs.audioOnly = true
        codecs.info = null
        val memo = "....ftyp3gp4".toByteArray()
        val result = run(Source(bytes(memo, 5_000), name = "recorded-1.3ga"), Source(bytes(mp4, 5_000), name = "s.mp4"))
        assertEquals(listOf("audio/3gpp", "audio/mp4"), result.items.map { it.mimeType })
        assertEquals("recorded-1.3gp", result.items.first().fileName)
        assertTrue(codecs.plans.isEmpty())
    }

    @Test fun decodeFailureWrappedByGlideRetriesSmaller() {
        codecs.decode = { if (it > 1024) throw ExecutionException(RuntimeException(OutOfMemoryError())) }
        run(Source(bytes(jpeg, 500_000)))
        assertEquals(listOf(2048, 1024), codecs.edges)
    }

    @Test fun cancelStopsGifScaling() {
        codecs.gifWork = { shouldStop ->
            cancelled = true
            assertTrue(shouldStop())
            throw IOException("gif stopped")
        }
        try {
            run(Source(bytes(gif, 900_000)))
            fail()
        } catch (e: CancellationException) {
            assertEquals(listOf(480), codecs.gifEdges)
            assertFalse(output.exists())
        }
    }

    @Test fun slowGifScalingEndsInAStillPicture() {
        codecs.gifWork = { shouldStop ->
            assertFalse(shouldStop())
            clock += 60_000
            assertTrue(shouldStop())
            throw IOException("gif stopped")
        }
        val result = run(Source(bytes(gif, 900_000)))
        assertEquals(listOf(480), codecs.gifEdges)
        assertTrue(result.gifBecameStill)
    }

    private fun webp(size: Int, flags: Int) = TestImages.webp(size, flags)

    @Test fun animatedWebpThatFitsKeepsItsAnimation() {
        val result = run(Source(webp(100_000, 0x02), name = "s.webp"))
        assertEquals("image/webp", result.items.single().mimeType)
        assertFalse(result.gifBecameStill)
        assertTrue(codecs.edges.isEmpty())
    }

    @Test fun animatedWebpTooBigIsReportedAsStill() {
        assertTrue(run(Source(webp(900_000, 0x02))).gifBecameStill)
    }

    @Test fun animatedWebpWithExifKeepsItsAnimationWithoutIt() {
        val result = run(Source(TestImages.webp(100_000, 0x0A, extra = "EXIF")))
        val item = result.items.single()
        assertEquals("image/webp", item.mimeType)
        assertTrue(ImageMetadata.isCleanWebp(item.file.readBytes()))
        assertFalse(result.gifBecameStill)
        assertTrue(codecs.edges.isEmpty())
    }

    @Test fun stillWebpIsReencoded() {
        val result = run(Source(webp(100_000, 0x10)))
        assertEquals("image/jpeg", result.items.single().mimeType)
        assertFalse(result.gifBecameStill)
    }

    @Test fun repairedCopyIsDeletedAfterwards() {
        for (size in listOf(100_000, 50_000_000)) {
            val copy = temp.newFile("copy$size.mov")
            codecs.info = codecs.info?.copy(repaired = copy, durationMs = 600_000)
            runCatching { run(Source(bytes(mp4, size))) }
            assertFalse(copy.exists())
            output.deleteRecursively()
        }
    }

    @Test fun videoTooLongAloneAndTooLargeWithOthers() {
        codecs.info = codecs.info?.copy(durationMs = 600_000)
        val video = Source(bytes(mp4, 50_000_000))
        val alone = problem(video) as MediaProblem.VideoTooLong
        assertTrue(alone.maxSeconds in 1..30)
        assertEquals(300, alone.limitKb)
        assertEquals(MediaProblem.TooLarge(300), problem(video, Source(bytes(pdf, 10))))
    }

    @Test fun unprobeableOrEmptyVideoOutput() {
        codecs.videoSize = { 0 }
        assertEquals(MediaProblem.VideoFailed, problem(Source(bytes(mp4, 2_000_000))))
        codecs.info = null
        assertEquals(MediaProblem.Unreadable, problem(Source(bytes(mp4, 2_000_000))))
    }

    @Test fun otherFilesMustFitAsTheyAre() {
        assertEquals(MediaProblem.TooLarge(300), problem(Source(bytes(pdf, LIMIT))))
    }

    @Test fun underReportedSizeIsCaught() {
        assertEquals(MediaProblem.TooLarge(300), problem(Source(bytes(pdf, LIMIT), reported = 10)))
    }

    @Test fun cancellationDeletesTheOutput() {
        codecs.imageSize = { cancelled = true; 1_000 }
        try {
            run(Source(bytes(jpeg, 1_000)), Source(bytes(jpeg, 1_000)))
            fail()
        } catch (e: CancellationException) {
            assertFalse(output.exists())
        }
    }
}
