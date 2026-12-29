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

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/**
 * Finds a recording place in an MP4/3GP file. The platform's metadata reader only reports the `\u00a9xyz` atom, not
 * the 3GPP `loci` box, so the boxes are searched.
 */
internal object VideoMetadata {
    private const val MAX_HEADER_BYTES = 8L * 1024 * 1024
    private val MARKS = listOf("loci", "\u00a9xyz", "location.ISO6709")

    /** True also when the boxes around the media data can't be read: the file is then rewritten to be sure. */
    fun mayCarryLocation(input: InputStream): Boolean {
        val data = DataInputStream(input)
        var searched = 0L
        while (true) {
            val first = data.read()
            if (first < 0) return false
            try {
                var size = first.toLong()
                repeat(3) { size = size shl 8 or data.readUnsignedByte().toLong() }
                val type = String(ByteArray(4).also(data::readFully), Charsets.ISO_8859_1)
                var headerBytes = 8
                if (size == 1L) {
                    size = data.readLong()
                    headerBytes = 16
                }
                // size 0: the box runs to the end of the file
                if (size == 0L) return type != "mdat"
                val body = size - headerBytes
                if (body < 0) return true
                if (type == "mdat") {
                    skipFully(data, body)
                } else {
                    searched += body
                    if (searched > MAX_HEADER_BYTES) return true
                    val text = String(ByteArray(body.toInt()).also(data::readFully), Charsets.ISO_8859_1)
                    if (MARKS.any { it in text }) return true
                }
            } catch (e: EOFException) {
                return true
            }
        }
    }

    private fun skipFully(data: DataInputStream, count: Long) {
        var left = count
        while (left > 0) {
            val skipped = data.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                data.readByte()
                left--
            }
        }
    }
}
