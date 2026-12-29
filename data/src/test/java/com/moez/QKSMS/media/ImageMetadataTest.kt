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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageMetadataTest {

    @Test fun gpsTaggedJpegIsNotClean() {
        assertTrue(ImageMetadata.isCleanJpeg(TestImages.jpeg()))
        assertFalse(ImageMetadata.isCleanJpeg(TestImages.jpeg(gps = true)))
        // a second picture appended behind the first, with its own EXIF
        assertFalse(ImageMetadata.isCleanJpeg(TestImages.jpeg() + TestImages.jpeg(gps = true)))
    }

    @Test fun damagedJpegIsNotClean() {
        val jpeg = TestImages.jpeg()
        assertFalse(ImageMetadata.isCleanJpeg(jpeg.copyOf(jpeg.size - 1)))
        assertFalse(ImageMetadata.isCleanJpeg(ByteArray(0)))
        assertFalse(ImageMetadata.isCleanJpeg(byteArrayOf(-1, -40, -1, -39)))
    }

    @Test fun gifKeepsLoopAndFrameButNoComment() {
        assertArrayEquals(TestImages.gif(), ImageMetadata.cleanGif(TestImages.gif(comment = "here")))
        assertArrayEquals(TestImages.gif(), ImageMetadata.cleanGif(TestImages.gif() + "tail".toByteArray()))
        assertNull(ImageMetadata.cleanGif(TestImages.gif().copyOf(30)))
        assertNull(ImageMetadata.cleanGif(ByteArray(3)))
    }

    @Test fun webpLosesExifAndXmpButKeepsItsFrames() {
        for (chunk in listOf("EXIF", "XMP ")) {
            val cleaned = ImageMetadata.cleanWebp(TestImages.webp(200, 0x0E, chunk))!!
            // header, VP8X and the frame chunk: the flags keep "animated" only, the RIFF size matches
            assertArrayEquals(TestImages.webp(190, 0x02), cleaned)
        }
        assertNull(ImageMetadata.cleanWebp(TestImages.webp(200, 2).copyOf(150)))
    }

    @Test fun webpWithExifOrXmpIsNotClean() {
        assertTrue(ImageMetadata.isCleanWebp(TestImages.webp(200, 2)))
        assertFalse(ImageMetadata.isCleanWebp(TestImages.webp(200, 2, "EXIF")))
        assertFalse(ImageMetadata.isCleanWebp(TestImages.webp(200, 2, "XMP ")))
        assertFalse(ImageMetadata.isCleanWebp(TestImages.webp(200, 2) + byteArrayOf(1)))
    }
}
