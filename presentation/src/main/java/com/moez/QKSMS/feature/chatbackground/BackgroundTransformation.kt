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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.bumptech.glide.load.Key
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Crops the full-size source to the render aspect (ADR-043) and optionally blurs it. The Glide target size is
 * ignored: the output is always [renderW] x [renderH].
 */
class BackgroundTransformation(
    private val focusX: Float,
    private val focusY: Float,
    private val zoom: Float,
    private val blur: Int,
    private val renderW: Int,
    private val renderH: Int
) : BitmapTransformation() {

    companion object {
        private const val ID = "dev.octoshrimpy.quik.feature.chatbackground.BackgroundTransformation"
        private const val BLUR_SCALE = 4
    }

    override fun transform(pool: BitmapPool, toTransform: Bitmap, outWidth: Int, outHeight: Int): Bitmap {
        val rect = BackgroundCrop.sourceRect(
            toTransform.width, toTransform.height, renderW, renderH, focusX, focusY, zoom)
        val cropped = pool.get(renderW, renderH, Bitmap.Config.ARGB_8888)
        Canvas(cropped).drawBitmap(
            toTransform,
            Rect(rect.left, rect.top, rect.right, rect.bottom),
            Rect(0, 0, renderW, renderH),
            Paint(Paint.FILTER_BITMAP_FLAG))
        if (blur <= 0) return cropped

        val smallW = maxOf(1, renderW / BLUR_SCALE)
        val smallH = maxOf(1, renderH / BLUR_SCALE)
        val small = Bitmap.createScaledBitmap(cropped, smallW, smallH, true)
        val pixels = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        small.setPixels(BoxBlur.blur(pixels, smallW, smallH, blur), 0, smallW, 0, 0, smallW, smallH)
        val blurred = Bitmap.createScaledBitmap(small, renderW, renderH, true)
        if (small !== blurred) small.recycle()
        pool.put(cropped)
        return blurred
    }

    override fun equals(other: Any?): Boolean =
        other is BackgroundTransformation &&
            other.focusX == focusX && other.focusY == focusY && other.zoom == zoom &&
            other.blur == blur && other.renderW == renderW && other.renderH == renderH

    override fun hashCode(): Int {
        var result = ID.hashCode()
        result = 31 * result + focusX.hashCode()
        result = 31 * result + focusY.hashCode()
        result = 31 * result + zoom.hashCode()
        result = 31 * result + blur
        result = 31 * result + renderW
        result = 31 * result + renderH
        return result
    }

    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update(ID.toByteArray(Key.CHARSET))
        messageDigest.update(ByteBuffer.allocate(6 * 4)
            .putFloat(focusX).putFloat(focusY).putFloat(zoom)
            .putInt(blur).putInt(renderW).putInt(renderH).array())
    }
}
