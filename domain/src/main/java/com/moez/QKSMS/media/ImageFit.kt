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

    /** A photo is kept at least this large on its long edge as long as quality [MIN_PREFERRED_QUALITY] fits. */
    const val PREFERRED_EDGE = 1024
    private const val MIN_PREFERRED_QUALITY = 50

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
            previous.maxEdge == PREFERRED_EDGE && previous.quality > MIN_PREFERRED_QUALITY -> {
                Step(PREFERRED_EDGE, Math.max(MIN_PREFERRED_QUALITY, previous.quality - 15))
            }
            previous.maxEdge > 320 -> {
                var edge = Math.floor(previous.maxEdge.toDouble() * Math.sqrt(ratio) * 0.95).toInt()
                // try quality at the preferred size before going below it
                if (previous.maxEdge > PREFERRED_EDGE) edge = Math.max(PREFERRED_EDGE, edge)
                Step(Math.max(320, edge), Math.min(previous.quality, 75))
            }
            previous.quality > 40 -> {
                Step(previous.maxEdge, Math.max(40, previous.quality - 15))
            }
            else -> null
        }
    }

    /**
     * A step between one that fits and a larger one that didn't, to use more of the budget; null when they are
     * already close.
     */
    fun between(fits: Step, tooBig: Step): Step? = when {
        tooBig.maxEdge - fits.maxEdge > fits.maxEdge / 10 ->
            Step((fits.maxEdge + tooBig.maxEdge) / 2, fits.quality)
        tooBig.quality - fits.quality >= 10 -> Step(fits.maxEdge, (fits.quality + tooBig.quality) / 2)
        else -> null
    }
}
