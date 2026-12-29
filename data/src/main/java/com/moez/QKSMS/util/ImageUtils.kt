/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.util

import android.content.Context
import android.net.Uri
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.gif.GifDrawable
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

object ImageUtils {

    private const val POLL_MS = 250L

    /** Throws when the animation can't be written whole, also because [shouldStop] turned true. */
    fun getScaledGif(
        context: Context,
        uri: Uri,
        maxWidth: Int,
        maxHeight: Int,
        shouldStop: () -> Boolean,
        quality: Int = 90
    ): ByteArray {
        val glide = GlideApp.with(context)
        val target = glide
                .asGif()
                .load(uri)
                .diskCacheStrategy(DiskCacheStrategy.NONE)
                .skipMemoryCache(true)
                .centerInside()
                .encodeQuality(quality)
                .submit(maxWidth, maxHeight)
        try {
            var gif: GifDrawable? = null
            while (gif == null) {
                if (shouldStop()) throw IOException("gif stopped")
                gif = try {
                    target.get(POLL_MS, TimeUnit.MILLISECONDS)
                } catch (e: TimeoutException) {
                    null
                }
            }
            val outputStream = ByteArrayOutputStream()
            val encoder = GifEncoder(context, GlideApp.get(context).bitmapPool)
            // a half-written animation must not be sent as if it were whole
            if (!encoder.encodeTransformedToStream(gif, outputStream, shouldStop)) throw IOException("gif encode")
            return outputStream.toByteArray()
        } finally {
            glide.clear(target)
        }
    }

}
