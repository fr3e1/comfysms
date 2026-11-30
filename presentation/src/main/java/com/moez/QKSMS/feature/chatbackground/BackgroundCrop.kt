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

data class CropRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

object BackgroundCrop {

    const val MAX_RENDER_LONG_EDGE = 1080

    /**
     * The render target: the window aspect (displayW:displayH) scaled so the long edge is <= MAX_RENDER_LONG_EDGE,
     * each side >= 1. All backgrounds are rendered at this one aspect (ADR-043).
     */
    fun renderSize(displayW: Int, displayH: Int): Pair<Int, Int> {
        val w = max(displayW, 1)
        val h = max(displayH, 1)
        val scale = min(1.0, MAX_RENDER_LONG_EDGE / max(w, h).toDouble())
        return Pair(max(1, (w * scale).roundToInt()), max(1, (h * scale).roundToInt()))
    }

    /**
     * Source rect for an outW x outH target: the largest rect with the target's aspect inside the image, divided by
     * zoom (clamped 1..3), centred on (focusX*imgW, focusY*imgH), then shifted to stay inside. Integer edges within
     * the image, width/height >= 1.
     */
    fun sourceRect(
        imgW: Int, imgH: Int, outW: Int, outH: Int, focusX: Float, focusY: Float, zoom: Float
    ): CropRect {
        val iw = max(imgW, 1)
        val ih = max(imgH, 1)
        val (windowW, windowH) = windowSize(iw, ih, outW, outH, zoom)
        val w = windowW.roundToInt().coerceIn(1, iw)
        val h = windowH.roundToInt().coerceIn(1, ih)
        val cx = BackgroundResolver.clampUnit(focusX) * iw.toDouble()
        val cy = BackgroundResolver.clampUnit(focusY) * ih.toDouble()
        val left = (cx - w / 2.0).roundToInt().coerceIn(0, iw - w)
        val top = (cy - h / 2.0).roundToInt().coerceIn(0, ih - h)
        return CropRect(left, top, left + w, top + h)
    }

    /**
     * New focus after a drag of (dxPx, dyPx) on an outW x outH preview, so the image follows the finger; clamped 0..1.
     */
    fun panFocus(
        focusX: Float, focusY: Float, dxPx: Float, dyPx: Float, imgW: Int, imgH: Int,
        outW: Int, outH: Int, zoom: Float
    ): Pair<Float, Float> {
        if (imgW <= 0 || imgH <= 0 || outW <= 0 || outH <= 0) {
            return Pair(BackgroundResolver.clampUnit(focusX), BackgroundResolver.clampUnit(focusY))
        }
        val (windowW, windowH) = windowSize(imgW, imgH, outW, outH, zoom)
        val imageDx = dxPx.toDouble() * windowW / outW
        val imageDy = dyPx.toDouble() * windowH / outH
        val x = BackgroundResolver.clampUnit(focusX) - imageDx / imgW
        val y = BackgroundResolver.clampUnit(focusY) - imageDy / imgH
        return Pair(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f))
    }

    /** Size in image pixels of the visible window: the largest rect with the target aspect, divided by zoom. */
    private fun windowSize(imgW: Int, imgH: Int, outW: Int, outH: Int, zoom: Float): Pair<Double, Double> {
        val aspect = max(outW, 1).toDouble() / max(outH, 1)
        val z = BackgroundResolver.clampZoom(zoom).toDouble()
        val (w, h) = if (imgW.toDouble() / imgH > aspect) Pair(imgH * aspect, imgH.toDouble())
        else Pair(imgW.toDouble(), imgW / aspect)
        return Pair(w / z, h / z)
    }
}
