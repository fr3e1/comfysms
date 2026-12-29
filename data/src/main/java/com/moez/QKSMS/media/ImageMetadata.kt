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

/** Tells whether a picture file carries metadata (EXIF, GPS, XMP, comments) that must not be sent. */
internal object ImageMetadata {

    /** True only for a JPEG made of picture data, a JFIF header and a colour profile. Anything else: re-encode. */
    fun isCleanJpeg(bytes: ByteArray): Boolean {
        if (!bytes.matches(0, "\u00ff\u00d8") || !bytes.matches(bytes.size - 2, "\u00ff\u00d9")) return false
        // covers EXIF blocks of pictures appended behind the first one
        if (bytes.indexOfText("Exif\u0000\u0000") >= 0) return false
        var at = 2
        while (at + 4 <= bytes.size && bytes.unsigned(at) == 0xFF) {
            val marker = bytes.unsigned(at + 1)
            if (marker == START_OF_SCAN) return true
            val length = bytes.unsigned(at + 2) * 256 + bytes.unsigned(at + 3)
            val harmless = marker == 0xE0 || marker == 0xDB || marker == 0xDD || marker in 0xC0..0xCF ||
                (marker == 0xE2 && bytes.matches(at + 4, "ICC_PROFILE\u0000"))
            if (!harmless || length < 2) return false
            at += 2 + length
        }
        return false
    }

    /** True for a WebP without EXIF or XMP chunks and nothing behind its last chunk. */
    fun isCleanWebp(bytes: ByteArray): Boolean {
        if (!bytes.matches(0, "RIFF") || !bytes.matches(8, "WEBP")) return false
        var at = 12
        while (at + 8 <= bytes.size) {
            if (bytes.matches(at, "EXIF") || bytes.matches(at, "XMP ")) return false
            var length = 0L
            for (i in 3 downTo 0) length = length * 256 + bytes.unsigned(at + 4 + i)
            val next = at + 8 + length + length % 2
            if (next > bytes.size) return false
            at = next.toInt()
        }
        return at == bytes.size
    }

    /**
     * The extended WebP without its EXIF and XMP chunks, their header flags and anything behind the last chunk; the
     * animation stays. Null when the file is cut short or malformed.
     */
    fun cleanWebp(bytes: ByteArray): ByteArray? {
        if (!bytes.matches(0, "RIFF") || !bytes.matches(8, "WEBP") || !bytes.matches(12, "VP8X")) return null
        val output = ByteArrayOutputStream(bytes.size)
        output.write(bytes, 0, 12)
        val end = minOf(bytes.size.toLong(), 8 + bytes.littleEndian(4))
        var at = 12
        while (at + 8 <= end) {
            val length = bytes.littleEndian(at + 4)
            val next = at + 8 + length + length % 2
            if (next > end) return null
            if (!bytes.matches(at, "EXIF") && !bytes.matches(at, "XMP ")) output.write(bytes, at, next.toInt() - at)
            at = next.toInt()
        }
        val cleaned = output.toByteArray()
        if (at.toLong() != end || cleaned.size < 30) return null
        // flags byte of VP8X: 0x08 says there is EXIF, 0x04 XMP
        cleaned[20] = (cleaned.unsigned(20) and 0x0C.inv()).toByte()
        for (i in 0..3) cleaned[4 + i] = ((cleaned.size - 8) shr (8 * i)).toByte()
        return cleaned
    }

    private fun ByteArray.littleEndian(at: Int): Long =
        (3 downTo 0).fold(0L) { value, i -> value * 256 + unsigned(at + i) }

    /**
     * The GIF without comments, application data other than the loop count, and anything behind the end.
     * Null when the file is cut short or malformed.
     */
    fun cleanGif(bytes: ByteArray): ByteArray? {
        if (!bytes.matches(0, "GIF8") || bytes.size < 13) return null
        val output = ByteArrayOutputStream(bytes.size)
        var at = 13 + colorTableBytes(bytes.unsigned(10))
        if (at > bytes.size) return null
        output.write(bytes, 0, at)
        while (at < bytes.size) {
            val start = at
            var keep = true
            when (bytes.unsigned(at)) {
                TRAILER -> {
                    output.write(TRAILER)
                    return output.toByteArray()
                }
                IMAGE -> {
                    if (at + 10 > bytes.size) return null
                    // descriptor, local colour table, code size
                    at += 10 + colorTableBytes(bytes.unsigned(at + 9)) + 1
                }
                EXTENSION -> {
                    if (at + 2 > bytes.size) return null
                    val label = bytes.unsigned(at + 1)
                    keep = label == GRAPHIC_CONTROL || label == PLAIN_TEXT ||
                        label == APPLICATION && LOOP_BLOCKS.any { bytes.matches(at + 3, it) }
                    at += 2
                }
                else -> return null
            }
            at = skipSubBlocks(bytes, at) ?: return null
            if (keep) output.write(bytes, start, at - start)
        }
        return null
    }

    private fun skipSubBlocks(bytes: ByteArray, from: Int): Int? {
        var at = from
        while (at < bytes.size) {
            val length = bytes.unsigned(at)
            at += 1 + length
            if (length == 0) return at
        }
        return null
    }

    private fun colorTableBytes(flags: Int) = if (flags and 0x80 != 0) 3 * (2 shl (flags and 7)) else 0

    private fun ByteArray.unsigned(at: Int) = this[at].toInt() and 0xFF

    private fun ByteArray.matches(at: Int, text: String): Boolean =
        at >= 0 && at + text.length <= size && text.indices.all { unsigned(at + it) == text[it].code }

    private fun ByteArray.indexOfText(text: String): Int =
        (0..size - text.length).firstOrNull { matches(it, text) } ?: -1

    private const val START_OF_SCAN = 0xDA
    private const val TRAILER = 0x3B
    private const val IMAGE = 0x2C
    private const val EXTENSION = 0x21
    private const val GRAPHIC_CONTROL = 0xF9
    private const val PLAIN_TEXT = 0x01
    private const val APPLICATION = 0xFF
    private val LOOP_BLOCKS = listOf("NETSCAPE2.0", "ANIMEXTS1.0")
}
