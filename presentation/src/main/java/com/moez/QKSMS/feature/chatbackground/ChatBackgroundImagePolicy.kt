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

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ChatBackgroundImagePolicy {

    const val MAX_INPUT_BYTES = 20L * 1024 * 1024
    const val MAX_EDGE_PX = 2048
    const val MAX_SOURCE_EDGE_PX = 16384
    const val JPEG_QUALITY = 90

    /** null (size unknown) is accepted because the copy itself is still capped at [MAX_INPUT_BYTES]. */
    fun acceptSize(sizeBytes: Long?): Boolean = sizeBytes == null || (sizeBytes > 0 && sizeBytes <= MAX_INPUT_BYTES)

    fun acceptDimensions(width: Int, height: Int): Boolean =
        width > 0 && height > 0 && max(width, height) <= MAX_SOURCE_EDGE_PX

    const val MAX_DECODE_PIXELS = 16_000_000L

    /**
     * Largest power of two s such that max(w, h) / s >= [MAX_EDGE_PX] (the decoded long edge stays below
     * 2 x [MAX_EDGE_PX]), then raised until the decoded size is at most [MAX_DECODE_PIXELS] pixels.
     */
    fun inSampleSize(width: Int, height: Int): Int {
        val longest = max(width, height)
        var sample = 1
        while (longest / (sample * 2) >= MAX_EDGE_PX) sample *= 2
        while (width.toLong() / sample * (height.toLong() / sample) > MAX_DECODE_PIXELS) sample *= 2
        return sample
    }

    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = min(1.0, MAX_EDGE_PX / max(width, height).toDouble())
        return Pair(max(1, (width * scale).roundToInt()), max(1, (height * scale).roundToInt()))
    }

}
