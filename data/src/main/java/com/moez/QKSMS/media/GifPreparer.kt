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
import android.net.Uri
import dev.octoshrimpy.quik.util.ImageUtils

/** Scales an animated GIF down, keeping the animation. */
internal class GifPreparer(private val context: Context) {
    fun scale(uri: Uri, maxEdge: Int, shouldStop: () -> Boolean): ByteArray =
        ImageUtils.getScaledGif(context, uri, maxEdge, maxEdge, shouldStop)
}
