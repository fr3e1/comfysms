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

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the real transcoder and image encoder on a device. Inputs are read from the test app's `files/in/`
 * (land10, land20, port10, port20 `.mp4` at 1080p with sound, loc.mp4 with a location tag, noisy.jpg at 12 MP);
 * outputs are left in `files/out/`.
 */
class TranscodeDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val input = File(context.filesDir, "in")
    private val videos = VideoTranscoder(context)
    private val images = ImagePreparer(context)
    private val gifs = GifPreparer(context)

    private class FileSource(val file: File) : SourceMedia {
        override fun ownFile(): File? = null
        override fun declaredType(): String? = null
        override fun name(): String = file.name
        override fun reportedSize(): Long = file.length()
        override fun open(): InputStream = file.inputStream()
    }

    private val codecs = object : MediaCodecs {
        private fun SourceMedia.uri() = Uri.fromFile((this as FileSource).file)
        override fun probeVideo(source: SourceMedia) = videos.probe(source.uri())
        override fun isAudioOnly(source: SourceMedia) = videos.isAudioOnly(source.uri())
        override fun <T> withImage(source: SourceMedia, maxEdge: Int, block: (ImageEncoder) -> T): T =
            images.withImage(source.uri(), maxEdge, block)
        override fun scaleGif(source: SourceMedia, maxEdge: Int, shouldStop: () -> Boolean): ByteArray =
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

    private fun prepare(name: String, limitKb: Int): PreparedFile {
        val output = File(context.filesDir, "out/${name.substringBefore('.')}-$limitKb")
        output.deleteRecursively()
        val pipeline = MediaPipeline(codecs, { output }, { false }, {})
        return pipeline.run(listOf(FileSource(File(input, name))), limitKb * 1024, 1, 0).items.single()
    }

    private fun boxes(file: File): List<Pair<String, Long>> = RandomAccessFile(file, "r").use {
        val found = mutableListOf<Pair<String, Long>>()
        var at = 0L
        while (at + 8 <= it.length()) {
            it.seek(at)
            var size = it.readInt().toLong() and 0xFFFFFFFFL
            val type = ByteArray(4).also(it::readFully).toString(Charsets.US_ASCII)
            if (size == 1L) size = it.readLong()
            if (size == 0L) size = it.length() - at
            assertTrue("bad box $type", size >= 8)
            found += type to size
            at += size
        }
        assertEquals("boxes must cover the file", it.length(), at)
        found
    }

    private fun checkVideo(name: String, limitKb: Int) {
        val result = prepare(name, limitKb)
        val boxes = boxes(result.file)
        val padding = boxes.filter { it.first == "free" || it.first == "skip" }.sumOf { it.second }
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(result.file.path)
        fun value(key: Int) = retriever.extractMetadata(key)
        val report = "RESULT $name limit=$limitKb size=${result.sizeBytes} " +
            "share=${result.sizeBytes * 100 / (limitKb * 1024)}% " +
            "${value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)}x" +
            "${value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)} " +
            "rotation=${value(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)} " +
            "audio=${value(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)} " +
            "location=${value(MediaMetadataRetriever.METADATA_KEY_LOCATION)} boxes=$boxes"
        val location = value(MediaMetadataRetriever.METADATA_KEY_LOCATION)
        retriever.release()
        Log.i(TAG, report)
        assertTrue(report, result.sizeBytes <= limitKb * 1024)
        assertTrue(report, padding < 1024)
        assertEquals(report, null, location)
        assertTrue("sound was lost: $report", report.contains("audio=yes"))
    }

    private fun checkAll(name: String) {
        val failed = listOf(300, 600, 1024).mapNotNull { limit ->
            runCatching { checkVideo(name, limit) }.exceptionOrNull()?.let {
                Log.i(TAG, "RESULT $name limit=$limit FAILED $it")
                "$limit: $it"
            }
        }
        assertTrue(failed.toString(), failed.isEmpty())
    }

    @Test fun landscape10s() = checkAll("land10.mp4")
    @Test fun landscape20s() = checkAll("land20.mp4")
    @Test fun portrait10s() = checkAll("port10.mp4")
    @Test fun portrait20s() = checkAll("port20.mp4")

    @Test fun locationIsRemuxedAway() {
        fun located(file: File) = file.inputStream().use(VideoMetadata::mayCarryLocation)
        assertTrue("the input must carry a location", located(File(input, "loc.mp4")))
        checkVideo("loc.mp4", 600)
        assertTrue(!located(File(context.filesDir, "out/loc-600/0/loc.mp4")))
    }

    @Test fun noisyPhotoKeepsItsSize() {
        for (limit in listOf(300, 600, 1024)) {
            val result = prepare("noisy.jpg", limit)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(result.file.path, bounds)
            val report = "RESULT noisy.jpg limit=$limit size=${result.sizeBytes} " +
                "share=${result.sizeBytes * 100 / (limit * 1024)}% ${bounds.outWidth}x${bounds.outHeight}"
            Log.i(TAG, report)
            assertTrue(report, maxOf(bounds.outWidth, bounds.outHeight) >= ImageFit.PREFERRED_EDGE)
            assertTrue(report, result.sizeBytes <= limit * 1024)
        }
    }

    @Test fun quickTimeLayoutIsSentWithoutLocation() = checkVideo("qt.mp4", 600)

    @Test fun quickTimeMovieIsSentWithoutLocation() = checkVideo("realqt.mov", 600)

    /** Delays in hundredths of a second, from the graphic control blocks. */
    private fun delays(gif: ByteArray): List<Int> = (0 until gif.size - 7)
        .filter { gif[it] == 0x21.toByte() && gif[it + 1] == 0xF9.toByte() && gif[it + 2] == 4.toByte() }
        .map { (gif[it + 4].toInt() and 0xFF) + 256 * (gif[it + 5].toInt() and 0xFF) }

    @Test fun shrunkGifKeepsItsDelays() {
        val source = delays(File(input, "anim.gif").readBytes())
        val result = delays(prepare("anim.gif", 600).file.readBytes())
        Log.i(TAG, "RESULT anim.gif delays in=$source out=$result")
        assertEquals(source, result)
    }

    private companion object {
        const val TAG = "TranscodeDevice"
    }
}
