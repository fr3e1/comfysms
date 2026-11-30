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

import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.util.Preferences
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure colour maths; no android.graphics.Color. */
object ColorMath {

    /** [h 0..360, s 0..1, v 0..1] of an ARGB colour (alpha ignored). */
    fun toHsv(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * ((b - r) / delta + 2f)
            else -> 60f * ((r - g) / delta + 4f)
        }
        val s = if (maxC == 0f) 0f else delta / maxC
        return floatArrayOf(if (h < 0f) h + 360f else h, s, maxC)
    }

    /** Opaque ARGB from h (any degrees, wrapped), s and v (clamped 0..1). */
    fun fromHsv(h: Float, s: Float, v: Float): Int {
        val sat = s.coerceIn(0f, 1f)
        val value = v.coerceIn(0f, 1f)
        val hue = ((h % 360f) + 360f) % 360f
        val c = value * sat
        val x = c * (1f - Math.abs((hue / 60f) % 2f - 1f))
        val m = value - c
        val (r, g, b) = when ((hue / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun channel(f: Float) = ((f + m) * 255f).roundToInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }
}

data class ImageStatsResult(val meanLuma: Float, val seed: Int)

object ImageStats {

    private const val BUCKETS = 36

    /**
     * meanLuma = mean ContrastUtils.relativeLuminance (0..1); seed = average RGB of the most populated 10 degree hue
     * bucket (36 buckets) among pixels with s >= 0.25 and 0.15 <= v <= 0.95, else the average RGB of all pixels.
     * Empty -> ImageStatsResult(CHAT_BG_LUMA_UNKNOWN, CHAT_BG_SEED_NONE). The seed is opaque.
     */
    fun compute(pixels: IntArray): ImageStatsResult {
        if (pixels.isEmpty()) return ImageStatsResult(Preferences.CHAT_BG_LUMA_UNKNOWN, Preferences.CHAT_BG_SEED_NONE)

        var luma = 0.0
        val count = LongArray(BUCKETS)
        val sums = Array(BUCKETS) { LongArray(3) }
        val all = LongArray(3)
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma += ContrastUtils.relativeLuminance(p)
            all[0] += r.toLong(); all[1] += g.toLong(); all[2] += b.toLong()

            val hsv = ColorMath.toHsv(p)
            if (hsv[1] >= 0.25f && hsv[2] >= 0.15f && hsv[2] <= 0.95f) {
                val bucket = (hsv[0] / 10f).toInt().coerceIn(0, BUCKETS - 1)
                count[bucket]++
                sums[bucket][0] += r.toLong(); sums[bucket][1] += g.toLong(); sums[bucket][2] += b.toLong()
            }
        }

        var best = -1
        for (i in 0 until BUCKETS) if (count[i] > 0 && (best < 0 || count[i] > count[best])) best = i
        val seed = if (best >= 0) average(sums[best], count[best]) else average(all, pixels.size.toLong())
        return ImageStatsResult((luma / pixels.size).toFloat().coerceIn(0f, 1f), seed)
    }

    /** ensureStats decision: luma == CHAT_BG_LUMA_UNKNOWN (or < 0) && fileExists. */
    fun needsCompute(luma: Float, fileExists: Boolean): Boolean =
        (luma.isNaN() || luma < 0f) && fileExists

    private fun average(sum: LongArray, n: Long): Int {
        fun channel(i: Int) = ((sum[i] + n / 2) / n).toInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
    }
}

data class BubblePair(val incoming: Int, val outgoing: Int)

object MatchedColors {

    /**
     * seed == CHAT_BG_SEED_NONE -> null. Else, with (h, s) = ColorMath.toHsv(seed):
     * day: incoming = (h, min(s, 0.60), 0.80), outgoing = (h, min(s, 0.25), 0.93);
     * night: incoming = (h, min(s, 0.60), 0.45), outgoing = (h, min(s, 0.25), 0.28).
     */
    fun forSeed(seed: Int, isNight: Boolean): BubblePair? {
        if (seed == Preferences.CHAT_BG_SEED_NONE) return null
        val hsv = ColorMath.toHsv(seed)
        val incomingSat = min(hsv[1], 0.60f)
        val outgoingSat = min(hsv[1], 0.25f)
        return if (isNight) {
            BubblePair(ColorMath.fromHsv(hsv[0], incomingSat, 0.45f), ColorMath.fromHsv(hsv[0], outgoingSat, 0.28f))
        } else {
            BubblePair(ColorMath.fromHsv(hsv[0], incomingSat, 0.80f), ColorMath.fromHsv(hsv[0], outgoingSat, 0.93f))
        }
    }
}
