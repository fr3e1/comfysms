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

object VideoPlanner {
    const val MIN_VIDEO_BPS = 80_000
    const val MAX_VIDEO_BPS = 2_500_000
    const val MIN_AUDIO_BPS = 24_000

    data class Source(val width: Int, val height: Int, val durationMs: Long, val frameRate: Float, val hasAudio: Boolean)

    data class Plan(val videoBitrate: Int, val audioBitrate: Int, val shortSide: Int, val maxFrameRate: Int)

    /**
     * Encoding plan for the target size, or null when the video bitrate would fall below the minimum.
     */
    fun plan(source: Source, targetBytes: Long): Plan? {
        val d = Math.max(1000L, source.durationMs)
        val total = targetBytes.coerceIn(0L, Long.MAX_VALUE / 7360) * 7360 / d
        val audio = when {
            !source.hasAudio -> 0
            total >= 400_000 -> 64_000
            total >= 200_000 -> 32_000
            else -> 24_000
        }
        val video = Math.min(total - audio, MAX_VIDEO_BPS.toLong())
        if (video < MIN_VIDEO_BPS) return null

        val tier = when {
            video >= 1_500_000 -> 720
            video >= 700_000 -> 480
            video >= 300_000 -> 360
            video >= 150_000 -> 240
            else -> 144
        }
        val shortSideRaw = Math.min(tier, Math.min(source.width, source.height))
        val shortSide = Math.max(2, shortSideRaw - shortSideRaw % 2)
        val tierFps = if (video >= 300_000) 30 else 15
        val maxFrameRate =
            if (source.frameRate > 0f) Math.min(tierFps, Math.ceil(source.frameRate.toDouble()).toInt()) else tierFps
        return Plan(video.toInt(), audio, shortSide, maxFrameRate)
    }

    /**
     * Next target size from the previous target, actual size and limit.
     */
    fun nextTarget(previousTarget: Long, actualBytes: Long, limitBytes: Long): Long {
        return previousTarget * limitBytes / Math.max(1L, actualBytes) * 9 / 10
    }

    /**
     * Minimum bytes required for the duration, including audio when present.
     */
    fun minBytes(durationMs: Long, hasAudio: Boolean): Long {
        val minBps = MIN_VIDEO_BPS + (if (hasAudio) MIN_AUDIO_BPS else 0)
        // Corrupt metadata must not wrap negative and make a video look free.
        val d = durationMs.coerceIn(1000L, (Long.MAX_VALUE - 7359) / minBps)
        return (minBps * d + 7359) / 7360
    }

    /**
     * Maximum seconds encodable for the target size, at least 0.
     */
    fun maxSeconds(targetBytes: Long, hasAudio: Boolean): Int {
        val minBps = MIN_VIDEO_BPS + (if (hasAudio) MIN_AUDIO_BPS else 0)
        val v = targetBytes.coerceIn(0L, Long.MAX_VALUE / 7360) * 7360 / minBps / 1000
        return if (v > Int.MAX_VALUE) Int.MAX_VALUE else v.toInt()
    }
}
