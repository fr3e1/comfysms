/*
 * Copyright (C) 2026 ComfySMS contributors.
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
package dev.octoshrimpy.quik.feature.chatbackground

object BoxBlur {

    /**
     * 3 passes of horizontal + vertical box blur on the colour channels (edges extended); every pixel keeps its own
     * alpha. radius <= 0 -> copy; IllegalArgumentException if pixels.size != width * height.
     */
    fun blur(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
        require(width >= 0 && height >= 0 && pixels.size.toLong() == width.toLong() * height) {
            "pixels.size ${pixels.size} != width * height"
        }
        if (radius <= 0 || pixels.isEmpty()) return pixels.copyOf()

        var current = pixels.copyOf()
        var scratch = IntArray(pixels.size)
        repeat(3) {
            for (y in 0 until height) boxLine(current, y * width, 1, width, scratch, radius)
            for (x in 0 until width) boxLine(scratch, x, width, height, current, radius)
        }
        for (i in current.indices) current[i] = (pixels[i] and 0xFF000000.toInt()) or (current[i] and 0x00FFFFFF)
        return current
    }

    /** Blurs one line of [count] pixels starting at [offset] with [stride] between them, from [src] into [dst]. */
    private fun boxLine(src: IntArray, offset: Int, stride: Int, count: Int, dst: IntArray, radius: Int) {
        val size = 2 * radius + 1
        val half = size / 2
        val last = count - 1
        var r = 0
        var g = 0
        var b = 0
        for (i in -radius..radius) {
            val p = src[offset + i.coerceIn(0, last) * stride]
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
        }
        for (i in 0 until count) {
            dst[offset + i * stride] = 0xFF000000.toInt() or
                (((r + half) / size) shl 16) or (((g + half) / size) shl 8) or ((b + half) / size)
            val add = src[offset + (i + radius + 1).coerceIn(0, last) * stride]
            val drop = src[offset + (i - radius).coerceIn(0, last) * stride]
            r += ((add shr 16) and 0xFF) - ((drop shr 16) and 0xFF)
            g += ((add shr 8) and 0xFF) - ((drop shr 8) and 0xFF)
            b += (add and 0xFF) - (drop and 0xFF)
        }
    }
}
