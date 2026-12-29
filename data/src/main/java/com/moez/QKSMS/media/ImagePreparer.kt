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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import com.bumptech.glide.load.DecodeFormat
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import dev.octoshrimpy.quik.util.GlideApp
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Decodes a picture (upright, without EXIF) and writes it as a fresh JPEG. */
internal class ImagePreparer(private val context: Context) {

    fun <T> withImage(uri: Uri, maxEdge: Int, block: (ImageEncoder) -> T): T {
        val glide = GlideApp.with(context)
        val target = glide
            .asBitmap()
            .load(uri)
            .format(DecodeFormat.PREFER_ARGB_8888)
            .disallowHardwareConfig()
            .downsample(DownsampleStrategy.CENTER_INSIDE)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .skipMemoryCache(true)
            .submit(maxEdge, maxEdge)
        var flattened: Bitmap? = null
        try {
            val decoded = target.get()
            // JPEG has no alpha: put transparent pictures on white
            val opaque = if (decoded.hasAlpha()) flatten(decoded).also { flattened = it } else decoded
            return block(encoderFor(opaque))
        } finally {
            flattened?.recycle()
            // returns the decoded bitmap to Glide's pool
            glide.clear(target)
        }
    }

    private fun flatten(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return result
    }

    private fun encoderFor(bitmap: Bitmap) = object : ImageEncoder {
        override val width = bitmap.width
        override val height = bitmap.height

        override fun encode(step: ImageFit.Step): ByteArray {
            val scale = step.maxEdge.toFloat() / max(width, height)
            val scaled = if (scale >= 1f) bitmap else Bitmap.createScaledBitmap(
                bitmap,
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1),
                true
            )
            try {
                val output = ByteArrayOutputStream()
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, step.quality, output)) {
                    throw IOException("jpeg encode")
                }
                return output.toByteArray()
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        }
    }
}
