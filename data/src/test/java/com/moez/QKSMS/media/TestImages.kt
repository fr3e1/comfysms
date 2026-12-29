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

/** Smallest well-formed picture files, with and without metadata. */
internal object TestImages {
    private fun hex(text: String) = text.split(' ').map { it.toInt(16).toByte() }.toByteArray()
    private fun text(value: String) = value.toByteArray(Charsets.ISO_8859_1)

    private fun segment(marker: Int, body: ByteArray) =
        byteArrayOf(0xFF.toByte(), marker.toByte(), ((body.size + 2) shr 8).toByte(), (body.size + 2).toByte()) + body

    /** With [gps], an EXIF block whose first directory points to a GPS directory holding the latitude reference. */
    fun jpeg(gps: Boolean = false): ByteArray {
        val exif = text("Exif\u0000\u0000") + hex(
            "4D 4D 00 2A 00 00 00 08 " +
                "00 01 88 25 00 04 00 00 00 01 00 00 00 1A 00 00 00 00 " +
                "00 01 00 01 00 02 00 00 00 02 4E 00 00 00 00 00 00 00"
        )
        return hex("FF D8") +
            segment(0xE0, text("JFIF\u0000") + hex("01 01 00 00 01 00 01 00 00")) +
            (if (gps) segment(0xE1, exif) else ByteArray(0)) +
            segment(0xDB, ByteArray(65)) +
            segment(0xDA, hex("01 01 00 00 3F 00")) +
            hex("12 34 FF D9")
    }

    fun gif(comment: String? = null): ByteArray {
        val block = if (comment == null) ByteArray(0) else
            hex("21 FE") + byteArrayOf(comment.length.toByte()) + text(comment) + hex("00")
        return text("GIF89a") + hex("01 00 01 00 80 00 00 00 00 00 FF FF FF") +
            hex("21 FF 0B") + text("NETSCAPE2.0") + hex("03 01 00 00 00") +
            block +
            hex("2C 00 00 00 00 01 00 01 00 00 02 02 44 01 00 3B")
    }

    /** A RIFF file of exactly [size] bytes: VP8X with [flags], filler, and optionally one more chunk. */
    fun webp(size: Int, flags: Int, extra: String? = null): ByteArray {
        fun chunk(name: String, body: ByteArray) =
            text(name) + ByteArray(4) { (body.size shr (8 * it)).toByte() } + body
        val head = chunk("VP8X", ByteArray(10).also { it[0] = flags.toByte() })
        val tail = if (extra == null) ByteArray(0) else chunk(extra, ByteArray(2))
        val filler = chunk("ANMF", ByteArray(size - 12 - head.size - tail.size - 8))
        val body = text("WEBP") + head + filler + tail
        return chunk("RIFF", body)
    }
}
