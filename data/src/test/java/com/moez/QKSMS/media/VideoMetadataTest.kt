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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMetadataTest {

    private fun box(type: String, body: ByteArray) =
        ByteArray(4) { ((body.size + 8) shr (24 - 8 * it)).toByte() } + type.toByteArray(Charsets.ISO_8859_1) + body

    private fun located(vararg boxes: ByteArray) =
        VideoMetadata.mayCarryLocation(ByteArrayInputStream(boxes.fold(ByteArray(0), ByteArray::plus)))

    private val ftyp = box("ftyp", "isom".toByteArray())
    private val media = box("mdat", "loci inside the picture data".toByteArray())

    @Test fun findsBothKindsOfLocationBox() {
        for (type in listOf("loci", "\u00a9xyz")) {
            assertTrue(located(ftyp, media, box("moov", box("udta", box(type, ByteArray(10))))))
        }
    }

    @Test fun mediaDataIsNotSearched() {
        assertFalse(located(ftyp, media, box("moov", box("mvhd", ByteArray(20)))))
    }

    @Test fun unreadableBoxesCountAsLocated() {
        val moov = box("moov", ByteArray(20))
        assertTrue(located(ftyp, moov.copyOf(moov.size - 1)))
        assertTrue(located(ftyp, byteArrayOf(0, 0, 0, 3) + "moov".toByteArray()))
        assertTrue(located(ftyp, ByteArray(3)))
    }
}
