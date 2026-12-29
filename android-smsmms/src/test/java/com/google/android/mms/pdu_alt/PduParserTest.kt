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
package com.google.android.mms.pdu_alt

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** PDUs come from the network: bad ones must give null, never an Error or a crash. */
class PduParserTest {

    // made by tools/fake-mmsc/pdu.py: retrieve_conf([media part, "hi"])
    private val image = hex(
        "8c84985431008d928b4d310085046553f1008918802b31353535313233303030302f545950453d504c4d4e00972b3135353535" +
        "3231353535382f545950453d504c4d4e00840db389696d6167652f6a70656700021016089e85612e6a7067008e612e6a706700" +
        "ffd8ffe000104a46494600010100000100010000ffd90b02038381ea8e742e747874006869"
    )
    private val video = hex(
        "8c84985431008d928b4d310085046553f1008918802b31353535313233303030302f545950453d504c4d4e00972b3135353535" +
        "3231353535382f545950453d504c4d4e00840cb389766964656f2f6d70340002191811766964656f2f6d70340085762e6d7034" +
        "008e762e6d70340000000018667479706d703432000000006d70343269736f6d0b02038381ea8e742e747874006869"
    )

    // m-retrieve-conf, version, date, content type multipart.mixed
    private val prefix = hex("8c848d928504" + "6553f100" + "84a3")
    private val alternative = 0xa6.toByte()
    private val textPart = hex("01" + "02" + "83" + "6869")

    private fun parse(bytes: ByteArray) = PduParser(bytes, true).parse()

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun uintvar(value: Int): ByteArray {
        var rest = value ushr 7
        var out = byteArrayOf((value and 0x7F).toByte())
        while (rest > 0) {
            out = byteArrayOf((rest and 0x7F or 0x80).toByte()) + out
            rest = rest ushr 7
        }
        return out
    }

    private fun nested(levels: Int): ByteArray {
        var parts = byteArrayOf(1) + textPart
        repeat(levels) { parts = byteArrayOf(1, 1) + uintvar(parts.size) + alternative + parts }
        return prefix + parts
    }

    private fun parts(bytes: ByteArray): List<PduPart> {
        val body = (parse(bytes) as RetrieveConf).body
        return (0 until body.partsNum).map(body::getPart)
    }

    @Test fun imageAndVideoStillParse() {
        for ((pdu, type) in listOf(image to "image/jpeg", video to "video/mp4")) {
            val media = parts(pdu).first { String(it.contentType) == type }
            assertEquals(2, parts(pdu).size)
            assertEquals(if (type == "image/jpeg") 22 else 24, media.data.size)
        }
        assertArrayEquals("hi".toByteArray(), parts(image).first { String(it.contentType) == "text/plain" }.data)
    }

    @Test fun hugeDeclaredLengthIsRejected() {
        assertNull(parse(prefix + hex("0101" + "87ffffff7f" + "9e")))
    }

    @Test fun hugeValueLengthsAreRejected() {
        assertNull(parse(hex("8c848d92961f87ffffff7f")))
        assertNull(parse(prefix.dropLast(1).toByteArray() + hex("1f87ffffff7f83")))
    }

    @Test fun emptyAlternativeIsRejected() {
        assertNull(parse(prefix + byteArrayOf(1, 1, 1, alternative, 0)))
    }

    @Test fun ordinaryAlternativeStillParses() {
        assertNotNull(parse(nested(1)))
        assertNotNull(parse(nested(8)))
    }

    @Test fun deepNestingIsRejected() {
        assertNull(parse(nested(9)))
        assertNull(parse(nested(5000)))
    }

    @Test fun partCountIsLimited() {
        val part = hex("010083")
        fun message(count: Int) = prefix + uintvar(count) + ByteArray(count * part.size) { part[it % part.size] }
        assertEquals(500, parts(message(500)).size)
        assertNull(parse(message(501)))
    }

    @Test fun truncatedPdusNeverThrow() {
        for (pdu in listOf(image, video, nested(3))) {
            for (length in 0 until pdu.size) parse(pdu.copyOf(length))
        }
    }

    @Test fun pduCutInsideItsDataIsRejected() {
        assertNull(parse(image.copyOf(image.size - 1)))
        assertNull(parse(video.copyOf(video.size - 20)))
    }

    @Test(timeout = 30_000) fun damagedBytesNeverThrowOrHang() {
        val random = java.util.Random(1)
        repeat(20_000) {
            val damaged = (if (it % 2 == 0) image else video).clone()
            repeat(1 + random.nextInt(4)) { damaged[random.nextInt(damaged.size)] = random.nextInt(256).toByte() }
            parse(damaged)
        }
    }
}
