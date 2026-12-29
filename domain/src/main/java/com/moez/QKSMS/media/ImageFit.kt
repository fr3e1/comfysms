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

object ImageFit {
    const val MAX_EDGE = 2048
    const val MIN_EDGE = 320
    const val MIN_IMAGE_BYTES = 20L * 1024
    const val MIN_GIF_BYTES = 40L * 1024

    data class Step(val maxEdge: Int, val quality: Int)

    /**
     * First fit step: the longer edge capped at MAX_EDGE, quality 90.
     */
    fun first(width: Int, height: Int): Step {
        return Step(Math.min(MAX_EDGE, Math.max(width, height)), 90)
    }

    /**
     * Next fit step, or null when no further reduction is possible. A target <= 0 yields null.
     */
    fun next(previous: Step, actualBytes: Long, targetBytes: Long): Step? {
        if (targetBytes <= 0) return null
        val ratio = targetBytes.toDouble() / actualBytes
        return when {
            previous.quality > 70 && ratio >= 0.6 -> {
                Step(previous.maxEdge, Math.max(70, previous.quality - 10))
            }
            previous.maxEdge > 320 -> {
                val edge = Math.floor(previous.maxEdge.toDouble() * Math.sqrt(ratio) * 0.95).toInt()
                Step(Math.max(320, edge), Math.min(previous.quality, 75))
            }
            previous.quality > 40 -> {
                Step(previous.maxEdge, Math.max(40, previous.quality - 15))
            }
            else -> null
        }
    }
}
