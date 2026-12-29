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
package dev.octoshrimpy.quik.feature.compose.media

import dev.octoshrimpy.quik.util.FileNames
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** Keeps our own copy of keyboard content: the grant on its uri does not last. */
object KeyboardMedia {

    private const val DIR = "keyboard-media"

    /** Throws when the content can't be read or is empty; nothing is left behind then. */
    fun copy(cacheDir: File, name: String?, extension: String?, open: () -> InputStream?): File {
        val directory = File(cacheDir, "$DIR/${UUID.randomUUID()}")
        var complete = false
        try {
            val safeName = FileNames.sanitize(name)
            val file = File(
                directory,
                if ('.' in safeName || extension == null) safeName else "$safeName.$extension"
            )
            if (!directory.mkdirs()) throw IOException("no directory")
            val bytes = (open() ?: throw IOException("no stream")).use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
            if (bytes == 0L) throw IOException("empty content")
            complete = true
            return file
        } finally {
            if (!complete) directory.deleteRecursively()
        }
    }

}
